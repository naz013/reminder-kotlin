package com.github.naz013.feature.agenda.smartlist

import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.smartlist.SmartListCriteria
import com.github.naz013.domain.smartlist.SmartListDateWindow
import com.github.naz013.domain.smartlist.SmartListSortMode
import com.github.naz013.domain.smartlist.TagMatchMode
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.feature.common.livedata.Event
import com.github.naz013.feature.common.livedata.emit
import com.github.naz013.feature.common.viewmodel.mutableLiveEventOf
import com.github.naz013.logging.Logger
import com.github.naz013.logic.reminder.smartlist.CanCreateSmartListUseCase
import com.github.naz013.logic.reminder.smartlist.DeleteSmartListUseCase
import com.github.naz013.logic.reminder.smartlist.ReorderSmartListsUseCase
import com.github.naz013.logic.reminder.smartlist.SaveSmartListUseCase
import com.github.naz013.repository.GroupV2Repository
import com.github.naz013.repository.SmartListRepository
import com.github.naz013.repository.TagRepository
import com.github.naz013.ui.common.preferences.AppPreferences
import com.github.naz013.ui.routine.RoutineColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class SmartListEditViewModel(
  private val id: String?,
  private val dispatcherProvider: DispatcherProvider,
  private val smartListRepository: SmartListRepository,
  private val groupV2Repository: GroupV2Repository,
  private val tagRepository: TagRepository,
  private val saveSmartListUseCase: SaveSmartListUseCase,
  private val deleteSmartListUseCase: DeleteSmartListUseCase,
  private val reorderSmartListsUseCase: ReorderSmartListsUseCase,
  private val appPreferences: AppPreferences,
  private val canCreateSmartListUseCase: CanCreateSmartListUseCase
): ViewModel() {

  private var original: SmartList? = null

  val state: StateFlow<SmartListEditState> field =
    MutableStateFlow(SmartListEditState(id = id, canDelete = id != null))
  val navigationEvent: LiveData<Event<NavigationEvent>> field = mutableLiveEventOf()

  init {
    state.update {
      it.copy(
        hapticFeedbackEnabled = appPreferences.hapticsEnabled,
        sliderColors = RoutineColors.ALL
      )
    }
    load()
  }

  private fun load() {
    viewModelScope.launch(dispatcherProvider.io()) {
      val groups = groupV2Repository.getAll().map { SmartListOption(it.uuId, it.title) }
      val tags = tagRepository.getAll().map { SmartListOption(it.id, it.name) }
      state.update { it.copy(groups = groups, tags = tags) }
      val smartListId = id ?: return@launch
      val smartList = smartListRepository.getById(smartListId) ?: run {
        Logger.w(TAG, "Smart list not found, id: $smartListId")
        return@launch
      }
      original = smartList
      state.update { it.withSmartList(smartList) }
      updateMoveAvailability(smartList)
    }
  }

  fun onMoveUp() {
    move(ReorderSmartListsUseCase.Direction.UP)
  }

  fun onMoveDown() {
    move(ReorderSmartListsUseCase.Direction.DOWN)
  }

  private fun move(direction: ReorderSmartListsUseCase.Direction) {
    val smartListId = id ?: return
    viewModelScope.launch(dispatcherProvider.io()) {
      reorderSmartListsUseCase(smartListId, direction)
      val persisted = smartListRepository.getById(smartListId) ?: return@launch
      original = persisted
      updateMoveAvailability(persisted)
    }
  }

  private suspend fun updateMoveAvailability(smartList: SmartList) {
    val group = smartListRepository.getAll()
      .filter { it.pinned == smartList.pinned }
      .sortedBy { it.sortOrder }
    val index = group.indexOfFirst { it.id == smartList.id }
    state.update {
      it.copy(
        canMoveUp = index > 0,
        canMoveDown = index >= 0 && index < group.lastIndex
      )
    }
  }

  fun onNameChanged(name: String) {
    state.update { it.copy(name = name.take(MAX_NAME_LENGTH), nameError = false) }
  }

  fun onIconSelected(index: Int?) {
    state.update { it.copy(iconIndex = index) }
  }

  fun onColorSelected(position: Int) {
    state.update { it.copy(colorPosition = position) }
  }

  fun onPinnedChanged(pinned: Boolean) {
    state.update { it.copy(pinned = pinned) }
  }

  fun onSortModeSelected(sortMode: SmartListSortMode) {
    state.update { it.copy(sortMode = sortMode) }
  }

  fun onGroupToggled(groupId: String) {
    state.update { it.copy(selectedGroupIds = it.selectedGroupIds.toggled(groupId)) }
  }

  fun onTagToggled(tagId: String) {
    state.update { it.copy(selectedTagIds = it.selectedTagIds.toggled(tagId)) }
  }

  fun onTagMatchModeSelected(mode: TagMatchMode) {
    state.update { it.copy(tagMatchMode = mode) }
  }

  fun onMinPrioritySelected(priority: ReminderPriority?) {
    state.update {
      val max = it.maxPriority
      it.copy(
        minPriority = priority,
        maxPriority = if (priority != null && max != null && max < priority) priority else max
      )
    }
  }

  fun onMaxPrioritySelected(priority: ReminderPriority?) {
    state.update {
      val min = it.minPriority
      it.copy(
        maxPriority = priority,
        minPriority = if (priority != null && min != null && min > priority) priority else min
      )
    }
  }

  fun onDateWindowSelected(window: SmartListDateWindow) {
    state.update { it.copy(dateWindow = window) }
  }

  fun onHasLocationSelected(value: Boolean?) {
    state.update { it.copy(hasLocation = value) }
  }

  fun onHasChecklistSelected(value: Boolean?) {
    state.update { it.copy(hasChecklist = value) }
  }

  fun onSnoozedAtLeastChanged(value: String) {
    state.update { it.copy(snoozedAtLeast = value.filter(Char::isDigit).take(MAX_SNOOZE_DIGITS)) }
  }

  fun onSaveClick() {
    val current = state.value
    val name = current.name.trim()
    if (name.isEmpty()) {
      state.update { it.copy(nameError = true) }
      return
    }
    viewModelScope.launch(dispatcherProvider.io()) {
      if (id == null && canCreateSmartListUseCase() == CanCreateSmartListUseCase.Result.LimitReached) {
        Logger.i(TAG, "Smart list limit reached, routing to Pro")
        withContext(dispatcherProvider.main()) {
          navigationEvent.emit(NavigationEvent.OpenProVersion)
        }
        return@launch
      }
      val smartList = buildSmartList(current, name)
      saveSmartListUseCase(smartList)
      withContext(dispatcherProvider.main()) {
        navigationEvent.emit(NavigationEvent.Back)
      }
    }
  }

  fun onDeleteClick() {
    state.update { it.copy(isDeleteConfirmationVisible = true) }
  }

  fun onDeleteDismissed() {
    state.update { it.copy(isDeleteConfirmationVisible = false) }
  }

  fun onDeleteConfirmed() {
    val smartListId = id ?: return
    state.update { it.copy(isDeleteConfirmationVisible = false) }
    viewModelScope.launch(dispatcherProvider.io()) {
      deleteSmartListUseCase(smartListId)
      withContext(dispatcherProvider.main()) {
        navigationEvent.emit(NavigationEvent.Deleted(smartListId))
      }
    }
  }

  private suspend fun buildSmartList(current: SmartListEditState, name: String): SmartList {
    val base = original
    return SmartList(
      id = base?.id ?: id ?: SmartList().id,
      name = name,
      icon = current.iconIndex?.toString().orEmpty(),
      color = current.colorPosition,
      sortOrder = base?.sortOrder ?: nextSortOrder(),
      pinned = current.pinned,
      sortMode = current.sortMode,
      criteria = SmartListCriteria(
        groupIds = current.selectedGroupIds.toList(),
        tagIds = current.selectedTagIds.toList(),
        tagMatchMode = current.tagMatchMode,
        minPriority = current.minPriority,
        maxPriority = current.maxPriority,
        dateWindow = current.dateWindow,
        hasLocation = current.hasLocation,
        hasChecklist = current.hasChecklist,
        snoozedAtLeast = current.snoozedAtLeast.toIntOrNull()?.takeIf { it > 0 }
      ),
      version = base?.version ?: 0L
    )
  }

  private suspend fun nextSortOrder(): Int {
    val max = smartListRepository.getAll().maxOfOrNull { it.sortOrder } ?: -1
    return max + 1
  }

  private fun SmartListEditState.withSmartList(smartList: SmartList): SmartListEditState {
    val criteria = smartList.criteria
    return copy(
      name = smartList.name,
      iconIndex = smartList.icon.toIntOrNull(),
      colorPosition = smartList.color,
      pinned = smartList.pinned,
      sortMode = smartList.sortMode,
      selectedGroupIds = criteria.groupIds.toSet(),
      selectedTagIds = criteria.tagIds.toSet(),
      tagMatchMode = criteria.tagMatchMode,
      minPriority = criteria.minPriority,
      maxPriority = criteria.maxPriority,
      dateWindow = criteria.dateWindow,
      hasLocation = criteria.hasLocation,
      hasChecklist = criteria.hasChecklist,
      snoozedAtLeast = criteria.snoozedAtLeast?.toString().orEmpty(),
      canDelete = true
    )
  }

  private fun Set<String>.toggled(value: String): Set<String> {
    return if (value in this) this - value else this + value
  }

  sealed interface NavigationEvent {
    data object Back : NavigationEvent

    data object OpenProVersion : NavigationEvent

    data class Deleted(val id: String) : NavigationEvent
  }

  companion object {
    private const val TAG = "SmartListEditViewModel"
    private const val MAX_NAME_LENGTH = 100
    private const val MAX_SNOOZE_DIGITS = 3
  }
}
