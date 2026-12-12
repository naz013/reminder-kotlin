package com.github.naz013.insights.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.naz013.insights.R
import com.github.naz013.insights.aggregator.StreakMilestone
import com.github.naz013.ui.common.compose.AppIcons
import com.github.naz013.ui.common.compose.AppTheme
import com.github.naz013.ui.common.compose.TopAppbarColor
import com.github.naz013.ui.common.compose.foundation.MenuIconButton
import com.github.naz013.ui.common.compose.foundation.component.EmptyState
import org.threeten.bp.DayOfWeek
import org.threeten.bp.LocalDate

private const val MIN_BAR_FRACTION = 0.02f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InsightsScreen(
  modifier: Modifier = Modifier,
  state: InsightsScreenState,
  onBackClick: () -> Unit,
) {
  Scaffold(
    modifier = modifier,
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.insights)) },
        navigationIcon = {
          MenuIconButton(
            icon = AppIcons.Builder.ArrowLeft,
            contentDescription = stringResource(R.string.cd_back),
            onClick = onBackClick
          )
        },
        colors = TopAppbarColor
      )
    }
  ) { padding ->
    when (val listState = state.listState) {
      is InsightsListState.Loading -> {
        Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }

      is InsightsListState.Empty -> {
        EmptyState(
          modifier = Modifier.fillMaxSize().padding(padding),
          icon = AppIcons.Fluent.DataPie,
          message = stringResource(R.string.no_insights_yet),
        )
      }

      is InsightsListState.Ready -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 16.dp
          ),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          item {
            WeeklyTrendCard(trend = state.weeklyTrend, busiestDay = state.busiestDay)
          }
          items(listState.streaks, key = { it.eventId }) { streak ->
            StreakCard(streak = streak)
          }
          if (state.routineInsights.isNotEmpty()) {
            item {
              Text(
                text = stringResource(R.string.routine_insights_section),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp),
              )
            }
            items(state.routineInsights, key = { it.routineId }) { insight ->
              RoutineInsightCard(insight = insight)
            }
          }
          state.pomodoroInsight?.let { insight ->
            item {
              Text(
                text = stringResource(R.string.pomodoro_focus_timer),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp),
              )
            }
            item { PomodoroInsightCard(insight = insight) }
          }
        }
      }
    }
  }
}

@Composable
private fun WeeklyTrendCard(
  modifier: Modifier = Modifier,
  trend: List<WeeklyTrendUi>,
  busiestDay: DayOfWeek?,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(stringResource(R.string.weekly_trend), style = MaterialTheme.typography.titleMedium)
      if (trend.isNotEmpty()) {
        val maxCount = trend.maxOf { it.count }.coerceAtLeast(1)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)
            .padding(top = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.Bottom
        ) {
          trend.forEach { point ->
            Box(
              modifier = Modifier
                .weight(1f)
                .fillMaxHeight(if (point.count == 0) MIN_BAR_FRACTION else point.count.toFloat() / maxCount.toFloat())
                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                .background(MaterialTheme.colorScheme.primary)
            )
          }
        }
      }
      busiestDay?.let {
        Text(
          text = stringResource(R.string.busiest_day, it.name),
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.padding(top = 12.dp)
        )
      }
    }
  }
}

@Composable
private fun StreakCard(
  modifier: Modifier = Modifier,
  streak: UiStreak,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(streak.title, style = MaterialTheme.typography.titleMedium)
      Text(
        text = stringResource(R.string.streak_current, streak.currentStreakDays),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 4.dp)
      )
      Text(
        text = stringResource(R.string.streak_longest, streak.longestStreakDays),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Text(
        text = stringResource(R.string.streak_fired_count, streak.firedCount),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      MilestoneBadge(milestone = streak.milestone)
    }
  }
}

@Composable
private fun MilestoneBadge(
  modifier: Modifier = Modifier,
  milestone: StreakMilestone,
) {
  if (milestone.reachedDays == null && milestone.nextDays == null) return
  Column(modifier = modifier.fillMaxWidth().padding(top = 8.dp)) {
    milestone.reachedDays?.let { days ->
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          painter = AppIcons.Fluent.Star,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp)
        )
        Text(
          text = stringResource(R.string.streak_milestone_reached, days),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(start = 8.dp)
        )
      }
    }
    milestone.nextDays?.let { next ->
      LinearProgressIndicator(
        progress = { milestone.progress },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
      )
      Text(
        text = stringResource(R.string.streak_milestone_next, milestone.daysToNext, next),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp)
      )
    }
  }
}

@Composable
private fun RoutineInsightCard(
  modifier: Modifier = Modifier,
  insight: UiRoutineInsight,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(insight.title, style = MaterialTheme.typography.titleMedium)
      Text(
        text = stringResource(R.string.streak_current, insight.currentStreakDays),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 4.dp)
      )
      Text(
        text = stringResource(R.string.streak_longest, insight.longestStreakDays),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Text(
        text = stringResource(R.string.routine_focus_time_total, insight.totalFocusTimeLabel),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      if (insight.mostSkippedStepTitle != null && insight.mostSkippedCompletionPercent != null) {
        Text(
          text = stringResource(
            R.string.routine_insight_most_skipped,
            insight.mostSkippedStepTitle,
            insight.mostSkippedCompletionPercent
          ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      MilestoneBadge(milestone = insight.milestone)
    }
  }
}

@Composable
private fun PomodoroInsightCard(
  modifier: Modifier = Modifier,
  insight: UiPomodoroInsight,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(
        text = stringResource(R.string.routine_focus_time_total, insight.totalFocusTimeLabel),
        style = MaterialTheme.typography.bodyMedium,
      )
      Text(
        text = stringResource(R.string.streak_current, insight.currentStreakDays),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
      )
      Text(
        text = stringResource(R.string.streak_longest, insight.longestStreakDays),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      MilestoneBadge(milestone = insight.milestone)
      FocusAttributionList(
        title = stringResource(R.string.insights_focus_by_reminder),
        items = insight.reminderFocus,
      )
      FocusAttributionList(
        title = stringResource(R.string.insights_focus_by_group),
        items = insight.groupFocus,
      )
    }
  }
}

@Composable
private fun FocusAttributionList(
  modifier: Modifier = Modifier,
  title: String,
  items: List<UiFocusAttribution>,
) {
  if (items.isEmpty()) return
  Column(modifier = modifier.fillMaxWidth().padding(top = 12.dp)) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    items.forEach { item ->
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = item.focusTimeLabel,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun InsightsScreenPreview() {
  AppTheme {
    InsightsScreen(
      state = InsightsScreenState(
        listState = InsightsListState.Ready(
          streaks = listOf(
            UiStreak("1", "Take pills", 5, 12, LocalDate.now(), 40),
            UiStreak("2", "Water plants", 1, 3, LocalDate.now(), 8),
          )
        ),
        weeklyTrend = (0 until 8).map { WeeklyTrendUi(LocalDate.now().minusWeeks((7 - it).toLong()), (it + 1) * 2) },
        busiestDay = DayOfWeek.MONDAY
      ),
      onBackClick = {}
    )
  }
}
