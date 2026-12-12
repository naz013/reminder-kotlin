package com.github.naz013.feature.habit.list

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.github.naz013.ui.common.selection.Selectable

internal data class UiHabitListItem(
  override val id: String,
  val name: String,
  val backgroundColor: Color,
  val contentColor: Color,
  @DrawableRes val iconRes: Int?,
  val isPinned: Boolean,
  val todayProgressLabel: String,
  val weekProgressLabel: String?,
  val streakLabel: String,
  val streakDescription: String,
  val isTargetReached: Boolean,
  val checkButtonContainerColor: Color,
  val checkButtonContentColor: Color,
  override val isSelected: Boolean = false,
) : Selectable<UiHabitListItem> {
  override fun withSelected(selected: Boolean) = copy(isSelected = selected)
}

internal sealed interface HabitListDisplayState {
  data object Loading : HabitListDisplayState

  data object Empty : HabitListDisplayState

  data class Ready(
    val habits: List<UiHabitListItem>
  ) : HabitListDisplayState
}

internal data class HabitListState(
  val listState: HabitListDisplayState = HabitListDisplayState.Loading,
  val selectedCount: Int = 0,
)
