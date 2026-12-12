package com.github.naz013.ui.common.compose.foundation

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.runtime.Composable

/**
 * Trailing-content swap for the app's multiselect pattern (see `docs/multiselect.md`): renders a
 * checkbox while a list is in selection mode, falling back to the item's normal trailing
 * [content] (typically a per-item overflow menu) otherwise. Use this inside a list item's
 * `trailingContent` slot. Items with their own background color should pass [colors] that
 * contrast with it.
 */
@Composable
fun BoxScope.SelectionOverlay(
  isSelectionMode: Boolean,
  isSelected: Boolean,
  onToggleSelected: () -> Unit,
  colors: CheckboxColors = CheckboxDefaults.colors(),
  content: @Composable BoxScope.() -> Unit,
) {
  if (isSelectionMode) {
    Checkbox(checked = isSelected, onCheckedChange = { onToggleSelected() }, colors = colors)
  } else {
    content()
  }
}
