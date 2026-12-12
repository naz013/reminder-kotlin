package com.github.naz013.feature.habit.list

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.naz013.common.TextProvider
import com.github.naz013.domain.habit.HabitFrequency
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.feature.common.livedata.Event
import com.github.naz013.feature.common.livedata.emit
import com.github.naz013.feature.common.viewmodel.UndoDeleteController
import com.github.naz013.feature.common.viewmodel.mutableLiveEventOf
import com.github.naz013.logging.Logger
import com.github.naz013.logic.habit.HabitWithProgress
import com.github.naz013.logic.habit.usecase.CheckInHabitUseCase
import com.github.naz013.logic.habit.usecase.DeleteHabitUseCase
import com.github.naz013.logic.habit.usecase.ObserveHabitsWithProgressUseCase
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.selection.clearSelection
import com.github.naz013.ui.common.selection.select
import com.github.naz013.ui.common.selection.selectedCount
import com.github.naz013.ui.common.selection.selectedIds
import com.github.naz013.ui.common.selection.toggleSelection
import com.github.naz013.ui.routine.RoutineColors
import com.github.naz013.ui.routine.RoutineIconSet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

internal class HabitListViewModel(
  private val dispatcherProvider: DispatcherProvider,
  private val observeHabitsWithProgressUseCase: ObserveHabitsWithProgressUseCase,
  private val checkInHabitUseCase: CheckInHabitUseCase,
  private val textProvider: TextProvider,
  private val deleteHabitUseCase: DeleteHabitUseCase,
) : ViewModel() {

  val undoDelete = UndoDeleteController(viewModelScope, dispatcherProvider.io())

  val state: StateFlow<HabitListState> field = MutableStateFlow(HabitListState())
  val navigationEvent: LiveData<Event<NavigationEvent>> field = mutableLiveEventOf()

  private var progressById: Map<String, HabitWithProgress> = emptyMap()

  init {
    viewModelScope.launch(dispatcherProvider.default()) {
      val observedHabits = observeHabitsWithProgressUseCase()
        .catch { Logger.e(TAG, "Failed to observe habits", it) }
      combine(observedHabits, undoDelete.pendingIds) { habits, pendingIds ->
        habits.filterNot { it.habit.id in pendingIds }
      }.collect { habits ->
        progressById = habits.associateBy { it.habit.id }
        showHabits(habits.map { toUiItem(it) })
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    undoDelete.commitAllDetached(dispatcherProvider.io())
  }

  /** Keeps the selection across reloads, dropping items that are no longer visible. */
  private fun showHabits(habits: List<UiHabitListItem>) {
    state.update { current ->
      val selectedIds = current.habits().selectedIds()
      val items = habits.map { if (it.id in selectedIds) it.withSelected(true) else it }
      current.copy(listState = toDisplayState(items), selectedCount = items.selectedCount())
    }
  }

  private fun HabitListState.habits(): List<UiHabitListItem> =
    (listState as? HabitListDisplayState.Ready)?.habits.orEmpty()

  private fun toDisplayState(habits: List<UiHabitListItem>): HabitListDisplayState {
    return if (habits.isEmpty()) {
      HabitListDisplayState.Empty
    } else {
      HabitListDisplayState.Ready(habits)
    }
  }

  private fun toUiItem(progress: HabitWithProgress): UiHabitListItem {
    val habit = progress.habit
    val backgroundColor = RoutineColors.ALL.getOrElse(habit.color) { DEFAULT_COLOR }
    val contentColor = if (backgroundColor.luminance() > CONTRAST_LUMINANCE_THRESHOLD) Color.Black else Color.White
    val isWeekly = habit.frequency == HabitFrequency.WEEKLY
    return UiHabitListItem(
      id = habit.id,
      name = habit.name,
      backgroundColor = backgroundColor,
      contentColor = contentColor,
      iconRes = habit.icon?.let { RoutineIconSet.ALL.getOrNull(it) },
      isPinned = habit.isPinned,
      todayProgressLabel = if (isWeekly) "${progress.todayCount}" else "${progress.todayCount}/${habit.targetCount}",
      weekProgressLabel = if (isWeekly) {
        textProvider.getString(R.string.habit_week_progress, progress.periodCount, habit.targetCount)
      } else {
        null
      },
      streakLabel = "${progress.streak}",
      streakDescription = textProvider.getString(R.string.habit_streak_description, progress.streak),
      isTargetReached = progress.isPeriodTargetReached,
      checkButtonContainerColor = if (progress.isPeriodTargetReached) contentColor else backgroundColor,
      checkButtonContentColor = if (progress.isPeriodTargetReached) backgroundColor else contentColor,
    )
  }

  fun onBackClick() {
    navigationEvent.emit(NavigationEvent.Back)
  }

  fun onAddClick() {
    navigationEvent.emit(NavigationEvent.OpenEditor(null))
  }

  fun onHabitClick(id: String) {
    if (state.value.selectedCount > 0) {
      updateSelection { it.toggleSelection(id) }
    } else {
      navigationEvent.emit(NavigationEvent.OpenPreview(id))
    }
  }

  fun onHabitLongClick(id: String) {
    updateSelection { it.select(id) }
  }

  fun onSelectionCancel() {
    updateSelection { it.clearSelection() }
  }

  fun onDeleteSelectedClick() {
    val ids = state.value.habits().selectedIds()
    if (ids.isEmpty()) return
    onSelectionCancel()
    Logger.i(TAG, "Delete selected habits: count=${ids.size}")
    undoDelete.markPending(
      batchKey = UUID.randomUUID().toString(),
      ids = ids,
      message = textProvider.getQuantityString(R.plurals.habits_deleted_count, ids.size),
    ) {
      ids.forEach { deleteHabitUseCase(it) }
    }
  }

  private fun updateSelection(transform: (List<UiHabitListItem>) -> List<UiHabitListItem>) {
    state.update { current ->
      val listState = current.listState as? HabitListDisplayState.Ready ?: return@update current
      val items = transform(listState.habits)
      current.copy(listState = HabitListDisplayState.Ready(items), selectedCount = items.selectedCount())
    }
  }

  fun onCheckInClick(id: String) {
    val progress = progressById[id] ?: return
    viewModelScope.launch(dispatcherProvider.io()) {
      checkInHabitUseCase(progress)
    }
  }

  sealed interface NavigationEvent {
    data object Back : NavigationEvent

    data class OpenEditor(
      val id: String?
    ) : NavigationEvent

    data class OpenPreview(
      val id: String
    ) : NavigationEvent
  }

  companion object {
    private const val TAG = "HabitListViewModel"
    private const val CONTRAST_LUMINANCE_THRESHOLD = 0.5f
    private val DEFAULT_COLOR = Color(0xFF86E3CE)
  }
}
