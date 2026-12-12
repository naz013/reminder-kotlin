package com.github.naz013.feature.routine.list

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.compose.AppIcons
import com.github.naz013.ui.common.compose.TopAppbarColor
import com.github.naz013.ui.common.compose.foundation.MenuIconButton
import com.github.naz013.ui.common.compose.foundation.SelectionTopBar
import com.github.naz013.ui.common.compose.foundation.component.AppDropdownMenu
import com.github.naz013.ui.common.compose.foundation.component.EmptyState
import com.github.naz013.ui.common.compose.foundation.component.PopupMenuItem
import com.github.naz013.ui.common.compose.foundation.component.SearchBar
import com.github.naz013.ui.common.icon.DrawableCatalog
import com.github.naz013.ui.routine.RoutineCard
import com.github.naz013.ui.tag.ApplyTagsSheet
import com.github.naz013.ui.tag.TagChipRow
import com.github.naz013.ui.tag.TagFilterRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoutinesListScreen(
  modifier: Modifier = Modifier,
  state: RoutinesListState,
  onBackClick: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onTagSelected: (String?) -> Unit,
  onSortOrderSelected: (RoutineSortOrder) -> Unit,
  onAddClick: () -> Unit,
  onRoutineClick: (String) -> Unit,
  onStartClick: (String) -> Unit,
  onRoutineLongClick: (String) -> Unit,
  onSelectionCancel: () -> Unit,
  onDeleteSelectedClick: () -> Unit,
  onApplyTagsSelectedClick: () -> Unit,
  onSelectionTagClick: (String) -> Unit,
  onApplyTagsDismiss: () -> Unit,
  onApplyTagsConfirm: () -> Unit,
  onManageTagsClick: () -> Unit,
  snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
  val isSelectionMode = state.selectedCount > 0
  BackHandler(enabled = isSelectionMode) { onSelectionCancel() }

  Scaffold(
    modifier = modifier,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      if (isSelectionMode) {
        RoutinesSelectionTopBar(
          selectedCount = state.selectedCount,
          onCancelClick = onSelectionCancel,
          onApplyTagsClick = onApplyTagsSelectedClick,
          onDeleteClick = onDeleteSelectedClick,
        )
      } else {
        TopAppBar(
          title = { Text(stringResource(R.string.routines)) },
          navigationIcon = {
            MenuIconButton(
              icon = AppIcons.Builder.ArrowLeft,
              contentDescription = stringResource(R.string.cd_back),
              onClick = onBackClick,
            )
          },
          actions = {
            MenuIconButton(
              icon = AppIcons.Fluent.Add,
              contentDescription = stringResource(R.string.new_routine),
              onClick = onAddClick,
              iconColor = MaterialTheme.colorScheme.primary,
            )
            SortMenu(sortOrder = state.sortOrder, onSortOrderSelected = onSortOrderSelected)
          },
          colors = TopAppbarColor,
        )
      }
    },
  ) { padding ->
    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
      SearchBar(
        query = state.query,
        onQueryChange = onSearchQueryChange,
        placeholder = stringResource(R.string.search),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
      )
      TagFilterRow(
        allTags = state.allTags,
        selectedTagId = state.selectedTagId,
        onTagSelected = onTagSelected,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
      )
      when (val listState = state.listState) {
        is RoutinesListDisplayState.Loading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }

        is RoutinesListDisplayState.Empty -> {
          EmptyState(
            modifier = Modifier.fillMaxSize(),
            icon = AppIcons.Builder.Timer,
            message = stringResource(R.string.no_routines),
          )
        }

        is RoutinesListDisplayState.Ready -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
          ) {
            items(listState.routines, key = { it.id }) { routine ->
              val tags = state.tagsByRoutineId[routine.id].orEmpty()
              RoutineCard(
                routine = routine,
                startButtonLabel = stringResource(R.string.start_routine),
                onClick = { onRoutineClick(routine.id) },
                onStartClick = { onStartClick(routine.id) },
                onLongClick = { onRoutineLongClick(routine.id) },
                border = if (routine.isSelected) {
                  BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                } else {
                  null
                },
                isSelectionMode = isSelectionMode,
                onToggleSelected = { onRoutineClick(routine.id) },
                tagsContent = if (tags.isEmpty()) null else ({ TagChipRow(tags = tags) }),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
              )
            }
          }
        }
      }
    }
  }

  state.applyTagsSelection?.let { selectedTagIds ->
    ApplyTagsSheet(
      tags = state.allTags,
      selectedTagIds = selectedTagIds,
      onDismissRequest = onApplyTagsDismiss,
      onTagClick = onSelectionTagClick,
      onManageTagsClick = onManageTagsClick,
      onApplyClick = onApplyTagsConfirm,
    )
  }
}

private enum class RoutinesSelectionAction { APPLY_TAGS, DELETE }

@Composable
private fun RoutinesSelectionTopBar(
  modifier: Modifier = Modifier,
  selectedCount: Int,
  onCancelClick: () -> Unit,
  onApplyTagsClick: () -> Unit,
  onDeleteClick: () -> Unit,
) {
  SelectionTopBar(
    modifier = modifier,
    title = stringResource(R.string.selected_count, selectedCount),
    onCancelClick = onCancelClick,
    actions = listOf(
      PopupMenuItem(
        id = RoutinesSelectionAction.APPLY_TAGS.ordinal,
        title = stringResource(R.string.apply_tags),
        iconRes = DrawableCatalog.Builder.Tag,
      ),
      PopupMenuItem(
        id = RoutinesSelectionAction.DELETE.ordinal,
        title = stringResource(R.string.delete),
        iconRes = DrawableCatalog.Fluent.Delete,
      ),
    ),
    onActionClick = { id ->
      when (RoutinesSelectionAction.entries[id]) {
        RoutinesSelectionAction.APPLY_TAGS -> onApplyTagsClick()
        RoutinesSelectionAction.DELETE -> onDeleteClick()
      }
    },
  )
}

@Composable
private fun SortMenu(
  sortOrder: RoutineSortOrder,
  onSortOrderSelected: (RoutineSortOrder) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  Box {
    MenuIconButton(
      icon = AppIcons.Fluent.ArrowSort,
      contentDescription = stringResource(R.string.sort),
      onClick = { expanded = true },
    )
    AppDropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      items = listOf(
        PopupMenuItem(
          id = RoutineSortOrder.CREATION_DATE.ordinal,
          title = stringResource(R.string.sort_by_date),
          iconRes = if (sortOrder == RoutineSortOrder.CREATION_DATE) DrawableCatalog.Fluent.Checkmark else null,
        ),
        PopupMenuItem(
          id = RoutineSortOrder.NAME.ordinal,
          title = stringResource(R.string.sort_by_name),
          iconRes = if (sortOrder == RoutineSortOrder.NAME) DrawableCatalog.Fluent.Checkmark else null,
        ),
      ),
      onItemClick = { id -> onSortOrderSelected(RoutineSortOrder.entries[id]) },
    )
  }
}
