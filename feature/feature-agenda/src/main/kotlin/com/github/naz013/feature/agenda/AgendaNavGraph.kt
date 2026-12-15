package com.github.naz013.feature.agenda

import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.github.naz013.feature.agenda.smartlist.SmartListEditScreen
import com.github.naz013.feature.agenda.smartlist.SmartListEditState
import com.github.naz013.feature.agenda.smartlist.SmartListEditViewModel
import com.github.naz013.navigation.popDeleted
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.compose.AppIcons
import com.github.naz013.ui.common.compose.foundation.navigation.DetailPanePlaceholder
import com.github.naz013.ui.common.permission.rememberPermissionRequesterRationale
import com.github.naz013.ui.common.livedata.ObserveEvent
import com.github.naz013.common.Permissions
import com.github.naz013.feature.common.viewmodel.PendingEntity
import com.github.naz013.ui.common.compose.foundation.snackbar.PendingDeleteHost
import com.github.naz013.ui.common.compose.foundation.snackbar.UndoDeleteHost
import com.github.naz013.ui.common.compose.foundation.snackbar.rememberUndoSnackbarDispatcher
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.agendaEntries(
  backStack: MutableList<NavKey>,
  selectedItemId: String?,
  onOpenReminderPreview: (id: String) -> Unit,
  onOpenReminderEdit: (id: String) -> Unit,
  onOpenNewReminder: () -> Unit,
  onOpenNewTodo: () -> Unit,
  onOpenBirthdayPreview: (id: String) -> Unit,
  onOpenBirthdayEdit: (id: String) -> Unit,
  onOpenNewBirthday: () -> Unit,
  onOpenArchive: () -> Unit,
  onOpenGroups: () -> Unit,
  onOpenTags: () -> Unit,
  onOpenProVersion: () -> Unit,
) {
  entry<AgendaNavKey.List>(
    metadata = ListDetailSceneStrategy.listPane(
      detailPlaceholder = {
        DetailPanePlaceholder(
          text = stringResource(R.string.select_reminder_or_birthday_to_see_details),
          icon = AppIcons.Fluent.Calendar,
        )
      },
    ),
  ) {
    AgendaEntry(
      backStack = backStack,
      selectedItemId = selectedItemId,
      onOpenReminderPreview = onOpenReminderPreview,
      onOpenReminderEdit = onOpenReminderEdit,
      onOpenNewReminder = onOpenNewReminder,
      onOpenNewTodo = onOpenNewTodo,
      onOpenBirthdayPreview = onOpenBirthdayPreview,
      onOpenBirthdayEdit = onOpenBirthdayEdit,
      onOpenNewBirthday = onOpenNewBirthday,
      onOpenArchive = onOpenArchive,
      onOpenGroups = onOpenGroups,
      onOpenTags = onOpenTags,
      onOpenProVersion = onOpenProVersion,
    )
  }
  entry<AgendaNavKey.SmartListEdit> { key -> SmartListEditEntry(key, backStack, onOpenProVersion) }
}

@Composable
private fun AgendaEntry(
  backStack: MutableList<NavKey>,
  selectedItemId: String?,
  onOpenReminderPreview: (id: String) -> Unit,
  onOpenReminderEdit: (id: String) -> Unit,
  onOpenNewReminder: () -> Unit,
  onOpenNewTodo: () -> Unit,
  onOpenBirthdayPreview: (id: String) -> Unit,
  onOpenBirthdayEdit: (id: String) -> Unit,
  onOpenNewBirthday: () -> Unit,
  onOpenArchive: () -> Unit,
  onOpenGroups: () -> Unit,
  onOpenTags: () -> Unit,
  onOpenProVersion: () -> Unit,
) {
  val viewModel = koinViewModel<AgendaViewModel>()
  val permissionRequester = rememberPermissionRequesterRationale()
  val snackbarHostState = remember { SnackbarHostState() }
  val undoSnackbarDispatcher = rememberUndoSnackbarDispatcher(snackbarHostState)
  val snackbarScope = rememberCoroutineScope()
  val undoLabel = stringResource(R.string.undo)
  UndoDeleteHost(controller = viewModel.undoDelete, snackbarHostState = snackbarHostState)
  PendingDeleteHost(
    coordinator = viewModel.pendingDeleteCoordinator,
    type = PendingEntity.REMINDER,
    snackbarHostState = snackbarHostState,
  )
  PendingDeleteHost(
    coordinator = viewModel.pendingDeleteCoordinator,
    type = PendingEntity.BIRTHDAY,
    snackbarHostState = snackbarHostState,
  )

  LaunchedEffect(selectedItemId) { viewModel.onSelectedItemIdChanged(selectedItemId) }

  viewModel.navigationEvent.ObserveEvent { event ->
    when (event) {
      is AgendaViewModel.NavigationEvent.OpenReminderPreview -> {
        onOpenReminderPreview(event.id)
      }

      is AgendaViewModel.NavigationEvent.OpenReminderEdit -> {
        onOpenReminderEdit(event.id)
      }

      AgendaViewModel.NavigationEvent.OpenNewReminder -> {
        onOpenNewReminder()
      }

      AgendaViewModel.NavigationEvent.OpenNewTodo -> {
        onOpenNewTodo()
      }

      is AgendaViewModel.NavigationEvent.OpenBirthdayPreview -> {
        onOpenBirthdayPreview(event.id)
      }

      is AgendaViewModel.NavigationEvent.OpenBirthdayEdit -> {
        onOpenBirthdayEdit(event.id)
      }

      AgendaViewModel.NavigationEvent.OpenNewBirthday -> {
        onOpenNewBirthday()
      }

      AgendaViewModel.NavigationEvent.OpenArchive -> {
        onOpenArchive()
      }

      AgendaViewModel.NavigationEvent.OpenGroups -> {
        onOpenGroups()
      }

      AgendaViewModel.NavigationEvent.OpenTags -> {
        onOpenTags()
      }

      is AgendaViewModel.NavigationEvent.OpenSmartListEdit -> {
        backStack.add(AgendaNavKey.SmartListEdit(event.id))
      }

      AgendaViewModel.NavigationEvent.OpenProVersion -> {
        onOpenProVersion()
      }

      is AgendaViewModel.NavigationEvent.ShowRescheduleResult -> {
        if (event.canUndo) {
          undoSnackbarDispatcher.showUndoSnackbar(
            message = event.message,
            actionLabel = undoLabel,
            onUndo = { viewModel.onRescheduleUndoClicked() },
            onTimeout = {},
          )
        } else {
          snackbarScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message = event.message, duration = SnackbarDuration.Short)
          }
        }
      }

      is AgendaViewModel.NavigationEvent.RequestGpsPermission -> {
        permissionRequester.request(
          listOf(Permissions.FOREGROUND_SERVICE, Permissions.FOREGROUND_SERVICE_LOCATION),
          onGranted = { viewModel.toggleReminder(event.id) },
        )
      }
    }
  }

  val state by viewModel.agendaScreenState.collectAsState(AgendaScreenState())
  AgendaScreen(
    state = state,
    snackbarHostState = snackbarHostState,
    onBackClick = { if (backStack.size > 1) backStack.removeLastOrNull() },
    onSearchQueryChange = viewModel::onSearchQueryChange,
    onCategoryToggle = viewModel::onCategoryToggle,
    onSmartListSelected = viewModel::onSmartListSelected,
    onCustomSmartListSelected = viewModel::onCustomSmartListSelected,
    onAddSmartListClick = viewModel::onAddSmartListClick,
    onEditSmartListClick = viewModel::onEditSmartListClick,
    onTagFilterSelected = viewModel::onTagFilterSelected,
    onGroupFilterSelected = viewModel::onGroupFilterSelected,
    onAddReminderClick = viewModel::onAddReminderClick,
    onAddTodoClick = viewModel::onAddTodoClick,
    onAddBirthdayClick = viewModel::onAddBirthdayClick,
    onArchiveClick = viewModel::onArchiveClick,
    onGroupsClick = viewModel::onGroupsClick,
    onTagsClick = viewModel::onTagsClick,
    onItemClick = viewModel::onItemClick,
    onItemLongClick = viewModel::onItemLongClick,
    onAgendaMenuAction = viewModel::onAgendaMenuAction,
    hasScrolledToToday = viewModel.hasScrolledToToday,
    onScrolledToToday = viewModel::onScrolledToToday,
    onSelectionCancel = viewModel::onSelectionCancel,
    onDeleteSelectedClick = viewModel::onDeleteSelectedClick,
    onArchiveSelectedClick = viewModel::onArchiveSelectedClick,
    onRescheduleTodayClick = viewModel::onRescheduleSelectedToday,
    onRescheduleTomorrowClick = viewModel::onRescheduleSelectedTomorrow,
    onReschedulePicked = viewModel::onRescheduleSelectedPicked,
    onViewModeToggle = viewModel::onViewModeToggle,
  )
}

@Composable
private fun SmartListEditEntry(
  key: AgendaNavKey.SmartListEdit,
  backStack: MutableList<NavKey>,
  onOpenProVersion: () -> Unit,
) {
  val viewModel = koinViewModel<SmartListEditViewModel> { parametersOf(key.id) }

  viewModel.navigationEvent.ObserveEvent { event ->
    when (event) {
      SmartListEditViewModel.NavigationEvent.Back -> if (backStack.size > 1) backStack.removeLastOrNull()
      is SmartListEditViewModel.NavigationEvent.Deleted -> backStack.popDeleted { it == key }
      SmartListEditViewModel.NavigationEvent.OpenProVersion -> onOpenProVersion()
    }
  }

  val state by viewModel.state.collectAsState(SmartListEditState())
  SmartListEditScreen(
    state = state,
    onBackClick = { if (backStack.size > 1) backStack.removeLastOrNull() },
    onNameChange = viewModel::onNameChanged,
    onIconSelected = viewModel::onIconSelected,
    onColorSelected = viewModel::onColorSelected,
    onPinnedChange = viewModel::onPinnedChanged,
    onSortModeSelected = viewModel::onSortModeSelected,
    onGroupToggle = viewModel::onGroupToggled,
    onTagToggle = viewModel::onTagToggled,
    onTagMatchModeSelected = viewModel::onTagMatchModeSelected,
    onMinPrioritySelected = viewModel::onMinPrioritySelected,
    onMaxPrioritySelected = viewModel::onMaxPrioritySelected,
    onDateWindowSelected = viewModel::onDateWindowSelected,
    onHasLocationSelected = viewModel::onHasLocationSelected,
    onHasChecklistSelected = viewModel::onHasChecklistSelected,
    onSnoozedAtLeastChange = viewModel::onSnoozedAtLeastChanged,
    onSaveClick = viewModel::onSaveClick,
    onDeleteClick = viewModel::onDeleteClick,
    onDeleteConfirmed = viewModel::onDeleteConfirmed,
    onDeleteDismissed = viewModel::onDeleteDismissed,
    onMoveUpClick = viewModel::onMoveUp,
    onMoveDownClick = viewModel::onMoveDown,
  )
}
