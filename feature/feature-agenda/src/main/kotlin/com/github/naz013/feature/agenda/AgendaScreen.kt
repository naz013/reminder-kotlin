package com.github.naz013.feature.agenda

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.github.naz013.domain.Tag
import com.github.naz013.domain.reminder.v2.GroupV2
import com.github.naz013.logic.reminder.AgendaViewMode
import com.github.naz013.logic.reminder.smartlist.SmartListFilter
import com.github.naz013.ui.agenda.AgendaCategory
import com.github.naz013.ui.agenda.AgendaMenuAction
import com.github.naz013.ui.agenda.BirthdayAgendaRow
import com.github.naz013.ui.agenda.ReminderAgendaRow
import com.github.naz013.ui.agenda.UiAgendaBirthday
import com.github.naz013.ui.agenda.UiAgendaGoogleCalendarEvent
import com.github.naz013.ui.agenda.UiAgendaHeader
import com.github.naz013.ui.agenda.UiAgendaItem
import com.github.naz013.ui.agenda.UiAgendaReminder
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.compose.AppIcons
import com.github.naz013.ui.common.compose.AppTheme
import com.github.naz013.ui.common.compose.foundation.MenuIconButton
import com.github.naz013.ui.common.compose.foundation.SelectionTopBar
import com.github.naz013.ui.common.compose.foundation.component.AppDropdownMenu
import com.github.naz013.ui.common.compose.foundation.component.AppModalBottomSheet
import com.github.naz013.ui.common.compose.foundation.component.BottomSheetHeader
import com.github.naz013.ui.common.compose.foundation.component.EmptyState
import com.github.naz013.ui.common.compose.foundation.component.PopupMenuItem
import com.github.naz013.ui.common.compose.foundation.component.RescheduleTargetSheet
import com.github.naz013.ui.common.compose.foundation.component.SearchBar
import com.github.naz013.ui.common.icon.DrawableCatalog
import org.threeten.bp.LocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AgendaScreen(
  state: AgendaScreenState,
  onBackClick: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onCategoryToggle: (AgendaCategory) -> Unit,
  onSmartListSelected: (SmartListFilter?) -> Unit,
  onCustomSmartListSelected: (String?) -> Unit,
  onAddSmartListClick: () -> Unit,
  onEditSmartListClick: (String) -> Unit,
  onTagFilterSelected: (String?) -> Unit,
  onGroupFilterSelected: (String?) -> Unit,
  onAddReminderClick: () -> Unit,
  onAddTodoClick: () -> Unit,
  onAddBirthdayClick: () -> Unit,
  onArchiveClick: () -> Unit,
  onGroupsClick: () -> Unit,
  onTagsClick: () -> Unit,
  onItemClick: (UiAgendaItem) -> Unit,
  onItemLongClick: (String) -> Unit,
  onAgendaMenuAction: (UiAgendaItem, AgendaMenuAction) -> Unit,
  hasScrolledToToday: Boolean,
  onScrolledToToday: () -> Unit,
  onSelectionCancel: () -> Unit,
  onDeleteSelectedClick: () -> Unit,
  onArchiveSelectedClick: () -> Unit,
  onRescheduleTodayClick: () -> Unit,
  onRescheduleTomorrowClick: () -> Unit,
  onReschedulePicked: (LocalDateTime) -> Unit,
  onViewModeToggle: () -> Unit,
  modifier: Modifier = Modifier,
  snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
  val lazyListState = rememberLazyListState()
  val isScrolled by remember { derivedStateOf { lazyListState.canScrollBackward } }
  val headerContainerColor by animateColorAsState(
    targetValue = if (isScrolled) {
      MaterialTheme.colorScheme.surfaceContainer
    } else {
      MaterialTheme.colorScheme.background
    },
    label = "agendaHeaderContainerColor",
  )
  var showFilterSheet by remember { mutableStateOf(false) }
  var showRescheduleSheet by remember { mutableStateOf(false) }
  // Seeded from the ViewModel-persisted flag rather than always starting false, since navigating
  // away to a reminder/birthday preview and back tears down and recreates this composable - a
  // plain `remember { false }` here would forget that today was already scrolled to and jump
  // back there again on return.
  val scrolledToToday = remember { mutableStateOf(hasScrolledToToday) }
  val readyListState = state.listState as? ListState.Ready
  val todayScrollTargetId = state.todayScrollTargetId
  if (!scrolledToToday.value && readyListState != null && todayScrollTargetId != null) {
    LaunchedEffect(todayScrollTargetId) {
      val index = readyListState.items.indexOfFirst { it.id == todayScrollTargetId }
      if (index >= 0) {
        lazyListState.scrollToItem(index)
      }
      scrolledToToday.value = true
      onScrolledToToday()
    }
  }
  val hasActiveFilters = state.selectedCategories != AgendaCategory.entries.toSet() ||
    state.selectedSmartList != null ||
    state.selectedCustomSmartListId != null ||
    state.selectedTagId != null ||
    state.selectedGroupId != null
  val isSelectionMode = state.selectedCount > 0
  val canArchiveSelection = (readyListState?.items ?: emptyList())
    .let { items ->
      items.any { it is UiAgendaReminder && it.isSelected } &&
        items.none { it is UiAgendaBirthday && it.isSelected }
    }

  BackHandler(enabled = isSelectionMode) { onSelectionCancel() }

  Scaffold(
    modifier = modifier,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      if (isSelectionMode) {
        AgendaSelectionTopBar(
          selectedCount = state.selectedCount,
          canArchiveSelection = canArchiveSelection,
          onCancelClick = onSelectionCancel,
          onDeleteClick = onDeleteSelectedClick,
          onArchiveClick = onArchiveSelectedClick,
          onRescheduleClick = { showRescheduleSheet = true },
        )
      } else {
        Surface(color = headerContainerColor) {
          Column {
            AgendaTopBar(
              onBackClick = onBackClick,
              onAddReminderClick = onAddReminderClick,
              onAddTodoClick = onAddTodoClick,
              onAddBirthdayClick = onAddBirthdayClick,
              onArchiveClick = onArchiveClick,
              onGroupsClick = onGroupsClick,
              onTagsClick = onTagsClick,
              onFilterClick = { showFilterSheet = true },
              hasActiveFilters = hasActiveFilters,
              viewMode = state.viewMode,
              onViewModeToggle = onViewModeToggle,
            )

            if (state.hasAnyItems) {
              SearchBar(
                query = state.searchQuery,
                onQueryChange = onSearchQueryChange,
                placeholder = stringResource(R.string.search),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 8.dp),
              )
            }
          }
        }
      }
    },
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
    ) {
      when (val listState = state.listState) {
        is ListState.Loading -> {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .weight(1f),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator()
          }
        }

        is ListState.Empty -> {
          EmptyState(
            icon = AppIcons.Fluent.CalendarAgenda,
            message = stringResource(R.string.no_events),
            modifier = Modifier
              .fillMaxSize()
              .weight(1f),
          )
        }

        is ListState.Ready -> {
          when (state.viewMode) {
            AgendaViewMode.LIST -> {
              AgendaList(
                items = listState.items,
                lazyListState = lazyListState,
                isSelectionMode = isSelectionMode,
                onItemClick = onItemClick,
                onItemLongClick = onItemLongClick,
                onAgendaMenuAction = onAgendaMenuAction,
                modifier = Modifier
                  .fillMaxSize()
                  .weight(1f),
              )
            }

            AgendaViewMode.MATRIX -> {
              AgendaMatrixView(
                reminders = listState.items.filterIsInstance<UiAgendaReminder>(),
                isSelectionMode = isSelectionMode,
                onItemClick = onItemClick,
                onItemLongClick = onItemLongClick,
                onAgendaMenuAction = onAgendaMenuAction,
                modifier = Modifier
                  .fillMaxSize()
                  .weight(1f),
              )
            }
          }
        }
      }
    }
  }

  if (showFilterSheet) {
    AgendaFilterBottomSheet(
      state = state,
      hasActiveFilters = hasActiveFilters,
      onDismissRequest = { showFilterSheet = false },
      onCategoryToggle = onCategoryToggle,
      onSmartListSelected = onSmartListSelected,
      onCustomSmartListSelected = onCustomSmartListSelected,
      onAddSmartListClick = {
        showFilterSheet = false
        onAddSmartListClick()
      },
      onEditSmartListClick = {
        showFilterSheet = false
        onEditSmartListClick(it)
      },
      onTagFilterSelected = onTagFilterSelected,
      onGroupFilterSelected = onGroupFilterSelected,
    )
  }
  if (showRescheduleSheet) {
    RescheduleTargetSheet(
      onDismissRequest = { showRescheduleSheet = false },
      onTodayClick = {
        showRescheduleSheet = false
        onRescheduleTodayClick()
      },
      onTomorrowClick = {
        showRescheduleSheet = false
        onRescheduleTomorrowClick()
      },
      onPicked = {
        showRescheduleSheet = false
        onReschedulePicked(it)
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgendaFilterBottomSheet(
  state: AgendaScreenState,
  hasActiveFilters: Boolean,
  onDismissRequest: () -> Unit,
  onCategoryToggle: (AgendaCategory) -> Unit,
  onSmartListSelected: (SmartListFilter?) -> Unit,
  onCustomSmartListSelected: (String?) -> Unit,
  onAddSmartListClick: () -> Unit,
  onEditSmartListClick: (String) -> Unit,
  onTagFilterSelected: (String?) -> Unit,
  onGroupFilterSelected: (String?) -> Unit,
) {
  AppModalBottomSheet(
    onDismissRequest = onDismissRequest,
  ) {
    Column(
      modifier = Modifier
        .verticalScroll(rememberScrollState())
        .padding(bottom = 16.dp),
    ) {
      BottomSheetHeader(title = stringResource(R.string.filter))

      FilterSection(title = stringResource(R.string.type)) {
        CategoryChipRow(selected = state.selectedCategories, onToggle = onCategoryToggle)
      }

      FilterSection(title = stringResource(R.string.smart_lists)) {
        SmartListChipRow(
          selected = state.selectedSmartList,
          onSelect = onSmartListSelected,
          customLists = state.customSmartLists,
          selectedCustomId = state.selectedCustomSmartListId,
          onCustomSelect = onCustomSmartListSelected,
          onAddClick = onAddSmartListClick,
          onEditClick = onEditSmartListClick,
        )
      }

      FilterSection(title = stringResource(R.string.tags)) {
        if (state.availableTags.isEmpty()) {
          Text(
            text = stringResource(R.string.no_tags),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          TagFilterChipRow(
            tags = state.availableTags,
            selected = state.selectedTagId,
            onSelect = onTagFilterSelected,
          )
        }
      }

      FilterSection(title = stringResource(R.string.groups)) {
        if (state.availableGroups.isEmpty()) {
          Text(
            text = stringResource(R.string.no_groups),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          GroupFilterChipRow(
            groups = state.availableGroups,
            selected = state.selectedGroupId,
            onSelect = onGroupFilterSelected,
          )
        }
      }

      if (hasActiveFilters) {
        Button(
          onClick = {
            AgendaCategory.entries.forEach { category ->
              if (category !in state.selectedCategories) onCategoryToggle(category)
            }
            onSmartListSelected(null)
            onCustomSmartListSelected(null)
            onTagFilterSelected(null)
            onGroupFilterSelected(null)
          },
          modifier = Modifier.padding(horizontal = 16.dp),
        ) {
          Text(stringResource(R.string.filters_reset))
        }
      }
    }
  }
}

@Composable
private fun FilterSection(
  title: String,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Column(modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
    Text(text = title, style = MaterialTheme.typography.titleSmall)
    Box(modifier = Modifier.padding(top = 8.dp)) {
      content()
    }
  }
}

@Composable
private fun AgendaList(
  items: List<UiAgendaItem>,
  lazyListState: LazyListState,
  isSelectionMode: Boolean,
  onItemClick: (UiAgendaItem) -> Unit,
  onItemLongClick: (String) -> Unit,
  onAgendaMenuAction: (UiAgendaItem, AgendaMenuAction) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    state = lazyListState,
    modifier = modifier,
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    items(items, key = { it.id }) { item ->
      when (item) {
        is UiAgendaHeader -> {
          Text(
            text = item.text,
            style = MaterialTheme.typography.titleMediumEmphasized,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
          )
        }

        is UiAgendaReminder -> {
          ReminderAgendaRow(
            item = item,
            onClick = { onItemClick(item) },
            onMenuAction = { action -> onAgendaMenuAction(item, action) },
            modifier = Modifier.animateItem(),
            onLongClick = { onItemLongClick(item.id) },
            isSelectionMode = isSelectionMode,
            onToggleSelected = { onItemClick(item) },
          )
        }

        is UiAgendaBirthday -> {
          BirthdayAgendaRow(
            item = item,
            onClick = { onItemClick(item) },
            onMenuAction = { action -> onAgendaMenuAction(item, action) },
            modifier = Modifier.animateItem(),
            onLongClick = { onItemLongClick(item.id) },
            isSelectionMode = isSelectionMode,
            onToggleSelected = { onItemClick(item) },
          )
        }

        // This screen's data source (UiAgendaItemAdapter.convertV2) only ever produces
        // reminders/birthdays - Google Calendar events are shown in the Calendar screens instead.
        is UiAgendaGoogleCalendarEvent -> Unit
      }
    }
  }
}

/**
 * Alternate, priority x urgency layout for the same filtered reminder set [AgendaList] renders -
 * birthdays are excluded since they carry no priority concept to classify by. Cells are plain
 * (non-lazy) columns inside one scrolling [LazyVerticalGrid] rather than each having its own
 * nested scroll state, which keeps a quadrant with many reminders from fighting the grid for
 * scroll gestures.
 */
@Composable
private fun AgendaMatrixView(
  reminders: List<UiAgendaReminder>,
  isSelectionMode: Boolean,
  onItemClick: (UiAgendaItem) -> Unit,
  onItemLongClick: (String) -> Unit,
  onAgendaMenuAction: (UiAgendaItem, AgendaMenuAction) -> Unit,
  modifier: Modifier = Modifier,
) {
  val groups = remember(reminders) { classifyIntoQuadrants(reminders) }
  if (groups.values.all { it.isEmpty() }) {
    EmptyState(
      icon = AppIcons.Fluent.CalendarAgenda,
      message = stringResource(R.string.no_events),
      modifier = modifier,
    )
    return
  }
  LazyVerticalGrid(
    columns = GridCells.Fixed(2),
    modifier = modifier,
    contentPadding = PaddingValues(12.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    EisenhowerQuadrant.entries.forEach { quadrant ->
      item(key = quadrant.name) {
        MatrixQuadrantCell(
          quadrant = quadrant,
          items = groups[quadrant].orEmpty(),
          isSelectionMode = isSelectionMode,
          onItemClick = onItemClick,
          onItemLongClick = onItemLongClick,
          onAgendaMenuAction = onAgendaMenuAction,
        )
      }
    }
  }
}

@Composable
private fun MatrixQuadrantCell(
  quadrant: EisenhowerQuadrant,
  items: List<UiAgendaReminder>,
  isSelectionMode: Boolean,
  onItemClick: (UiAgendaItem) -> Unit,
  onItemLongClick: (String) -> Unit,
  onAgendaMenuAction: (UiAgendaItem, AgendaMenuAction) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .background(MaterialTheme.colorScheme.surfaceContainerLow)
      .padding(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = "${stringResource(quadrant.titleRes())} (${items.size})",
      style = MaterialTheme.typography.titleSmall,
    )
    items.forEach { item ->
      ReminderAgendaRow(
        item = item,
        onClick = { onItemClick(item) },
        onMenuAction = { action -> onAgendaMenuAction(item, action) },
        onLongClick = { onItemLongClick(item.id) },
        isSelectionMode = isSelectionMode,
        onToggleSelected = { onItemClick(item) },
      )
    }
  }
}

private fun EisenhowerQuadrant.titleRes(): Int =
  when (this) {
    EisenhowerQuadrant.DO_FIRST -> R.string.agenda_matrix_do_first
    EisenhowerQuadrant.SCHEDULE -> R.string.agenda_matrix_schedule
    EisenhowerQuadrant.DELEGATE -> R.string.agenda_matrix_delegate
    EisenhowerQuadrant.SOMEDAY -> R.string.agenda_matrix_someday
  }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryChipRow(
  selected: Set<AgendaCategory>,
  onToggle: (AgendaCategory) -> Unit,
  modifier: Modifier = Modifier,
) {
  FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    AgendaCategory.entries.forEach { category ->
      val isSelected = category in selected
      FilterChip(
        selected = isSelected,
        onClick = { onToggle(category) },
        label = { FilterChipLabel(text = stringResource(category.titleRes()), selected = isSelected) },
      )
    }
  }
}

private fun AgendaCategory.titleRes(): Int =
  when (this) {
    AgendaCategory.REMINDERS -> R.string.reminders
    AgendaCategory.SHOPPING -> R.string.shopping_lists
    AgendaCategory.LOCATION -> R.string.location
    AgendaCategory.BIRTHDAYS -> R.string.birthdays
  }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmartListChipRow(
  selected: SmartListFilter?,
  onSelect: (SmartListFilter?) -> Unit,
  customLists: List<AgendaSmartListChip>,
  selectedCustomId: String?,
  onCustomSelect: (String?) -> Unit,
  onAddClick: () -> Unit,
  onEditClick: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    SmartListFilter.entries.forEach { filter ->
      val isSelected = filter == selected
      FilterChip(
        selected = isSelected,
        onClick = { onSelect(filter) },
        label = { FilterChipLabel(text = stringResource(filter.titleRes()), selected = isSelected) },
      )
    }
    customLists.forEach { smartList ->
      val isSelected = smartList.id == selectedCustomId
      FilterChip(
        selected = isSelected,
        onClick = { onCustomSelect(smartList.id) },
        label = {
          FilterChipLabel(
            text = stringResource(R.string.smart_list_chip_label, smartList.name, smartList.count),
            selected = isSelected,
          )
        },
        trailingIcon = {
          Icon(
            painter = AppIcons.Fluent.Edit,
            contentDescription = stringResource(R.string.smart_list_edit),
            modifier = Modifier
              .size(FilterChipDefaults.IconSize)
              .clickable { onEditClick(smartList.id) },
          )
        },
      )
    }
    FilterChip(
      selected = false,
      onClick = onAddClick,
      label = { FilterChipLabel(text = stringResource(R.string.smart_list_new), selected = false) },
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

private fun SmartListFilter.titleRes(): Int =
  when (this) {
    SmartListFilter.TODAY -> R.string.smart_list_today
    SmartListFilter.OVERDUE -> R.string.smart_list_overdue
    SmartListFilter.THIS_WEEK -> R.string.smart_list_this_week
    SmartListFilter.NO_GROUP -> R.string.smart_list_no_group
  }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagFilterChipRow(
  tags: List<Tag>,
  selected: String?,
  onSelect: (String?) -> Unit,
  modifier: Modifier = Modifier,
) {
  FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    tags.forEach { tag ->
      val isSelected = tag.id == selected
      FilterChip(
        selected = isSelected,
        onClick = { onSelect(tag.id) },
        label = { FilterChipLabel(text = tag.name, selected = isSelected) },
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupFilterChipRow(
  groups: List<GroupV2>,
  selected: String?,
  onSelect: (String?) -> Unit,
  modifier: Modifier = Modifier,
) {
  FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    groups.forEach { group ->
      val isSelected = group.uuId == selected
      FilterChip(
        selected = isSelected,
        onClick = { onSelect(group.uuId) },
        label = { FilterChipLabel(text = group.title, selected = isSelected) },
      )
    }
  }
}

@Composable
private fun FilterChipLabel(
  text: String,
  selected: Boolean,
) {
  Text(
    text = text,
    style = if (selected) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
  )
}

private enum class AgendaSelectionAction { RESCHEDULE, ARCHIVE, DELETE }

@Composable
private fun AgendaSelectionTopBar(
  selectedCount: Int,
  canArchiveSelection: Boolean,
  onCancelClick: () -> Unit,
  onDeleteClick: () -> Unit,
  onArchiveClick: () -> Unit,
  onRescheduleClick: () -> Unit,
) {
  SelectionTopBar(
    title = stringResource(R.string.selected_count, selectedCount),
    onCancelClick = onCancelClick,
    actions = buildList {
      if (canArchiveSelection) {
        add(
          PopupMenuItem(
            id = AgendaSelectionAction.RESCHEDULE.ordinal,
            title = stringResource(R.string.reschedule_action),
            iconRes = DrawableCatalog.Fluent.ClockAlarm,
          ),
        )
        add(
          PopupMenuItem(
            id = AgendaSelectionAction.ARCHIVE.ordinal,
            title = stringResource(R.string.move_to_archive),
            iconRes = DrawableCatalog.Fluent.Archive,
          ),
        )
      }
      add(
        PopupMenuItem(
          id = AgendaSelectionAction.DELETE.ordinal,
          title = stringResource(R.string.delete),
          iconRes = DrawableCatalog.Fluent.Delete,
        ),
      )
    },
    onActionClick = { id ->
      when (AgendaSelectionAction.entries[id]) {
        AgendaSelectionAction.RESCHEDULE -> onRescheduleClick()
        AgendaSelectionAction.ARCHIVE -> onArchiveClick()
        AgendaSelectionAction.DELETE -> onDeleteClick()
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgendaTopBar(
  onBackClick: () -> Unit,
  onAddReminderClick: () -> Unit,
  onAddTodoClick: () -> Unit,
  onAddBirthdayClick: () -> Unit,
  onArchiveClick: () -> Unit,
  onGroupsClick: () -> Unit,
  onTagsClick: () -> Unit,
  onFilterClick: () -> Unit,
  hasActiveFilters: Boolean,
  viewMode: AgendaViewMode,
  onViewModeToggle: () -> Unit,
) {
  TopAppBar(
    title = { Text(stringResource(R.string.agenda)) },
    navigationIcon = {
      MenuIconButton(
        icon = AppIcons.Builder.ArrowLeft,
        contentDescription = stringResource(R.string.cd_back),
        onClick = onBackClick,
      )
    },
    actions = {
      AddMenuButton(
        onAddReminderClick = onAddReminderClick,
        onAddTodoClick = onAddTodoClick,
        onAddBirthdayClick = onAddBirthdayClick,
      )
      MenuIconButton(
        icon = if (viewMode == AgendaViewMode.LIST) AppIcons.Fluent.Grid else AppIcons.Fluent.List,
        contentDescription = if (viewMode == AgendaViewMode.LIST) {
          stringResource(R.string.agenda_matrix_view)
        } else {
          stringResource(R.string.agenda_list_view)
        },
        onClick = onViewModeToggle,
      )
      BadgedBox(
        badge = { if (hasActiveFilters) Badge() },
      ) {
        MenuIconButton(
          icon = AppIcons.Fluent.Filter,
          contentDescription = stringResource(R.string.filter),
          onClick = onFilterClick,
        )
      }
      OverflowMenuButton(
        onArchiveClick = onArchiveClick,
        onGroupsClick = onGroupsClick,
        onTagsClick = onTagsClick,
      )
    },
    colors = TopAppBarDefaults.topAppBarColors(
      containerColor = Color.Transparent,
      titleContentColor = MaterialTheme.colorScheme.onBackground,
    ),
  )
}

@Composable
private fun AddMenuButton(
  onAddReminderClick: () -> Unit,
  onAddTodoClick: () -> Unit,
  onAddBirthdayClick: () -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  Box {
    MenuIconButton(
      icon = AppIcons.Fluent.Add,
      contentDescription = stringResource(R.string.acc_add),
      onClick = { expanded = true },
      iconColor = MaterialTheme.colorScheme.primary,
    )
    AppDropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      items =
        listOf(
          PopupMenuItem(id = 0, title = stringResource(R.string.reminder), iconRes = DrawableCatalog.Fluent.Alert),
          PopupMenuItem(id = 1, title = stringResource(R.string.todo), iconRes = DrawableCatalog.Fluent.Cart),
          PopupMenuItem(
            id = 2,
            title = stringResource(R.string.birthday),
            iconRes = DrawableCatalog.Fluent.FoodCake,
          ),
        ),
      onItemClick = { id ->
        when (id) {
          0 -> onAddReminderClick()
          1 -> onAddTodoClick()
          2 -> onAddBirthdayClick()
        }
      },
    )
  }
}

@Composable
private fun OverflowMenuButton(
  onArchiveClick: () -> Unit,
  onGroupsClick: () -> Unit,
  onTagsClick: () -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val actions =
    listOf(
      Triple(0, stringResource(R.string.reminders_archive), DrawableCatalog.Fluent.Archive) to onArchiveClick,
      Triple(1, stringResource(R.string.groups), DrawableCatalog.Fluent.Group) to onGroupsClick,
      Triple(2, stringResource(R.string.tags), DrawableCatalog.Builder.Tag) to onTagsClick,
    )
  Box {
    MenuIconButton(
      icon = AppIcons.Fluent.MoreVertical,
      contentDescription = stringResource(R.string.more_options),
      onClick = { expanded = true },
    )
    AppDropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      items = actions.map { (triple, _) ->
        PopupMenuItem(
          id = triple.first,
          title = triple.second,
          iconRes = triple.third
        )
      },
      onItemClick = { id -> actions.firstOrNull { it.first.first == id }?.second?.invoke() },
    )
  }
}

@Preview(showBackground = true)
@Composable
private fun AgendaScreenEmptyPreview() {
  AppTheme {
    AgendaScreen(
      state = AgendaScreenState(listState = ListState.Empty),
      onBackClick = {},
      onSearchQueryChange = {},
      onCategoryToggle = {},
      onSmartListSelected = {},
      onCustomSmartListSelected = {},
      onAddSmartListClick = {},
      onEditSmartListClick = {},
      onTagFilterSelected = {},
      onGroupFilterSelected = {},
      onAddReminderClick = {},
      onAddTodoClick = {},
      onAddBirthdayClick = {},
      onArchiveClick = {},
      onGroupsClick = {},
      onTagsClick = {},
      onItemClick = {},
      onItemLongClick = {},
      onAgendaMenuAction = { _, _ -> },
      hasScrolledToToday = true,
      onScrolledToToday = {},
      onSelectionCancel = {},
      onDeleteSelectedClick = {},
      onArchiveSelectedClick = {},
      onRescheduleTodayClick = {},
      onRescheduleTomorrowClick = {},
      onReschedulePicked = {},
      onViewModeToggle = {},
    )
  }
}
