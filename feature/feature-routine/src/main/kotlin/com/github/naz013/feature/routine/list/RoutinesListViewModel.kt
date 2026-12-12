package com.github.naz013.feature.routine.list

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.naz013.common.TextProvider
import com.github.naz013.domain.TaggedItemType
import com.github.naz013.domain.routine.Routine
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.feature.common.livedata.Event
import com.github.naz013.feature.common.livedata.emit
import com.github.naz013.feature.common.viewmodel.UndoDeleteController
import com.github.naz013.feature.common.viewmodel.mutableLiveEventOf
import com.github.naz013.feature.common.viewmodel.stateInWhileSubscribed
import com.github.naz013.logging.Logger
import com.github.naz013.logic.routine.RoutineDurationCalculator
import com.github.naz013.logic.routine.usecase.DeleteRoutineUseCase
import com.github.naz013.logic.routine.usecase.RoutineRecurrenceResetUseCase
import com.github.naz013.logic.tag.ToggleTagAssignmentUseCase
import com.github.naz013.repository.RoutineRepository
import com.github.naz013.repository.TagAssignmentRepository
import com.github.naz013.repository.TagRepository
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.selection.clearSelection
import com.github.naz013.ui.common.selection.select
import com.github.naz013.ui.common.selection.selectedCount
import com.github.naz013.ui.common.selection.selectedIds
import com.github.naz013.ui.common.selection.toggleSelection
import com.github.naz013.ui.routine.RoutineColors
import com.github.naz013.ui.routine.RoutineIconSet
import com.github.naz013.ui.routine.UiRoutineListItem
import com.github.naz013.ui.tag.TagChipState
import com.github.naz013.ui.tag.TagChipStateAdapter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
internal class RoutinesListViewModel(
  private val dispatcherProvider: DispatcherProvider,
  private val routineRepository: RoutineRepository,
  private val tagRepository: TagRepository,
  private val tagAssignmentRepository: TagAssignmentRepository,
  private val tagChipStateAdapter: TagChipStateAdapter,
  private val routineDurationCalculator: RoutineDurationCalculator,
  private val routineRecurrenceResetUseCase: RoutineRecurrenceResetUseCase,
  private val textProvider: TextProvider,
  private val deleteRoutineUseCase: DeleteRoutineUseCase,
  private val toggleTagAssignmentUseCase: ToggleTagAssignmentUseCase,
) : ViewModel() {

  val undoDelete = UndoDeleteController(viewModelScope, dispatcherProvider.io())

  private val _state = MutableStateFlow(RoutinesListState())
  val state = _state.stateInWhileSubscribed(RoutinesListState())
  val navigationEvent: LiveData<Event<NavigationEvent>> field = mutableLiveEventOf()

  private val searchQuery = MutableStateFlow("")
  private val selectedTagId = MutableStateFlow<String?>(null)
  private val sortOrder = MutableStateFlow(RoutineSortOrder.CREATION_DATE)
  // Tag assignments live in their own table, so observing routines alone misses bulk tag changes.
  private val tagAssignmentsVersion = MutableStateFlow(0)

  init {
    viewModelScope.launch(dispatcherProvider.default()) {
      tagRepository.observeAll()
        .map { tags -> tags.map { tagChipStateAdapter(it) } }
        .collect { tags -> _state.update { it.copy(allTags = tags) } }
    }
    viewModelScope.launch(dispatcherProvider.default()) {
      val visibleRoutines = combine(
        routineRepository.observeAll(),
        undoDelete.pendingIds,
        tagAssignmentsVersion,
      ) { routines, pendingIds, _ -> routines.filterNot { it.id in pendingIds } }
      combine(
        visibleRoutines,
        searchQuery.debounce { if (it.isEmpty()) 0L else SEARCH_DEBOUNCE_MS },
        selectedTagId,
        sortOrder,
      ) { routines, query, tagId, order -> RoutinesQuery(routines, query, tagId, order) }
        .flatMapLatest { flow { emit(loadRoutines(it.routines, it.query, it.tagId, it.order)) } }
        .collect { result -> showRoutines(result) }
    }
  }

  override fun onCleared() {
    super.onCleared()
    undoDelete.commitAllDetached(dispatcherProvider.io())
  }

  /** Keeps the selection across reloads, dropping items that are no longer visible. */
  private fun showRoutines(result: RoutinesLoadResult) {
    _state.update { state ->
      val selectedIds = state.routines().selectedIds()
      val items = result.items.map { if (it.id in selectedIds) it.withSelected(true) else it }
      val selectedCount = items.selectedCount()
      state.copy(
        listState = if (items.isEmpty()) {
          RoutinesListDisplayState.Empty
        } else {
          RoutinesListDisplayState.Ready(items)
        },
        tagsByRoutineId = result.tagsByRoutineId,
        selectedCount = selectedCount,
        applyTagsSelection = state.applyTagsSelection.takeIf { selectedCount > 0 },
      )
    }
  }

  private fun RoutinesListState.routines(): List<UiRoutineListItem> =
    (listState as? RoutinesListDisplayState.Ready)?.routines.orEmpty()

  private data class RoutinesQuery(
    val routines: List<Routine>,
    val query: String,
    val tagId: String?,
    val order: RoutineSortOrder,
  )

  private data class RoutinesLoadResult(
    val items: List<UiRoutineListItem>,
    val tagsByRoutineId: Map<String, List<TagChipState>>,
  )

  private suspend fun loadRoutines(
    allRoutines: List<Routine>,
    query: String,
    tagId: String?,
    order: RoutineSortOrder,
  ): RoutinesLoadResult = withContext(dispatcherProvider.io()) {
    val resetRoutines = allRoutines.map { routineRecurrenceResetUseCase(it) }

    val tagFiltered = if (tagId == null) {
      resetRoutines
    } else {
      val ids = tagAssignmentRepository.getItemIdsForTag(tagId, TaggedItemType.ROUTINE).toSet()
      resetRoutines.filter { it.id in ids }
    }

    val searchFiltered = if (query.isBlank()) {
      tagFiltered
    } else {
      val lowerQuery = query.trim().lowercase()
      tagFiltered.filter {
        it.title.lowercase().contains(lowerQuery) || it.description?.lowercase()?.contains(lowerQuery) == true
      }
    }

    val sorted = searchFiltered.sortedWith(
      compareByDescending<Routine> { it.isPinned }.then(
        when (order) {
          RoutineSortOrder.CREATION_DATE -> compareByDescending { it.createdAt }
          RoutineSortOrder.NAME -> compareBy { it.title.lowercase() }
        }
      )
    )

    // One getTagsForItem call per visible routine - TagAssignmentRepository has no batch lookup
    // and routine lists are realistically small, so N+1 here is an acceptable trade for simplicity.
    val tagsByRoutineId = sorted.associate { routine ->
      routine.id to tagAssignmentRepository.getTagsForItem(routine.id, TaggedItemType.ROUTINE)
        .map { tagChipStateAdapter(it) }
    }

    RoutinesLoadResult(sorted.map { toUiRoutineListItem(it) }, tagsByRoutineId)
  }

  private fun toUiRoutineListItem(routine: Routine): UiRoutineListItem {
    val backgroundColor = RoutineColors.ALL.getOrElse(routine.color) { DEFAULT_COLOR }
    val contentColor = if (backgroundColor.luminance() > CONTRAST_LUMINANCE_THRESHOLD) Color.Black else Color.White
    val timedSteps = routine.sortedSteps.mapNotNull { it.scheduledTime }
    return UiRoutineListItem(
      id = routine.id,
      title = routine.title,
      description = routine.description,
      backgroundColor = backgroundColor,
      contentColor = contentColor,
      isPinned = routine.isPinned,
      iconRes = routine.icon?.let { RoutineIconSet.ALL.getOrNull(it) },
      stepCountLabel = textProvider.getString(R.string.routine_step_count, routine.steps.size),
      durationLabel = routineDurationCalculator.formatDuration(routine.totalDurationSeconds),
      scheduleRangeLabel = if (timedSteps.isEmpty()) null else "${timedSteps.first()} - ${timedSteps.last()}",
    )
  }

  fun onSearchQueryChange(query: String) {
    _state.update { it.copy(query = query) }
    searchQuery.value = query
  }

  fun onTagSelected(tagId: String?) {
    val newTagId = if (tagId != null && tagId == selectedTagId.value) null else tagId
    _state.update { it.copy(selectedTagId = newTagId) }
    selectedTagId.value = newTagId
  }

  fun onSortOrderSelected(order: RoutineSortOrder) {
    _state.update { it.copy(sortOrder = order) }
    sortOrder.value = order
  }

  fun onAddClick() {
    navigationEvent.emit(NavigationEvent.OpenEdit(null))
  }

  fun onRoutineClick(id: String) {
    if (_state.value.selectedCount > 0) {
      updateSelection { it.toggleSelection(id) }
    } else {
      navigationEvent.emit(NavigationEvent.OpenPreview(id))
    }
  }

  fun onRoutineLongClick(id: String) {
    updateSelection { it.select(id) }
  }

  fun onSelectionCancel() {
    updateSelection { it.clearSelection() }
  }

  fun onDeleteSelectedClick() {
    val ids = _state.value.routines().selectedIds()
    if (ids.isEmpty()) return
    onSelectionCancel()
    Logger.i(TAG, "Delete selected routines: count=${ids.size}")
    undoDelete.markPending(
      batchKey = UUID.randomUUID().toString(),
      ids = ids,
      message = textProvider.getQuantityString(R.plurals.routines_deleted_count, ids.size),
    ) {
      ids.forEach { deleteRoutineUseCase(it) }
    }
  }

  fun onApplyTagsSelectedClick() {
    if (_state.value.selectedCount == 0) return
    _state.update { it.copy(applyTagsSelection = emptySet()) }
  }

  fun onSelectionTagClick(tagId: String) {
    _state.update { state ->
      val selected = state.applyTagsSelection ?: return@update state
      state.copy(applyTagsSelection = if (tagId in selected) selected - tagId else selected + tagId)
    }
  }

  fun onApplyTagsDismiss() {
    _state.update { it.copy(applyTagsSelection = null) }
  }

  /** Add-only: tags already attached to a routine stay as they are. */
  fun onApplyTagsConfirm() {
    val tagIds = _state.value.applyTagsSelection.orEmpty()
    val ids = _state.value.routines().selectedIds()
    if (tagIds.isEmpty() || ids.isEmpty()) return
    onSelectionCancel()
    Logger.i(TAG, "Apply tags to selected routines: tags=${tagIds.size}, count=${ids.size}")
    viewModelScope.launch(dispatcherProvider.default()) {
      ids.forEach { id ->
        tagIds.forEach { tagId ->
          toggleTagAssignmentUseCase(id, TaggedItemType.ROUTINE, tagId, isSelected = false)
        }
      }
      tagAssignmentsVersion.update { it + 1 }
    }
  }

  fun onManageTagsClick() {
    onApplyTagsDismiss()
    navigationEvent.emit(NavigationEvent.OpenManageTags)
  }

  private fun updateSelection(transform: (List<UiRoutineListItem>) -> List<UiRoutineListItem>) {
    _state.update { state ->
      val listState = state.listState as? RoutinesListDisplayState.Ready ?: return@update state
      val items = transform(listState.routines)
      val selectedCount = items.selectedCount()
      state.copy(
        listState = RoutinesListDisplayState.Ready(items),
        selectedCount = selectedCount,
        applyTagsSelection = state.applyTagsSelection.takeIf { selectedCount > 0 },
      )
    }
  }

  fun onStartClick(id: String) {
    navigationEvent.emit(NavigationEvent.OpenExecute(id))
  }

  sealed interface NavigationEvent {
    data object OpenManageTags : NavigationEvent

    data class OpenEdit(
      val id: String?
    ) : NavigationEvent

    data class OpenPreview(
      val id: String
    ) : NavigationEvent

    data class OpenExecute(
      val id: String
    ) : NavigationEvent
  }

  companion object {
    private const val TAG = "RoutinesListViewModel"
    private const val SEARCH_DEBOUNCE_MS = 150L
    private const val CONTRAST_LUMINANCE_THRESHOLD = 0.5f
    private val DEFAULT_COLOR = Color(0xFF86E3CE)
  }
}
