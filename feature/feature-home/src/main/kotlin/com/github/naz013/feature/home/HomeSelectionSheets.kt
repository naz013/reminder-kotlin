package com.github.naz013.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.compose.AppIcons
import com.github.naz013.ui.common.compose.foundation.component.AppModalBottomSheet
import com.github.naz013.ui.common.compose.foundation.component.BottomSheetHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoveToGroupSheet(
  modifier: Modifier = Modifier,
  groups: List<GroupOption>,
  onDismissRequest: () -> Unit,
  onGroupClick: (String) -> Unit,
) {
  AppModalBottomSheet(
    modifier = modifier,
    onDismissRequest = onDismissRequest,
  ) {
    BottomSheetHeader(title = stringResource(R.string.change_group))
    LazyColumn(modifier = Modifier.padding(bottom = 16.dp)) {
      if (groups.isEmpty()) {
        item { ListItem(headlineContent = { Text(stringResource(R.string.no_groups)) }) }
      }
      items(items = groups, key = { it.id }) { group ->
        ListItem(
          modifier = Modifier.clickable { onGroupClick(group.id) },
          headlineContent = { Text(group.title) },
          leadingContent = {
            Icon(painter = AppIcons.Fluent.Group, contentDescription = null, tint = group.color)
          },
        )
      }
    }
  }
}
