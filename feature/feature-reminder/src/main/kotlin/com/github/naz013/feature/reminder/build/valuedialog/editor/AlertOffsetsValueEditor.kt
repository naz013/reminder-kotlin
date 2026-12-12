package com.github.naz013.feature.reminder.build.valuedialog.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.feature.reminder.build.BeforeTimeBuilderItem
import com.github.naz013.feature.reminder.build.BuilderItem
import com.github.naz013.feature.reminder.build.bi.AlertOffsetsModifier
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.compose.foundation.component.ValueAndTypePicker

private const val DEFAULT_CUSTOM_VALUE = 5L

/** Pre-event alerts: quick chips plus a custom duration, several can be selected at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AlertOffsetsValueEditor(
  modifier: Modifier = Modifier,
  builderItem: BeforeTimeBuilderItem,
  onValueChange: (BuilderItem<*>) -> Unit,
  hapticFeedbackEnabled: Boolean = true,
) {
  val alerts = builderItem.modifier
  var state by remember(builderItem) { mutableStateOf(alerts.uiState()) }
  var isCustomVisible by remember(builderItem) { mutableStateOf(false) }
  val publish = {
    state = alerts.uiState()
    onValueChange(builderItem)
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      state.chips.forEach { chip ->
        FilterChip(
          selected = chip.isSelected,
          enabled = chip.isEnabled,
          onClick = {
            alerts.toggle(chip.offset)
            publish()
          },
          label = { Text(quickOffsetLabel(chip.offset) ?: alerts.label(chip.offset)) },
        )
      }
      FilterChip(
        selected = isCustomVisible && state.canAdd,
        enabled = state.canAdd,
        onClick = { isCustomVisible = !isCustomVisible },
        label = { Text(stringResource(R.string.alert_custom)) },
      )
    }

    if (isCustomVisible && state.canAdd) {
      CustomAlertPicker(
        onAdd = {
          alerts.add(it)
          isCustomVisible = false
          publish()
        },
        hapticFeedbackEnabled = hapticFeedbackEnabled,
      )
    }

    Text(
      text = stringResource(R.string.alert_selected_count, state.selectedCount, state.maxAlerts),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (state.isEventTimeImplied) {
      Text(
        text = stringResource(R.string.alert_event_time_implied),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun CustomAlertPicker(
  modifier: Modifier = Modifier,
  onAdd: (Long) -> Unit,
  hapticFeedbackEnabled: Boolean,
) {
  var value by remember { mutableLongStateOf(DEFAULT_CUSTOM_VALUE) }
  var typeIndex by remember { mutableIntStateOf(DateTimeManager.MultiplierType.MINUTE.index) }

  Column(modifier = modifier.fillMaxWidth()) {
    ValueAndTypePicker(
      value = value,
      onValueChange = { value = it },
      typeItems = stringArrayResource(R.array.before_times).toList(),
      selectedTypeIndex = typeIndex,
      onTypeIndexChange = { typeIndex = it },
      hapticFeedbackEnabled = hapticFeedbackEnabled,
      modifier = Modifier.fillMaxWidth(),
    )
    TextButton(
      onClick = { onAdd(value * durationMultiplier(typeIndex)) },
      modifier = Modifier.align(Alignment.End),
    ) {
      Text(stringResource(R.string.alert_add))
    }
  }
}

@Composable
private fun quickOffsetLabel(offset: Long): String? {
  val resId =
    when (offset) {
      AlertOffsetsModifier.AT_TIME -> R.string.alert_at_time
      10 * DateTimeManager.MINUTE -> R.string.alert_10_minutes_before
      30 * DateTimeManager.MINUTE -> R.string.alert_30_minutes_before
      DateTimeManager.HOUR -> R.string.alert_1_hour_before
      DateTimeManager.DAY -> R.string.alert_1_day_before
      else -> return null
    }
  return stringResource(resId)
}
