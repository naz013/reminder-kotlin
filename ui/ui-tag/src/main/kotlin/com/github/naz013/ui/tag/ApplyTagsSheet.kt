package com.github.naz013.ui.tag

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.compose.foundation.component.AppModalBottomSheet
import com.github.naz013.ui.common.compose.foundation.component.BottomSheetHeader

/** Picks tags to add to several items at once; the caller owns the picked ids and applies them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplyTagsSheet(
  modifier: Modifier = Modifier,
  tags: List<TagChipState>,
  selectedTagIds: Set<String>,
  onDismissRequest: () -> Unit,
  onTagClick: (String) -> Unit,
  onManageTagsClick: () -> Unit,
  onApplyClick: () -> Unit,
) {
  AppModalBottomSheet(
    modifier = modifier,
    onDismissRequest = onDismissRequest,
  ) {
    BottomSheetHeader(title = stringResource(R.string.apply_tags))
    Column(
      modifier = Modifier
        .weight(1f, fill = false)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp),
    ) {
      TagChipPicker(
        allTags = tags,
        selectedTagIds = selectedTagIds,
        onToggle = { onTagClick(it.id) },
        onManageTagsClick = onManageTagsClick,
      )
    }
    Button(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      enabled = selectedTagIds.isNotEmpty(),
      onClick = onApplyClick,
    ) {
      Text(stringResource(R.string.save))
    }
  }
}
