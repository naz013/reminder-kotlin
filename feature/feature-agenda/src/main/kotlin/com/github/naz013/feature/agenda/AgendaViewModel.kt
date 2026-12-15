package com.github.naz013.feature.agenda

import androidx.annotation.StringRes
import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.naz013.logic.birthday.BirthdayQueryFilter
import com.github.naz013.logic.birthday.BirthdaySmartListPredicate
import com.github.naz013.logic.birthday.DeleteBirthdayUseCase
import com.github.naz013.logic.reminder.usecase.ResolveWaitingTitlesUseCase
import com.github.naz013.logic.reminder.filter.ReminderV2QueryFilterInstance
import com.github.naz013.logic.reminder.usecase.RescheduleRemindersUseCase
import com.github.naz013.logic.reminder.usecase.RestoreReminderStatesUseCase
import com.github.naz013.logic.reminder.usecase.SkipReminderUseCase
import com.github.naz013.logic.reminder.usecase.ToggleReminderStateUseCase
import com.github.naz013.logic.reminder.usecase.TogglePinnedReminderUseCase
import com.github.naz013.logic.reminder.usecase.MoveReminderToArchiveUseCase
import com.github.naz013.common.TextProvider
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.Birthday
import com.github.naz013.domain.Tag
import com.github.naz013.domain.TaggedItemType
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.reminder.v2.GroupV2
import com.github.naz013.domain.reminder.v2.ReminderAction
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.logic.reminder.AgendaViewMode
import com.github.naz013.logic.reminder.ReminderPreferences
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.feature.common.livedata.Event
import com.github.naz013.feature.common.viewmodel.PendingDeleteCoordinator
import com.github.naz013.feature.common.viewmodel.PendingEntity
import com.github.naz013.feature.common.viewmodel.UndoDeleteController
import com.github.naz013.feature.common.viewmodel.pendingIdsOf
import com.github.naz013.feature.common.viewmodel.mutableLiveEventOf
import com.github.naz013.feature.common.viewmodel.stateInWhileSubscribed
import com.github.naz013.analytics.AnalyticsEventSender
import com.github.naz013.analytics.Feature
import com.github.naz013.analytics.FeatureGateTappedEvent
import com.github.naz013.logic.reminder.smartlist.CanCreateSmartListUseCase
import com.github.naz013.logic.reminder.smartlist.GetSmartListRemindersUseCase
import com.github.naz013.logic.reminder.smartlist.ReminderSmartListPredicate
import com.github.naz013.logic.reminder.smartlist.SmartListFilter
import com.github.naz013.logic.reminder.usecase.DeleteReminderUseCase
import com.github.naz013.repository.BirthdayRepository
import com.github.naz013.repository.GroupV2Repository
import com.github.naz013.repository.ReminderV2Repository
import com.github.naz013.repository.SmartListRepository
import com.github.naz013.repository.TagAssignmentRepository
import com.github.naz013.repository.TagRepository
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.compose.smartlist.SmartListChipItem
import com.github.naz013.ui.agenda.AgendaCategory
import com.github.naz013.ui.agenda.AgendaMenuAction
import com.github.naz013.ui.agenda.UiAgendaBirthday
import com.github.naz013.ui.agenda.UiAgendaGoogleCalendarEvent
import com.github.naz013.ui.agenda.UiAgendaHeader
import com.github.naz013.ui.agenda.UiAgendaItem
import com.github.naz013.ui.agenda.UiAgendaItemAdapter
import com.github.naz013.ui.agenda.UiAgendaReminder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.threeten.bp.LocalDateTime
import java.util.UUID

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
internal class AgendaViewModel(
  private val dispatcherProvider: DispatcherProvider,
  private val textProvider: TextProvider,
  private val reminderV2Repository: ReminderV2Repository,
  private val groupV2Repository: GroupV2Repository,
  private val birthdayRepository: BirthdayRepository,
  private val tagRepository: TagRepository,
  private val tagAssignmentRepository: TagAssignmentRepository,
  private val uiAgendaItemAdapter: UiAgendaItemAdapter,
  private val resolveWaitingTitlesUseCase: ResolveWaitingTitlesUseCase,
  private val dateTimeManager: DateTimeManager,
  private val birthdaySmartListPredicate: BirthdaySmartListPredicate,
  private val moveReminderToArchiveUseCase: MoveReminderToArchiveUseCase,
  private val skipReminderUseCase: SkipReminderUseCase,
  private val toggleReminderStateUseCase: ToggleReminderStateUseCase,
  private val togglePinnedReminderUseCase: TogglePinnedReminderUseCase,
  private val deleteReminderUseCase: DeleteReminderUseCase,
  private val deleteBirthdayUseCase: DeleteBirthdayUseCase,
  private val reminderPreferences: ReminderPreferences,
  val pendingDeleteCoordinator: PendingDeleteCoordinator,
  private val rescheduleRemindersUseCase: RescheduleRemindersUseCase,
  private val restoreReminderStatesUseCase: RestoreReminderStatesUseCase,
  private val smartListRepository: SmartListRepository,
  private val getSmartListRemindersUseCase: GetSmartListRemindersUseCase,
  private val canCreateSmartListUseCase: CanCreateSmartListUseCase,
  private val analyticsEventSender: AnalyticsEventSender,
) : ViewModel() {

  @Volatile
  private var lastRescheduledStates: List<RestoreReminderStatesUseCase.State> = emptyList()

  private val _agendaScreenState = MutableStateFlow(AgendaScreenState(viewMode = reminderPreferences.agendaViewMode))
  private val _selectedItemId = MutableStateFlow<String?>(null)

  val undoDelete = UndoDeleteController(viewModelScope, dispatcherProvider.io())

  val agendaScreenState =
    combine(
      _agendaScreenState,
      _selectedItemId,
      undoDelete.pendingIds,
      pendingDeleteCoordinator.pendingIdsOf(PendingEntity.REMINDER, PendingEntity.BIRTHDAY),
    ) { state, selectedItemId, pendingIds, coordinatorPendingIds ->
      state.withSelectedItem(selectedItemId).withoutItems(pendingIds + coordinatorPendingIds)
    }.stateInWhileSubscribed(AgendaScreenState())
  val navigationEvent: LiveData<Event<NavigationEvent>> field = mutableLiveEventOf()

  /** Whether the initial auto-scroll-to-today has already run this ViewModel instance's
   * lifetime. Kept here (not plain Compose `remember`) because navigating away to a reminder/
   * birthday preview and back tears down and recreates the screen's composables while this
   * ViewModel instance survives - only state held here comes back with you, so returning to the
   * screen doesn't scroll it back to today a second time. */
  var hasScrolledToToday: Boolean = false
    private set

  private val searchQuery = MutableStateFlow("")
  private val selectedCategories = MutableStateFlow(AgendaCategory.entries.toSet())
  private val selectedSmartList = MutableStateFlow<SmartListFilter?>(null)
  private val selectedTagId = MutableStateFlow<String?>(null)
  private val selectedGroupId = MutableStateFlow<String?>(null)
  private val selectedCustomSmartListId = MutableStateFlow<String?>(null)

  private val dataChangedSignal: Flow<Unit> =
    merge(
      reminderV2Repository.observeByRemovedStatus(removed = false).map { Unit },
      birthdayRepository.observeAll().map { Unit },
      groupV2Repository.observeAll().map { Unit },
      tagRepository.observeAll().map { Unit },
    )

  init {
    viewModelScope.launch(dispatcherProvider.default()) {
      val filterCriteria =
        combine(
          searchQuery.debounce { if (it.isEmpty()) 0L else SEARCH_DEBOUNCE_MS },
          selectedCategories,
          selectedSmartList,
          combine(selectedTagId, selectedGroupId, selectedCustomSmartListId) { tagId, groupId, customId ->
            Triple(tagId, groupId, customId)
          },
        ) { query, categories, smartList, (tagId, groupId, customId) ->
          FilterCriteria(query, categories, smartList, tagId, groupId, customId)
        }
      combine(filterCriteria, dataChangedSignal) { criteria, _ -> criteria }
        .flatMapLatest { criteria ->
          flow {
            emit(
              loadMerged(
                query = criteria.query,
                categories = criteria.categories,
                smartList = criteria.smartList,
                tagId = criteria.tagId,
                groupId = criteria.groupId,
                customSmartListId = criteria.customSmartListId,
              ),
            )
          }
        }.collect { applyList(it) }
    }
    viewModelScope.launch(dispatcherProvider.default()) {
      dataChangedSignal.collect { refreshHasAnyItems() }
    }
    viewModelScope.launch(dispatcherProvider.default()) {
      combine(smartListRepository.observeAll(), dataChangedSignal) { lists, _ -> lists }
        .debounce(SMART_LIST_COUNTS_DEBOUNCE_MS)
        .mapLatest { lists -> buildSmartListChips(lists) }
        .collect { applyCustomSmartLists(it) }
    }
  }

  private suspend fun buildSmartListChips(lists: List<SmartList>): List<SmartListChipItem> {
    val sorted = lists.sortedWith(compareByDescending<SmartList> { it.pinned }.thenBy { it.sortOrder })
    val counts = getSmartListRemindersUseCase.counts(sorted, dateTimeManager.getCurrentDateTime())
    return sorted.map { SmartListChipItem(id = it.id, name = it.name, count = counts[it.id] ?: 0) }
  }

  private fun applyCustomSmartLists(chips: List<SmartListChipItem>) {
    if (selectedCustomSmartListId.value != null && chips.none { it.id == selectedCustomSmartListId.value }) {
      selectedCustomSmartListId.value = null
      _agendaScreenState.update { it.copy(selectedCustomSmartListId = null) }
    }
    _agendaScreenState.update { it.copy(customSmartLists = chips) }
  }

  private suspend fun refreshHasAnyItems() {
    val hasAnyItems =
      reminderV2Repository.getByRemovedStatus(removed = false).isNotEmpty() || birthdayRepository.getAll().isNotEmpty()
    _agendaScreenState.update { it.copy(hasAnyItems = hasAnyItems) }
  }

  internal suspend fun loadMerged(
    query: String,
    categories: Set<AgendaCategory>,
    smartList: SmartListFilter? = null,
    tagId: String? = null,
    groupId: String? = null,
    customSmartListId: String? = null,
  ): MergedResult {
    val reminderCategoriesSelected =
      categories.contains(AgendaCategory.REMINDERS) ||
        categories.contains(AgendaCategory.SHOPPING) ||
        categories.contains(AgendaCategory.LOCATION)
    val allReminders =
      if (reminderCategoriesSelected) reminderV2Repository.getByRemovedStatus(removed = false) else emptyList()
    val allBirthdays = if (categories.contains(AgendaCategory.BIRTHDAYS)) birthdayRepository.getAll() else emptyList()
    val groups = groupV2Repository.getAll()
    val tags = tagRepository.getAll()

    val filteredReminders =
      filterReminders(allReminders, query, categories, smartList, tagId, groupId, customSmartListId)
    val filteredBirthdays = filterBirthdays(allBirthdays, query, smartList, tagId, groupId, customSmartListId)

    val groupsById = groups.associateBy { it.uuId }
    val waitingForTitles = resolveWaitingTitlesUseCase(filteredReminders)
    val items = uiAgendaItemAdapter.convertV2(filteredReminders, groupsById, filteredBirthdays, waitingForTitles)
    return MergedResult(items, tags, groups)
  }

  private fun applyList(result: MergedResult) {
    _agendaScreenState.update {
      it.copy(
        listState = if (result.items.isEmpty()) ListState.Empty else ListState.Ready(result.items),
        availableTags = result.availableTags,
        availableGroups = result.availableGroups,
        todayScrollTargetId = uiAgendaItemAdapter.findTodayScrollTargetId(result.items),
      )
    }
  }

  private suspend fun filterReminders(
    reminders: List<ReminderV2>,
    query: String,
    categories: Set<AgendaCategory>,
    smartList: SmartListFilter?,
    tagId: String?,
    groupId: String?,
    customSmartListId: String?,
  ): List<ReminderV2> {
    val byCategory =
      reminders.filter { reminder ->
        when {
          reminder.action is ReminderAction.Shopping -> categories.contains(AgendaCategory.SHOPPING)
          reminder.location != null -> categories.contains(AgendaCategory.LOCATION)
          else -> categories.contains(AgendaCategory.REMINDERS)
        }
      }
    val byQuery = if (query.isBlank()) byCategory else byCategory.filter(ReminderV2QueryFilterInstance(query))
    val bySmartList =
      if (smartList == null) {
        byQuery
      } else {
        // reminder.schedule.eventDateTime is stored in UTC (see UiReminderListAdapter's
        // utcToLocal conversion for the same field) - comparing it against local "now" would
        // silently misclassify Today/Overdue/This week in any non-UTC timezone.
        val now = dateTimeManager.localToUtc(dateTimeManager.getCurrentDateTime())
        byQuery.filter { ReminderSmartListPredicate.matches(smartList, it, now) }
      }
    val byCustomSmartList =
      if (customSmartListId == null) {
        bySmartList
      } else {
        val matchedIds = customSmartListReminderIds(customSmartListId)
        bySmartList.filter { it.uuId in matchedIds }
      }
    val byGroup = if (groupId == null) byCustomSmartList else byCustomSmartList.filter { it.groupId == groupId }
    val byTag =
      if (tagId == null) {
        byGroup
      } else {
        val taggedIds = tagAssignmentRepository.getItemIdsForTag(tagId, TaggedItemType.REMINDER).toSet()
        byGroup.filter { it.uuId in taggedIds }
      }
    return byTag
  }

  private suspend fun customSmartListReminderIds(smartListId: String): Set<String> =
    getSmartListRemindersUseCase(smartListId, dateTimeManager.getCurrentDateTime())
      ?.reminders.orEmpty().mapTo(mutableSetOf()) { it.uuId }

  private suspend fun filterBirthdays(
    birthdays: List<Birthday>,
    query: String,
    smartList: SmartListFilter?,
    tagId: String?,
    groupId: String?,
    customSmartListId: String?,
  ): List<Birthday> {
    // Birthdays have no group concept, so an active Group filter is an explicit request to
    // narrow down to grouped items - birthdays vacuously don't match and drop out.
    if (groupId != null || customSmartListId != null) return emptyList()

    val byQuery = if (query.isBlank()) birthdays else birthdays.filter(BirthdayQueryFilter(query))
    val bySmartList =
      if (smartList == null) {
        byQuery
      } else {
        val today = dateTimeManager.getCurrentDateTime().toLocalDate()
        byQuery.filter { birthdaySmartListPredicate.matches(smartList, it, today) }
      }
    return if (tagId == null) {
      bySmartList
    } else {
      val taggedIds = tagAssignmentRepository.getItemIdsForTag(tagId, TaggedItemType.BIRTHDAY).toSet()
      bySmartList.filter { it.uuId in taggedIds }
    }
  }

  fun onSearchQueryChange(query: String) {
    _agendaScreenState.update { it.copy(searchQuery = query) }
    searchQuery.value = query
  }

  fun onCategoryToggle(category: AgendaCategory) {
    val current = selectedCategories.value
    val updated = if (current.contains(category)) current - category else current + category
    selectedCategories.value = updated
    _agendaScreenState.update { it.copy(selectedCategories = updated) }
  }

  fun onSmartListSelected(filter: SmartListFilter?) {
    val updated = if (selectedSmartList.value == filter) null else filter
    selectedSmartList.value = updated
    _agendaScreenState.update { it.copy(selectedSmartList = updated) }
    if (updated != null) clearCustomSmartList()
  }

  fun onCustomSmartListSelected(id: String?) {
    val updated = if (selectedCustomSmartListId.value == id) null else id
    selectedCustomSmartListId.value = updated
    _agendaScreenState.update { it.copy(selectedCustomSmartListId = updated) }
    if (updated != null && selectedSmartList.value != null) {
      selectedSmartList.value = null
      _agendaScreenState.update { it.copy(selectedSmartList = null) }
    }
  }

  private fun clearCustomSmartList() {
    selectedCustomSmartListId.value = null
    _agendaScreenState.update { it.copy(selectedCustomSmartListId = null) }
  }

  fun onAddSmartListClick() {
    viewModelScope.launch(dispatcherProvider.io()) {
      val canCreate = canCreateSmartListUseCase() == CanCreateSmartListUseCase.Result.Allowed
      withContext(dispatcherProvider.main()) {
        if (canCreate) {
          navigationEvent.value = Event(NavigationEvent.OpenSmartListEdit(null))
        } else {
          analyticsEventSender.send(FeatureGateTappedEvent(Feature.SMART_LIST))
          navigationEvent.value = Event(NavigationEvent.OpenProVersion)
        }
      }
    }
  }

  fun onEditSmartListClick(id: String) {
    navigationEvent.value = Event(NavigationEvent.OpenSmartListEdit(id))
  }

  fun onTagFilterSelected(tagId: String?) {
    val updated = if (selectedTagId.value == tagId) null else tagId
    selectedTagId.value = updated
    _agendaScreenState.update { it.copy(selectedTagId = updated) }
  }

  fun onGroupFilterSelected(groupId: String?) {
    val updated = if (selectedGroupId.value == groupId) null else groupId
    selectedGroupId.value = updated
    _agendaScreenState.update { it.copy(selectedGroupId = updated) }
  }

  fun onScrolledToToday() {
    hasScrolledToToday = true
  }

  fun onViewModeToggle() {
    val newMode = if (_agendaScreenState.value.viewMode == AgendaViewMode.LIST) {
      AgendaViewMode.MATRIX
    } else {
      AgendaViewMode.LIST
    }
    reminderPreferences.agendaViewMode = newMode
    _agendaScreenState.update { it.copy(viewMode = newMode) }
  }

  fun onSelectedItemIdChanged(id: String?) {
    _selectedItemId.value = id
  }

  fun onItemClick(item: UiAgendaItem) {
    if (_agendaScreenState.value.selectedCount > 0) {
      updateSelection { it.toggleItemSelection(item.id) }
      return
    }
    when (item) {
      is UiAgendaReminder -> navigationEvent.value = Event(NavigationEvent.OpenReminderPreview(item.id))
      is UiAgendaBirthday -> navigationEvent.value = Event(NavigationEvent.OpenBirthdayPreview(item.id))
      is UiAgendaHeader -> Unit
      is UiAgendaGoogleCalendarEvent -> Unit
    }
  }

  fun onItemLongClick(id: String) {
    updateSelection { it.selectItem(id) }
  }

  fun onSelectionCancel() {
    updateSelection { it.clearItemSelection() }
  }

  private fun updateSelection(transform: (List<UiAgendaItem>) -> List<UiAgendaItem>) {
    _agendaScreenState.update { state ->
      val listState = state.listState
      if (listState !is ListState.Ready) return@update state
      val items = transform(listState.items)
      state.copy(listState = ListState.Ready(items), selectedCount = items.selectedItemCount())
    }
  }

  private fun selectedReminderIds(): Set<String> =
    (_agendaScreenState.value.listState as? ListState.Ready)?.items.orEmpty()
      .filterIsInstance<UiAgendaReminder>().filter { it.isSelected }.mapTo(mutableSetOf()) { it.id }

  private fun selectedBirthdayIds(): Set<String> =
    (_agendaScreenState.value.listState as? ListState.Ready)?.items.orEmpty()
      .filterIsInstance<UiAgendaBirthday>().filter { it.isSelected }.mapTo(mutableSetOf()) { it.id }

  fun onDeleteSelectedClick() {
    val reminderIds = selectedReminderIds()
    val birthdayIds = selectedBirthdayIds()
    if (reminderIds.isEmpty() && birthdayIds.isEmpty()) return
    // Clear selection before marking pending: markPending's pendingIds update can synchronously
    // empty listState, and updateSelection is a no-op once listState is no longer Ready.
    onSelectionCancel()
    val batchKey = UUID.randomUUID().toString()
    undoDelete.markPending(
      batchKey = batchKey,
      ids = reminderIds + birthdayIds,
      message = bulkDeleteMessage(reminderIds, birthdayIds),
    ) {
      deleteReminders(reminderIds)
      birthdayIds.forEach { deleteBirthdayUseCase(it) }
    }
  }

  fun onArchiveSelectedClick() {
    val ids = selectedReminderIds()
    if (ids.isEmpty()) return
    onSelectionCancel()
    val batchKey = UUID.randomUUID().toString()
    undoDelete.markPending(
      batchKey = batchKey,
      ids = ids,
      message = textProvider.getText(R.string.reminders_archived_count, ids.size),
    ) {
      ids.forEach { moveReminderToArchiveUseCase(it) }
    }
  }

  fun onRescheduleSelectedToday() {
    rescheduleSelected(RescheduleRemindersUseCase.Target.Today)
  }

  fun onRescheduleSelectedTomorrow() {
    rescheduleSelected(RescheduleRemindersUseCase.Target.Tomorrow)
  }

  fun onRescheduleSelectedPicked(dateTime: LocalDateTime) {
    rescheduleSelected(RescheduleRemindersUseCase.Target.Picked(dateTime))
  }

  fun onRescheduleUndoClicked() {
    val states = lastRescheduledStates
    lastRescheduledStates = emptyList()
    if (states.isEmpty()) return
    viewModelScope.launch(dispatcherProvider.default()) {
      restoreReminderStatesUseCase(states)
    }
  }

  private fun rescheduleSelected(target: RescheduleRemindersUseCase.Target) {
    val ids = selectedReminderIds().toList()
    if (ids.isEmpty()) return
    onSelectionCancel()
    viewModelScope.launch(dispatcherProvider.default()) {
      val before = restoreReminderStatesUseCase.capture(ids)
      val summary = rescheduleRemindersUseCase(ids, target)
      val skippedIds = summary.skipped.map { it.id }.toSet()
      lastRescheduledStates = before.filter { it.id !in skippedIds }
      val message = rescheduleMessage(summary)
      val canUndo = lastRescheduledStates.isNotEmpty()
      withContext(dispatcherProvider.main()) {
        navigationEvent.value = Event(NavigationEvent.ShowRescheduleResult(message = message, canUndo = canUndo))
      }
    }
  }

  private fun rescheduleMessage(summary: RescheduleRemindersUseCase.Summary): String {
    if (summary.moved == 0 && summary.skipped.isEmpty()) {
      return textProvider.getString(R.string.reschedule_summary_nothing_moved)
    }
    val movedText = if (summary.moved > 0) {
      textProvider.getQuantityString(R.plurals.reschedule_summary_moved, summary.moved)
    } else {
      null
    }
    val skippedText = if (summary.skipped.isNotEmpty()) {
      val count = textProvider.getQuantityString(R.plurals.reschedule_summary_skipped, summary.skipped.size)
      summary.mostCommonSkipReason?.let {
        textProvider.getString(R.string.reschedule_summary_with_reason, count, textProvider.getString(skipReasonRes(it)))
      } ?: count
    } else {
      null
    }
    return listOfNotNull(movedText, skippedText).joinToString(SUMMARY_PART_SEPARATOR)
  }

  @StringRes
  private fun skipReasonRes(reason: RescheduleRemindersUseCase.SkipReason): Int =
    when (reason) {
      RescheduleRemindersUseCase.SkipReason.UNSUPPORTED_TYPE -> R.string.reschedule_skip_unsupported_type
      RescheduleRemindersUseCase.SkipReason.NOT_FOUND -> R.string.reschedule_skip_not_found
      RescheduleRemindersUseCase.SkipReason.NOTHING_TO_MOVE -> R.string.reschedule_skip_nothing_to_move
      RescheduleRemindersUseCase.SkipReason.STILL_OVERDUE -> R.string.reschedule_skip_still_overdue
      RescheduleRemindersUseCase.SkipReason.TARGET_IN_PAST -> R.string.reschedule_skip_target_in_past
      RescheduleRemindersUseCase.SkipReason.NOT_ACTIVATED -> R.string.reschedule_skip_not_activated
    }

  private fun bulkDeleteMessage(
    reminderIds: Set<String>,
    birthdayIds: Set<String>,
  ): String = when {
    birthdayIds.isEmpty() -> textProvider.getText(R.string.reminders_deleted_count, reminderIds.size)
    reminderIds.isEmpty() -> textProvider.getText(R.string.birthdays_deleted_count, birthdayIds.size)
    else -> textProvider.getText(R.string.agenda_items_deleted_count, reminderIds.size + birthdayIds.size)
  }

  private suspend fun deleteReminders(ids: Set<String>) {
    ids.forEach { id -> reminderV2Repository.getById(id)?.let { deleteReminderUseCase(it) } }
  }

  private fun onToggleReminder(item: UiAgendaReminder) {
    if (item.state.isGps) {
      navigationEvent.value = Event(NavigationEvent.RequestGpsPermission(item.id))
    } else {
      toggleReminder(item.id)
    }
  }

  fun toggleReminder(id: String) {
    viewModelScope.launch(dispatcherProvider.default()) {
      val item = reminderV2Repository.getById(id) ?: return@launch
      toggleReminderStateUseCase(item)
    }
  }

  fun onAgendaMenuAction(
    item: UiAgendaItem,
    action: AgendaMenuAction,
  ) {
    when (item) {
      is UiAgendaReminder -> onReminderMenuAction(item, action)
      is UiAgendaBirthday -> onBirthdayMenuAction(item, action)
      is UiAgendaHeader -> Unit
      is UiAgendaGoogleCalendarEvent -> Unit
    }
  }

  private fun onReminderMenuAction(
    item: UiAgendaReminder,
    action: AgendaMenuAction,
  ) {
    when (action) {
      AgendaMenuAction.OPEN -> navigationEvent.value = Event(NavigationEvent.OpenReminderPreview(item.id))
      AgendaMenuAction.EDIT -> navigationEvent.value = Event(NavigationEvent.OpenReminderEdit(item.id))
      AgendaMenuAction.ARCHIVE -> moveReminderToArchive(item.id)
      AgendaMenuAction.SKIP -> skipReminder(item.id)
      AgendaMenuAction.TURN_OFF -> onToggleReminder(item)
      AgendaMenuAction.PIN, AgendaMenuAction.UNPIN -> togglePinned(item.id)
      AgendaMenuAction.DELETE -> deleteReminder(item.id)
    }
  }

  private fun onBirthdayMenuAction(
    item: UiAgendaBirthday,
    action: AgendaMenuAction,
  ) {
    when (action) {
      AgendaMenuAction.OPEN -> navigationEvent.value = Event(NavigationEvent.OpenBirthdayPreview(item.id))
      AgendaMenuAction.EDIT -> navigationEvent.value = Event(NavigationEvent.OpenBirthdayEdit(item.id))
      AgendaMenuAction.DELETE -> deleteBirthday(item.id)
      AgendaMenuAction.ARCHIVE, AgendaMenuAction.SKIP, AgendaMenuAction.TURN_OFF,
      AgendaMenuAction.PIN, AgendaMenuAction.UNPIN,
      -> Unit
    }
  }

  fun togglePinned(id: String) {
    viewModelScope.launch(dispatcherProvider.default()) {
      val item = reminderV2Repository.getById(id) ?: return@launch
      togglePinnedReminderUseCase(item)
    }
  }

  fun skipReminder(id: String) {
    viewModelScope.launch(dispatcherProvider.io()) {
      val fromDb = reminderV2Repository.getById(id)
      if (fromDb != null) {
        skipReminderUseCase(fromDb)
      }
    }
  }

  private fun moveReminderToArchive(id: String) {
    undoDelete.markPending(
      batchKey = id,
      ids = setOf(id),
      message = textProvider.getText(R.string.reminder_archived),
    ) {
      moveReminderToArchiveUseCase(id)
    }
  }

  private fun deleteReminder(id: String) {
    undoDelete.markPending(
      batchKey = id,
      ids = setOf(id),
      message = textProvider.getText(R.string.reminder_deleted),
    ) {
      deleteReminders(setOf(id))
    }
  }

  private fun deleteBirthday(id: String) {
    undoDelete.markPending(
      batchKey = id,
      ids = setOf(id),
      message = textProvider.getText(R.string.birthday_deleted),
    ) {
      deleteBirthdayUseCase(id)
    }
  }

  public override fun onCleared() {
    super.onCleared()
    undoDelete.commitAllDetached(dispatcherProvider.io())
  }

  fun onAddReminderClick() {
    navigationEvent.value = Event(NavigationEvent.OpenNewReminder)
  }

  fun onAddTodoClick() {
    navigationEvent.value = Event(NavigationEvent.OpenNewTodo)
  }

  fun onAddBirthdayClick() {
    navigationEvent.value = Event(NavigationEvent.OpenNewBirthday)
  }

  fun onArchiveClick() {
    navigationEvent.value = Event(NavigationEvent.OpenArchive)
  }

  fun onGroupsClick() {
    navigationEvent.value = Event(NavigationEvent.OpenGroups)
  }

  fun onTagsClick() {
    navigationEvent.value = Event(NavigationEvent.OpenTags)
  }

  data class MergedResult(
    val items: List<UiAgendaItem>,
    val availableTags: List<Tag> = emptyList(),
    val availableGroups: List<GroupV2> = emptyList(),
  )

  private data class FilterCriteria(
    val query: String,
    val categories: Set<AgendaCategory>,
    val smartList: SmartListFilter?,
    val tagId: String?,
    val groupId: String?,
    val customSmartListId: String?,
  )

  sealed interface NavigationEvent {
    data class OpenReminderPreview(
      val id: String,
    ) : NavigationEvent

    data class OpenReminderEdit(
      val id: String,
    ) : NavigationEvent

    data object OpenNewReminder : NavigationEvent

    data object OpenNewTodo : NavigationEvent

    data class OpenBirthdayPreview(
      val id: String,
    ) : NavigationEvent

    data class OpenBirthdayEdit(
      val id: String,
    ) : NavigationEvent

    data object OpenNewBirthday : NavigationEvent

    data object OpenArchive : NavigationEvent

    data object OpenGroups : NavigationEvent

    data object OpenTags : NavigationEvent

    data class OpenSmartListEdit(
      val id: String?,
    ) : NavigationEvent

    data object OpenProVersion : NavigationEvent

    data class RequestGpsPermission(
      val id: String,
    ) : NavigationEvent

    data class ShowRescheduleResult(
      val message: String,
      val canUndo: Boolean,
    ) : NavigationEvent
  }

  companion object {
    private const val TAG = "AgendaViewModel"
    private const val SEARCH_DEBOUNCE_MS = 300L
    private const val SMART_LIST_COUNTS_DEBOUNCE_MS = 200L
    private const val SUMMARY_PART_SEPARATOR = ", "
  }
}
