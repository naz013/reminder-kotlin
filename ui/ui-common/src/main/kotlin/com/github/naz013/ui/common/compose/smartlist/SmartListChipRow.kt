package com.github.naz013.ui.common.compose.smartlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.compose.AppIcons

data class SmartListChipItem(
  val id: String,
  val name: String,
  val count: Int,
)

fun smartListChipTestTag(id: String): String = "smart_list_chip_$id"

fun smartListEditButtonTestTag(id: String): String = "smart_list_edit_$id"

const val smartListAddChipTestTag = "smart_list_add_chip"

/**
 * Chip row for user-defined smart lists: one chip per item (with an edit button) followed by a
 * "new smart list" chip. [leadingContent] is emitted into the same flow row before the items.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartListChipRow(
  modifier: Modifier = Modifier,
  items: List<SmartListChipItem>,
  selectedId: String?,
  onSelect: (String) -> Unit,
  onAdd: () -> Unit,
  onEdit: (String) -> Unit,
  leadingContent: @Composable () -> Unit = {},
) {
  FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    leadingContent()
    items.forEach { item ->
      val isSelected = item.id == selectedId
      FilterChip(
        selected = isSelected,
        onClick = { onSelect(item.id) },
        modifier = Modifier.testTag(smartListChipTestTag(item.id)),
        label = {
          SmartListChipLabel(
            text = stringResource(R.string.smart_list_chip_label, item.name, item.count),
            selected = isSelected,
          )
        },
        trailingIcon = {
          IconButton(
            onClick = { onEdit(item.id) },
            modifier = Modifier
              .size(32.dp)
              .testTag(smartListEditButtonTestTag(item.id)),
          ) {
            Icon(
              painter = AppIcons.Fluent.Edit,
              contentDescription = stringResource(R.string.smart_list_edit),
              modifier = Modifier.size(FilterChipDefaults.IconSize),
            )
          }
        },
      )
    }
    FilterChip(
      selected = false,
      onClick = onAdd,
      modifier = Modifier.testTag(smartListAddChipTestTag),
      label = { SmartListChipLabel(text = stringResource(R.string.smart_list_new), selected = false) },
      leadingIcon = {
        Icon(
          painter = AppIcons.Fluent.Add,
          contentDescription = null,
          modifier = Modifier.size(FilterChipDefaults.IconSize),
        )
      },
    )
  }
}

@Composable
private fun SmartListChipLabel(
  text: String,
  selected: Boolean,
) {
  Text(
    text = text,
    style = if (selected) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
  )
}
