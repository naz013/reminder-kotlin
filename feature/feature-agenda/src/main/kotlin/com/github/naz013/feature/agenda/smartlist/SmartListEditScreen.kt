package com.github.naz013.feature.agenda.smartlist

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.smartlist.SmartListDateWindow
import com.github.naz013.domain.smartlist.SmartListSortMode
import com.github.naz013.domain.smartlist.TagMatchMode
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.compose.AppIcons
import com.github.naz013.ui.common.compose.AppTheme
import com.github.naz013.ui.common.compose.TopAppbarColor
import com.github.naz013.ui.common.compose.foundation.MenuIconButton
import com.github.naz013.ui.common.compose.foundation.component.FormSwitchItem
import com.github.naz013.ui.common.compose.foundation.component.IconPicker
import com.github.naz013.ui.routine.RoutineColorPicker
import com.github.naz013.ui.routine.RoutineIconSet

const val smartListNameFieldTestTag = "smart_list_name_field"
const val smartListSaveTestTag = "smart_list_save"
const val smartListDeleteTestTag = "smart_list_delete"
const val smartListDeleteConfirmTestTag = "smart_list_delete_confirm"

fun smartListTagChipTestTag(tagId: String): String = "smart_list_tag_chip_$tagId"

fun smartListMinPriorityTestTag(priority: ReminderPriority?): String =
  "smart_list_min_priority_${priority?.name ?: "ANY"}"

fun smartListMaxPriorityTestTag(priority: ReminderPriority?): String =
  "smart_list_max_priority_${priority?.name ?: "ANY"}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SmartListEditScreen(
  modifier: Modifier = Modifier,
  state: SmartListEditState,
  renderAsDetailPane: Boolean = false,
  onBackClick: () -> Unit,
  onNameChange: (String) -> Unit,
  onIconSelected: (Int?) -> Unit,
  onColorSelected: (Int) -> Unit,
  onPinnedChange: (Boolean) -> Unit,
  onSortModeSelected: (SmartListSortMode) -> Unit,
  onGroupToggle: (String) -> Unit,
  onTagToggle: (String) -> Unit,
  onTagMatchModeSelected: (TagMatchMode) -> Unit,
  onMinPrioritySelected: (ReminderPriority?) -> Unit,
  onMaxPrioritySelected: (ReminderPriority?) -> Unit,
  onDateWindowSelected: (SmartListDateWindow) -> Unit,
  onHasLocationSelected: (Boolean?) -> Unit,
  onHasChecklistSelected: (Boolean?) -> Unit,
  onSnoozedAtLeastChange: (String) -> Unit,
  onSaveClick: () -> Unit,
  onDeleteClick: () -> Unit,
  onDeleteConfirmed: () -> Unit,
  onDeleteDismissed: () -> Unit,
  onMoveUpClick: () -> Unit,
  onMoveDownClick: () -> Unit,
) {
  Scaffold(
    modifier = modifier,
    topBar = {
      TopAppBar(
        title = {
          Text(stringResource(if (state.id == null) R.string.smart_list_new else R.string.smart_list_edit))
        },
        navigationIcon = {
          MenuIconButton(
            icon = if (renderAsDetailPane) AppIcons.Fluent.Dismiss else AppIcons.Builder.ArrowLeft,
            contentDescription = stringResource(if (renderAsDetailPane) R.string.acc_close else R.string.cd_back),
            onClick = onBackClick
          )
        },
        actions = {
          if (state.id != null) {
            MenuIconButton(
              icon = AppIcons.Fluent.ArrowUp,
              contentDescription = stringResource(R.string.smart_list_move_up),
              enabled = state.canMoveUp,
              onClick = onMoveUpClick
            )
            MenuIconButton(
              icon = AppIcons.Fluent.ArrowDown,
              contentDescription = stringResource(R.string.smart_list_move_down),
              enabled = state.canMoveDown,
              onClick = onMoveDownClick
            )
          }
          if (state.canDelete) {
            MenuIconButton(
              icon = AppIcons.Fluent.Delete,
              contentDescription = stringResource(R.string.delete),
              onClick = onDeleteClick,
              modifier = Modifier.testTag(smartListDeleteTestTag)
            )
          }
          MenuIconButton(
            icon = AppIcons.Fluent.Checkmark,
            contentDescription = stringResource(R.string.save),
            onClick = onSaveClick,
            modifier = Modifier.testTag(smartListSaveTestTag)
          )
        },
        colors = TopAppbarColor
      )
    }
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(verticalAlignment = Alignment.Top) {
        OutlinedTextField(
          value = state.name,
          onValueChange = onNameChange,
          label = { Text(stringResource(R.string.name)) },
          isError = state.nameError,
          supportingText = if (state.nameError) {
            { Text(stringResource(R.string.smart_list_name_required)) }
          } else {
            null
          },
          singleLine = true,
          modifier = Modifier
            .weight(1f)
            .testTag(smartListNameFieldTestTag)
        )
        IconPicker(
          icons = RoutineIconSet.ALL,
          selectedIndex = state.iconIndex,
          onIconSelected = onIconSelected,
          modifier = Modifier.padding(start = 12.dp, top = 8.dp)
        )
      }
      RoutineColorPicker(
        colors = state.sliderColors,
        selectedIndex = state.colorPosition,
        onColorSelected = onColorSelected,
        hapticFeedbackEnabled = state.hapticFeedbackEnabled,
        modifier = Modifier.fillMaxWidth()
      )
      FormSwitchItem(
        title = stringResource(R.string.pinned),
        checked = state.pinned,
        onCheckedChange = onPinnedChange
      )
      SectionTitle(text = stringResource(R.string.sort))
      ChoiceChipRow(
        options = SmartListSortMode.entries,
        selected = state.sortMode,
        label = { stringResource(it.labelRes()) },
        onSelect = onSortModeSelected
      )
      SectionTitle(text = stringResource(R.string.smart_list_filters))
      FilterGroups(state = state, onGroupToggle = onGroupToggle, onTagToggle = onTagToggle)
      if (state.tags.isNotEmpty()) {
        ChoiceChipRow(
          options = TagMatchMode.entries,
          selected = state.tagMatchMode,
          label = {
            stringResource(
              if (it == TagMatchMode.ANY) R.string.smart_list_match_any_tag else R.string.smart_list_match_all_tags
            )
          },
          onSelect = onTagMatchModeSelected
        )
      }
      FilterLabel(text = stringResource(R.string.smart_list_min_priority))
      ChoiceChipRow(
        options = PRIORITY_OPTIONS,
        selected = state.minPriority,
        label = { stringResource(it.labelRes()) },
        onSelect = onMinPrioritySelected,
        chipTestTag = { smartListMinPriorityTestTag(it) }
      )
      FilterLabel(text = stringResource(R.string.smart_list_max_priority))
      ChoiceChipRow(
        options = PRIORITY_OPTIONS,
        selected = state.maxPriority,
        label = { stringResource(it.labelRes()) },
        onSelect = onMaxPrioritySelected,
        chipTestTag = { smartListMaxPriorityTestTag(it) }
      )
      FilterLabel(text = stringResource(R.string.builder_date))
      ChoiceChipRow(
        options = SmartListDateWindow.entries,
        selected = state.dateWindow,
        label = { stringResource(it.labelRes()) },
        onSelect = onDateWindowSelected
      )
      FilterLabel(text = stringResource(R.string.smart_list_has_location))
      TriStateChipRow(selected = state.hasLocation, onSelect = onHasLocationSelected)
      FilterLabel(text = stringResource(R.string.smart_list_has_checklist))
      TriStateChipRow(selected = state.hasChecklist, onSelect = onHasChecklistSelected)
      OutlinedTextField(
        value = state.snoozedAtLeast,
        onValueChange = onSnoozedAtLeastChange,
        label = { Text(stringResource(R.string.smart_list_snoozed_at_least)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
    }
  }

  if (state.isDeleteConfirmationVisible) {
    AlertDialog(
      onDismissRequest = onDeleteDismissed,
      text = { Text(stringResource(R.string.smart_list_delete_confirm)) },
      confirmButton = {
        TextButton(
          onClick = onDeleteConfirmed,
          modifier = Modifier.testTag(smartListDeleteConfirmTestTag)
        ) { Text(stringResource(R.string.delete)) }
      },
      dismissButton = {
        TextButton(onClick = onDeleteDismissed) { Text(stringResource(R.string.cancel)) }
      }
    )
  }
}

@Composable
private fun FilterGroups(
  modifier: Modifier = Modifier,
  state: SmartListEditState,
  onGroupToggle: (String) -> Unit,
  onTagToggle: (String) -> Unit,
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (state.groups.isNotEmpty()) {
      FilterLabel(text = stringResource(R.string.groups))
      MultiChipRow(options = state.groups, selectedIds = state.selectedGroupIds, onToggle = onGroupToggle)
    }
    if (state.tags.isNotEmpty()) {
      FilterLabel(text = stringResource(R.string.tags))
      MultiChipRow(options = state.tags, selectedIds = state.selectedTagIds, onToggle = onTagToggle)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiChipRow(
  modifier: Modifier = Modifier,
  options: List<SmartListOption>,
  selectedIds: Set<String>,
  onToggle: (String) -> Unit,
) {
  FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    options.forEach { option ->
      FilterChip(
        modifier = Modifier.testTag(smartListTagChipTestTag(option.id)),
        selected = option.id in selectedIds,
        onClick = { onToggle(option.id) },
        label = { Text(option.title) }
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceChipRow(
  modifier: Modifier = Modifier,
  options: List<T>,
  selected: T,
  label: @Composable (T) -> String,
  onSelect: (T) -> Unit,
  chipTestTag: (T) -> String? = { null },
) {
  FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    options.forEach { option ->
      FilterChip(
        modifier = chipTestTag(option)?.let { Modifier.testTag(it) } ?: Modifier,
        selected = option == selected,
        onClick = { onSelect(option) },
        label = { Text(label(option)) }
      )
    }
  }
}

@Composable
private fun TriStateChipRow(
  modifier: Modifier = Modifier,
  selected: Boolean?,
  onSelect: (Boolean?) -> Unit,
) {
  ChoiceChipRow(
    modifier = modifier,
    options = listOf(null, true, false),
    selected = selected,
    label = {
      stringResource(
        when (it) {
          true -> R.string.yes
          false -> R.string.no
          null -> R.string.smart_list_any
        }
      )
    },
    onSelect = onSelect
  )
}

@Composable
private fun SectionTitle(modifier: Modifier = Modifier, text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleMedium,
    color = MaterialTheme.colorScheme.primary,
    modifier = modifier.padding(top = 8.dp)
  )
}

@Composable
private fun FilterLabel(modifier: Modifier = Modifier, text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier
  )
}

private val PRIORITY_OPTIONS: List<ReminderPriority?> = listOf(null) + ReminderPriority.entries

@StringRes
private fun SmartListSortMode.labelRes(): Int = when (this) {
  SmartListSortMode.DATE -> R.string.smart_list_sort_event_date
  SmartListSortMode.PRIORITY -> R.string.priority
  SmartListSortMode.NAME -> R.string.sort_by_name
  SmartListSortMode.CREATED -> R.string.sort_by_date
}

@StringRes
private fun SmartListDateWindow.labelRes(): Int = when (this) {
  SmartListDateWindow.ANY -> R.string.smart_list_any
  SmartListDateWindow.OVERDUE -> R.string.smart_list_overdue
  SmartListDateWindow.TODAY -> R.string.smart_list_today
  SmartListDateWindow.NEXT_7_DAYS -> R.string.smart_list_next_7_days
  SmartListDateWindow.THIS_MONTH -> R.string.smart_list_this_month
  SmartListDateWindow.NO_DATE -> R.string.no_date
}

@StringRes
private fun ReminderPriority?.labelRes(): Int = when (this) {
  null -> R.string.smart_list_any
  ReminderPriority.LOWEST -> R.string.priority_lowest
  ReminderPriority.LOW -> R.string.priority_low
  ReminderPriority.NORMAL -> R.string.priority_normal
  ReminderPriority.HIGH -> R.string.priority_high
  ReminderPriority.HIGHEST -> R.string.priority_highest
}

@Preview(showBackground = true)
@Composable
private fun SmartListEditScreenPreview() {
  AppTheme {
    SmartListEditScreen(
      state = SmartListEditState(
        id = "1",
        name = "Work",
        groups = listOf(SmartListOption("g1", "Work"), SmartListOption("g2", "Home")),
        selectedGroupIds = setOf("g1"),
        canDelete = true
      ),
      onBackClick = {},
      onNameChange = {},
      onIconSelected = {},
      onColorSelected = {},
      onPinnedChange = {},
      onSortModeSelected = {},
      onGroupToggle = {},
      onTagToggle = {},
      onTagMatchModeSelected = {},
      onMinPrioritySelected = {},
      onMaxPrioritySelected = {},
      onDateWindowSelected = {},
      onHasLocationSelected = {},
      onHasChecklistSelected = {},
      onSnoozedAtLeastChange = {},
      onSaveClick = {},
      onDeleteClick = {},
      onDeleteConfirmed = {},
      onDeleteDismissed = {},
      onMoveUpClick = {},
      onMoveDownClick = {},
    )
  }
}
