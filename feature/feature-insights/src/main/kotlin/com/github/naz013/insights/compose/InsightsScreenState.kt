package com.github.naz013.insights.compose

import com.github.naz013.insights.aggregator.StreakMilestone
import org.threeten.bp.DayOfWeek
import org.threeten.bp.LocalDate

internal data class InsightsScreenState(
  val listState: InsightsListState = InsightsListState.Loading,
  val weeklyTrend: List<WeeklyTrendUi> = emptyList(),
  val busiestDay: DayOfWeek? = null,
  val routineInsights: List<UiRoutineInsight> = emptyList(),
  val pomodoroInsight: UiPomodoroInsight? = null
)

internal sealed interface InsightsListState {
  data object Loading : InsightsListState

  data object Empty : InsightsListState

  data class Ready(
    val streaks: List<UiStreak>
  ) : InsightsListState
}

internal data class UiStreak(
  val eventId: String,
  val title: String,
  val currentStreakDays: Int,
  val longestStreakDays: Int,
  val lastFiredDate: LocalDate,
  val firedCount: Int,
  val milestone: StreakMilestone = StreakMilestone(null, null, 0, 0f)
)

internal data class WeeklyTrendUi(
  val weekStart: LocalDate,
  val count: Int
)

internal data class UiRoutineInsight(
  val routineId: String,
  val title: String,
  val currentStreakDays: Int,
  val longestStreakDays: Int,
  val totalFocusTimeLabel: String,
  val mostSkippedStepTitle: String?,
  val mostSkippedCompletionPercent: Int?,
  val milestone: StreakMilestone = StreakMilestone(null, null, 0, 0f)
)

internal data class UiPomodoroInsight(
  val totalFocusTimeLabel: String,
  val currentStreakDays: Int,
  val longestStreakDays: Int,
  val milestone: StreakMilestone = StreakMilestone(null, null, 0, 0f),
  val reminderFocus: List<UiFocusAttribution> = emptyList(),
  val groupFocus: List<UiFocusAttribution> = emptyList(),
)

internal data class UiFocusAttribution(
  val id: String,
  val title: String,
  val focusTimeLabel: String,
)
