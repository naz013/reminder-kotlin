package com.github.naz013.feature.agenda

import com.github.naz013.common.TextProvider
import com.github.naz013.logic.birthday.BirthdaySmartListPredicate
import com.github.naz013.logic.birthday.DeleteBirthdayUseCase
import com.github.naz013.ui.common.compose.smartlist.SmartListChipItem
import com.github.naz013.ui.common.text.UiTextElement
import com.github.naz013.ui.common.text.UiTextFormat
import com.github.naz013.testing.BaseTest
import com.github.naz013.testing.mockDispatcherProvider
import com.github.naz013.ui.reminder.UiReminderListActions
import com.github.naz013.ui.reminder.UiReminderListState
import com.github.naz013.logic.reminder.usecase.ResolveWaitingTitlesUseCase
import com.github.naz013.logic.reminder.usecase.SkipReminderUseCase
import com.github.naz013.logic.reminder.usecase.ToggleReminderStateUseCase
import com.github.naz013.logic.reminder.usecase.TogglePinnedReminderUseCase
import com.github.naz013.logic.reminder.usecase.MoveReminderToArchiveUseCase
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.datecalc.provideBirthdayDateCalculator
import com.github.naz013.domain.Birthday
import com.github.naz013.domain.Tag
import com.github.naz013.domain.TaggedItemType
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.reminder.v2.LocationSettings
import com.github.naz013.domain.reminder.v2.ReminderAction
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.logic.reminder.AgendaViewMode
import com.github.naz013.logic.reminder.ReminderPreferences
import com.github.naz013.analytics.AnalyticsEventSender
import com.github.naz013.analytics.Feature
import com.github.naz013.analytics.FeatureGateTappedEvent
import com.github.naz013.logic.reminder.smartlist.CanCreateSmartListUseCase
import com.github.naz013.logic.reminder.smartlist.SmartListFilter
import com.github.naz013.logic.reminder.usecase.DeleteReminderUseCase
import com.github.naz013.logic.reminder.smartlist.GetSmartListRemindersUseCase
import com.github.naz013.logic.reminder.smartlist.SmartListReminders
import com.github.naz013.repository.BirthdayRepository
import com.github.naz013.repository.GroupV2Repository
import com.github.naz013.repository.ReminderV2Repository
import com.github.naz013.repository.SmartListRepository
import com.github.naz013.repository.TagAssignmentRepository
import com.github.naz013.repository.TagRepository
import com.github.naz013.ui.agenda.AgendaCategory
import com.github.naz013.ui.agenda.AgendaMenuAction
import com.github.naz013.ui.agenda.UiAgendaBirthday
import com.github.naz013.ui.agenda.UiAgendaItem
import com.github.naz013.ui.agenda.UiAgendaItemAdapter
import com.github.naz013.ui.agenda.UiAgendaReminder
import com.github.naz013.ui.common.R
import com.github.naz013.logic.reminder.usecase.RescheduleRemindersUseCase
import com.github.naz013.logic.reminder.usecase.RestoreReminderStatesUseCase
import io.mockk.Runs
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import com.github.naz013.feature.common.viewmodel.PendingDeleteCoordinator
import com.github.naz013.feature.common.viewmodel.PendingEntity
import com.github.naz013.feature.common.viewmodel.UndoEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDateTime

/**
 * Unit tests for [AgendaViewModel]'s merge/sort/filter pipeline ([AgendaViewModel.loadMerged]).
 * [UiAgendaItemAdapter] is mocked so these tests can focus purely on which reminders/birthdays make
 * it through category and search-query filtering, rather than on presentation formatting (covered
 * separately by ui-agenda's own UiAgendaItemAdapterTest).
 */
class AgendaViewModelTest : BaseTest() {
  private val reminderV2Repository = mockk<ReminderV2Repository>()
  private val groupV2Repository = mockk<GroupV2Repository>()
  private val birthdayRepository = mockk<BirthdayRepository>()
  private val tagRepository = mockk<TagRepository>()
  private val tagAssignmentRepository = mockk<TagAssignmentRepository>()
  private val uiAgendaItemAdapter = mockk<UiAgendaItemAdapter>()
  private val resolveWaitingTitlesUseCase = mockk<ResolveWaitingTitlesUseCase>()
  private val dateTimeManager = mockk<DateTimeManager>(relaxed = true)
  private val moveReminderToArchiveUseCase = mockk<MoveReminderToArchiveUseCase>()
  private val skipReminderUseCase = mockk<SkipReminderUseCase>()
  private val toggleReminderStateUseCase = mockk<ToggleReminderStateUseCase>()
  private val togglePinnedReminderUseCase = mockk<TogglePinnedReminderUseCase>(relaxed = true)
  private val deleteReminderUseCase = mockk<DeleteReminderUseCase>()
  private val deleteBirthdayUseCase = mockk<DeleteBirthdayUseCase>()
  private val birthdaySmartListPredicate = BirthdaySmartListPredicate(provideBirthdayDateCalculator())
  private val textProvider = mockk<TextProvider>(relaxed = true)
  private val reminderPreferences = mockk<ReminderPreferences>(relaxed = true)
  private val coordinatorReminderPendingIds = MutableStateFlow<Set<String>>(emptySet())
  private val coordinatorBirthdayPendingIds = MutableStateFlow<Set<String>>(emptySet())
  private val pendingDeleteCoordinator = mockk<PendingDeleteCoordinator>(relaxed = true)
  private val rescheduleRemindersUseCase = mockk<RescheduleRemindersUseCase>()
  private val restoreReminderStatesUseCase = mockk<RestoreReminderStatesUseCase>()
  private val smartListRepository = mockk<SmartListRepository>()
  private val getSmartListRemindersUseCase = mockk<GetSmartListRemindersUseCase>()
  private val canCreateSmartListUseCase = mockk<CanCreateSmartListUseCase>()
  private val analyticsEventSender = mockk<AnalyticsEventSender>(relaxed = true)

  private lateinit var viewModel: AgendaViewModel

  @Before
  override fun setUp() {
    super.setUp()
    every { pendingDeleteCoordinator.pendingIds(PendingEntity.REMINDER) } returns coordinatorReminderPendingIds
    every { pendingDeleteCoordinator.pendingIds(PendingEntity.BIRTHDAY) } returns coordinatorBirthdayPendingIds
    every { reminderPreferences.agendaViewMode } returns AgendaViewMode.LIST
    coEvery { groupV2Repository.getAll() } returns emptyList()
    // AgendaViewModel's init{} eagerly runs the load pipeline once on construction, and
    // mockDispatcherProvider() uses Dispatchers.Unconfined, so that eager call executes
    // synchronously here in setUp() before any test body runs. Stub safe defaults so it
    // doesn't crash on unmocked calls; individual tests override these as needed.
    coEvery { reminderV2Repository.getByRemovedStatus(any()) } returns emptyList()
    coEvery { birthdayRepository.getAll() } returns emptyList()
    coEvery { tagRepository.getAll() } returns emptyList()
    coEvery { tagAssignmentRepository.getItemIdsForTag(any(), any()) } returns emptyList()
    // AgendaViewModel now also observes these reactively (dataChangedSignal) purely to know when
    // to re-run loadMerged() - it never reads their emitted values - so a single-emission stub is
    // enough for construction to succeed; tests still drive behavior through loadMerged() directly.
    every { reminderV2Repository.observeByRemovedStatus(any()) } returns flowOf(emptyList())
    every { birthdayRepository.observeAll() } returns flowOf(emptyList())
    every { groupV2Repository.observeAll() } returns flowOf(emptyList())
    every { tagRepository.observeAll() } returns flowOf(emptyList())
    every { smartListRepository.observeAll() } returns flowOf(emptyList())
    coEvery { getSmartListRemindersUseCase.counts(any(), any()) } returns emptyMap()
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.Allowed
    // Echoes the filtered reminders/birthdays back as bare UiAgendaItems keyed by id, so tests can
    // assert on which domain objects survived filtering without depending on real UI formatting.
    every { uiAgendaItemAdapter.convertV2(any(), any(), any(), any()) } answers {
      val reminders = firstArg<List<ReminderV2>>()
      val birthdays = thirdArg<List<Birthday>>()
      reminders.map { fakeReminderItem(it.uuId) } + birthdays.map { fakeBirthdayItem(it.uuId) }
    }
    coEvery { resolveWaitingTitlesUseCase(any()) } returns emptyMap()
    every { uiAgendaItemAdapter.findTodayScrollTargetId(any()) } returns null

    viewModel =
      AgendaViewModel(
        dispatcherProvider = mockDispatcherProvider(),
        textProvider = textProvider,
        reminderV2Repository = reminderV2Repository,
        groupV2Repository = groupV2Repository,
        birthdayRepository = birthdayRepository,
        tagRepository = tagRepository,
        tagAssignmentRepository = tagAssignmentRepository,
        uiAgendaItemAdapter = uiAgendaItemAdapter,
        resolveWaitingTitlesUseCase = resolveWaitingTitlesUseCase,
        dateTimeManager = dateTimeManager,
        birthdaySmartListPredicate = birthdaySmartListPredicate,
        moveReminderToArchiveUseCase = moveReminderToArchiveUseCase,
        skipReminderUseCase = skipReminderUseCase,
        toggleReminderStateUseCase = toggleReminderStateUseCase,
        togglePinnedReminderUseCase = togglePinnedReminderUseCase,
        deleteReminderUseCase = deleteReminderUseCase,
        deleteBirthdayUseCase = deleteBirthdayUseCase,
        reminderPreferences = reminderPreferences,
      pendingDeleteCoordinator = pendingDeleteCoordinator,
      rescheduleRemindersUseCase = rescheduleRemindersUseCase,
      restoreReminderStatesUseCase = restoreReminderStatesUseCase,
      smartListRepository = smartListRepository,
      getSmartListRemindersUseCase = getSmartListRemindersUseCase,
      canCreateSmartListUseCase = canCreateSmartListUseCase,
      analyticsEventSender = analyticsEventSender,
      )

    // Construction above already triggered one eager load via init{}. Clear recorded
    // invocations (keeping the stubbed answers) so each test's coVerify(exactly = ...)
    // reflects only the calls it makes explicitly through loadMerged().
    clearMocks(reminderV2Repository, birthdayRepository, answers = false, recordedCalls = true)
  }

  @Test
  fun `loads only birthdays and skips reminder repository when only Birthdays category selected`() =
    runTest {
      coEvery { birthdayRepository.getAll() } returns listOf(reminderBirthday("b1"))

      val result = viewModel.loadMerged("", setOf(AgendaCategory.BIRTHDAYS))

      coVerify(exactly = 0) { reminderV2Repository.getByRemovedStatus(any()) }
      assertEquals(listOf("b1"), result.items.map { it.id })
    }

  @Test
  fun `loads only reminders and skips birthday repository when only Reminders category selected`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(reminderV2(id = "r1"))

      val result = viewModel.loadMerged("", setOf(AgendaCategory.REMINDERS))

      coVerify(exactly = 0) { birthdayRepository.getAll() }
      assertEquals(listOf("r1"), result.items.map { it.id })
    }

  @Test
  fun `filters out shopping-type reminders when only Reminders category is selected`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(
          reminderV2(id = "normal"),
          reminderV2(id = "shopping", isShopping = true),
        )

      val result = viewModel.loadMerged("", setOf(AgendaCategory.REMINDERS))

      assertEquals(listOf("normal"), result.items.map { it.id })
    }

  @Test
  fun `filters out normal reminders when only Shopping category is selected`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(
          reminderV2(id = "normal"),
          reminderV2(id = "shopping", isShopping = true),
        )

      val result = viewModel.loadMerged("", setOf(AgendaCategory.SHOPPING))

      assertEquals(listOf("shopping"), result.items.map { it.id })
    }

  @Test
  fun `filters out location-type reminders when only Reminders category is selected`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(
          reminderV2(id = "normal"),
          reminderV2(id = "location", isLocation = true),
        )

      val result = viewModel.loadMerged("", setOf(AgendaCategory.REMINDERS))

      assertEquals(listOf("normal"), result.items.map { it.id })
    }

  @Test
  fun `filters out normal reminders when only Location category is selected`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(
          reminderV2(id = "normal"),
          reminderV2(id = "location", isLocation = true),
        )

      val result = viewModel.loadMerged("", setOf(AgendaCategory.LOCATION))

      assertEquals(listOf("location"), result.items.map { it.id })
    }

  @Test
  fun `loads reminders when only Location category is selected`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(reminderV2(id = "location", isLocation = true))

      val result = viewModel.loadMerged("", setOf(AgendaCategory.LOCATION))

      coVerify(exactly = 0) { birthdayRepository.getAll() }
      assertEquals(listOf("location"), result.items.map { it.id })
    }

  @Test
  fun `search query filters reminders by summary and birthdays by name independently`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(
          reminderV2(id = "match", summary = "Buy milk"),
          reminderV2(id = "no-match", summary = "Call mom"),
        )
      coEvery { birthdayRepository.getAll() } returns
        listOf(
          reminderBirthday(id = "match-bday", name = "Milkman"),
          reminderBirthday(id = "no-match-bday", name = "John"),
        )

      val result = viewModel.loadMerged("milk", AgendaCategory.entries.toSet())

      assertEquals(setOf("match", "match-bday"), result.items.map { it.id }.toSet())
    }

  @Test
  fun `returns empty items when all categories are deselected`() =
    runTest {
      val result = viewModel.loadMerged("", emptySet())

      coVerify(exactly = 0) { reminderV2Repository.getByRemovedStatus(any()) }
      coVerify(exactly = 0) { birthdayRepository.getAll() }
      assertEquals(emptyList<UiAgendaItem>(), result.items)
    }

  @Test
  fun `returns empty items when no reminders or birthdays match the search query`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(reminderV2(id = "r1", summary = "Call mom"))
      coEvery { birthdayRepository.getAll() } returns listOf(reminderBirthday("b1", name = "John"))

      val result = viewModel.loadMerged("nonexistent-query", AgendaCategory.entries.toSet())

      assertEquals(emptyList<UiAgendaItem>(), result.items)
    }

  @Test
  fun `no group smart list keeps only reminders without a group`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(
          reminderV2(id = "grouped", groupId = "group-1"),
          reminderV2(id = "ungrouped", groupId = null),
        )

      val result = viewModel.loadMerged("", setOf(AgendaCategory.REMINDERS), SmartListFilter.NO_GROUP)

      assertEquals(listOf("ungrouped"), result.items.map { it.id })
    }

  @Test
  fun `group filter keeps only reminders in that group and drops birthdays`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(
          reminderV2(id = "in-group", groupId = "group-1"),
          reminderV2(id = "other-group", groupId = "group-2"),
        )
      coEvery { birthdayRepository.getAll() } returns listOf(reminderBirthday("b1"))

      val result =
        viewModel.loadMerged("", AgendaCategory.entries.toSet(), smartList = null, tagId = null, groupId = "group-1")

      assertEquals(listOf("in-group"), result.items.map { it.id })
    }

  @Test
  fun `tag filter keeps only reminders returned by getItemIdsForTag and drops untagged birthdays`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(
          reminderV2(id = "tagged"),
          reminderV2(id = "not-tagged"),
        )
      coEvery { birthdayRepository.getAll() } returns listOf(reminderBirthday("b1"))
      coEvery { tagAssignmentRepository.getItemIdsForTag("tag-1", TaggedItemType.REMINDER) } returns
        listOf("tagged")
      coEvery { tagAssignmentRepository.getItemIdsForTag("tag-1", TaggedItemType.BIRTHDAY) } returns
        emptyList()

      val result =
        viewModel.loadMerged("", AgendaCategory.entries.toSet(), smartList = null, tagId = "tag-1", groupId = null)

      assertEquals(listOf("tagged"), result.items.map { it.id })
    }

  @Test
  fun `tag filter also keeps birthdays returned by getItemIdsForTag for the BIRTHDAY item type`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(reminderV2(id = "untagged-reminder"))
      coEvery { birthdayRepository.getAll() } returns
        listOf(
          reminderBirthday(id = "tagged-birthday"),
          reminderBirthday(id = "untagged-birthday"),
        )
      coEvery { tagAssignmentRepository.getItemIdsForTag("tag-1", TaggedItemType.REMINDER) } returns
        emptyList()
      coEvery { tagAssignmentRepository.getItemIdsForTag("tag-1", TaggedItemType.BIRTHDAY) } returns
        listOf("tagged-birthday")

      val result =
        viewModel.loadMerged("", AgendaCategory.entries.toSet(), smartList = null, tagId = "tag-1", groupId = null)

      assertEquals(listOf("tagged-birthday"), result.items.map { it.id })
    }

  @Test
  fun `loadMerged returns available tags and groups for the filter sheet`() =
    runTest {
      val tag = Tag(id = "tag-1", name = "Work", color = 0)
      coEvery { tagRepository.getAll() } returns listOf(tag)
      coEvery { groupV2Repository.getAll() } returns emptyList()

      val result = viewModel.loadMerged("", AgendaCategory.entries.toSet())

      assertEquals(listOf(tag), result.availableTags)
    }

  @Test
  fun `today smart list keeps only reminders due today`() =
    runTest {
      val now = LocalDateTime.of(2026, 8, 2, 12, 0)
      every { dateTimeManager.getCurrentDateTime() } returns now
      // Reminders' eventDateTime is stored in UTC, so filterReminders() converts "now" to UTC
      // before comparing - an identity conversion here keeps this test focused on the smart-list
      // predicate rather than the timezone math (covered separately).
      every { dateTimeManager.localToUtc(any()) } answers { firstArg() }
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(
          reminderV2(id = "today", eventDateTime = now.plusHours(1)),
          reminderV2(id = "tomorrow", eventDateTime = now.plusDays(1)),
        )

      val result = viewModel.loadMerged("", setOf(AgendaCategory.REMINDERS), SmartListFilter.TODAY)

      assertEquals(listOf("today"), result.items.map { it.id })
    }

  @Test
  fun `overdue smart list accounts for the local-to-UTC offset instead of comparing local time directly`() =
    runTest {
      // Regression test for a bug where filterReminders() compared eventDateTime (always stored
      // in UTC - see UiReminderListAdapter's utcToLocal conversion for the same field) directly
      // against local "now", silently misclassifying reminders in any non-UTC timezone. Here the
      // device is 2 hours ahead of UTC (e.g. Europe/Warsaw in summer): a reminder due in 1 local
      // hour is genuinely in the future and must not show up as overdue.
      val localNow = LocalDateTime.of(2026, 8, 2, 22, 0)
      val utcNow = localNow.minusHours(2)
      every { dateTimeManager.getCurrentDateTime() } returns localNow
      every { dateTimeManager.localToUtc(localNow) } returns utcNow
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(
          reminderV2(id = "due-in-one-local-hour", eventDateTime = utcNow.plusHours(1)),
          reminderV2(id = "genuinely-overdue", eventDateTime = utcNow.minusMinutes(1)),
        )

      val result = viewModel.loadMerged("", setOf(AgendaCategory.REMINDERS), SmartListFilter.OVERDUE)

      assertEquals(listOf("genuinely-overdue"), result.items.map { it.id })
    }

  @Test
  fun `today smart list keeps only birthdays occurring today`() =
    runTest {
      val now = LocalDateTime.of(2026, 8, 2, 12, 0)
      every { dateTimeManager.getCurrentDateTime() } returns now
      coEvery { birthdayRepository.getAll() } returns
        listOf(
          reminderBirthday(id = "today", day = 2, month = 8),
          reminderBirthday(id = "later-this-month", day = 10, month = 8),
        )

      val result = viewModel.loadMerged("", setOf(AgendaCategory.BIRTHDAYS), SmartListFilter.TODAY)

      assertEquals(listOf("today"), result.items.map { it.id })
    }

  @Test
  fun `this week smart list keeps only birthdays occurring in the next seven days`() =
    runTest {
      val now = LocalDateTime.of(2026, 8, 2, 12, 0)
      every { dateTimeManager.getCurrentDateTime() } returns now
      coEvery { birthdayRepository.getAll() } returns
        listOf(
          reminderBirthday(id = "this-week", day = 6, month = 8),
          reminderBirthday(id = "next-month", day = 2, month = 9),
        )

      val result = viewModel.loadMerged("", setOf(AgendaCategory.BIRTHDAYS), SmartListFilter.THIS_WEEK)

      assertEquals(listOf("this-week"), result.items.map { it.id })
    }

  @Test
  fun `overdue smart list excludes all birthdays since they always recur into the future`() =
    runTest {
      val now = LocalDateTime.of(2026, 8, 2, 12, 0)
      every { dateTimeManager.getCurrentDateTime() } returns now
      coEvery { birthdayRepository.getAll() } returns listOf(reminderBirthday(id = "b1", day = 1, month = 1))

      val result = viewModel.loadMerged("", setOf(AgendaCategory.BIRTHDAYS), SmartListFilter.OVERDUE)

      assertEquals(emptyList<String>(), result.items.map { it.id })
    }

  @Test
  fun `togglePinned toggles the pinned state of the fetched reminder and refreshes`() =
    runTest {
      val reminder = reminderV2(id = "r1")
      coEvery { reminderV2Repository.getById("r1") } returns reminder

      viewModel.togglePinned("r1")

      coVerify(exactly = 1) { togglePinnedReminderUseCase(reminder) }
    }

  @Test
  fun `togglePinned does nothing when the reminder no longer exists`() =
    runTest {
      coEvery { reminderV2Repository.getById("missing") } returns null

      viewModel.togglePinned("missing")

      coVerify(exactly = 0) { togglePinnedReminderUseCase(any()) }
    }

  @Test
  fun `hasScrolledToToday starts false and flips to true after onScrolledToToday`() {
    assertEquals(false, viewModel.hasScrolledToToday)

    viewModel.onScrolledToToday()

    assertEquals(true, viewModel.hasScrolledToToday)
  }

  private fun readyViewModelWithReminderAndBirthday(): AgendaViewModel {
    coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns listOf(reminderV2(id = "r1"))
    coEvery { birthdayRepository.getAll() } returns listOf(reminderBirthday(id = "b1"))
    return AgendaViewModel(
      dispatcherProvider = mockDispatcherProvider(),
      textProvider = textProvider,
      reminderV2Repository = reminderV2Repository,
      groupV2Repository = groupV2Repository,
      birthdayRepository = birthdayRepository,
      tagRepository = tagRepository,
      tagAssignmentRepository = tagAssignmentRepository,
      uiAgendaItemAdapter = uiAgendaItemAdapter,
      resolveWaitingTitlesUseCase = resolveWaitingTitlesUseCase,
      dateTimeManager = dateTimeManager,
      birthdaySmartListPredicate = birthdaySmartListPredicate,
      moveReminderToArchiveUseCase = moveReminderToArchiveUseCase,
      skipReminderUseCase = skipReminderUseCase,
      toggleReminderStateUseCase = toggleReminderStateUseCase,
      togglePinnedReminderUseCase = togglePinnedReminderUseCase,
      deleteReminderUseCase = deleteReminderUseCase,
      deleteBirthdayUseCase = deleteBirthdayUseCase,
      reminderPreferences = reminderPreferences,
      pendingDeleteCoordinator = pendingDeleteCoordinator,
      rescheduleRemindersUseCase = rescheduleRemindersUseCase,
      restoreReminderStatesUseCase = restoreReminderStatesUseCase,
      smartListRepository = smartListRepository,
      getSmartListRemindersUseCase = getSmartListRemindersUseCase,
      canCreateSmartListUseCase = canCreateSmartListUseCase,
      analyticsEventSender = analyticsEventSender,
    )
  }

  @Test
  fun `onItemLongClick selects the item and enters selection mode`() =
    runTest {
      val vm = readyViewModelWithReminderAndBirthday()

      vm.onItemLongClick("r1")

      val state = vm.agendaScreenState.first()
      assertEquals(1, state.selectedCount)
    }

  @Test
  fun `onItemClick toggles selection while in selection mode instead of opening a preview`() =
    runTest {
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onItemLongClick("r1")
      val ready = vm.agendaScreenState.first().listState as ListState.Ready
      val birthdayItem = ready.items.first { it.id == "b1" } as UiAgendaBirthday

      vm.onItemClick(birthdayItem)

      assertEquals(2, vm.agendaScreenState.first().selectedCount)
      assertEquals(null, vm.navigationEvent.value)
    }

  @Test
  fun `onItemClick exits selection mode automatically after the last item is deselected`() =
    runTest {
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onItemLongClick("r1")
      val reminderItem = (vm.agendaScreenState.first().listState as ListState.Ready)
        .items.first { it.id == "r1" } as UiAgendaReminder

      vm.onItemClick(reminderItem)

      assertEquals(0, vm.agendaScreenState.first().selectedCount)
    }

  @Test
  fun `onSelectionCancel clears the selection`() =
    runTest {
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onItemLongClick("r1")

      vm.onSelectionCancel()

      assertEquals(0, vm.agendaScreenState.first().selectedCount)
    }

  @Test
  fun `onDeleteSelectedClick does nothing when nothing is selected`() =
    runTest {
      val vm = readyViewModelWithReminderAndBirthday()

      vm.onDeleteSelectedClick()

      assertEquals(null, vm.navigationEvent.value)
    }

  @Test
  fun `hides a birthday pending delete in the coordinator`() =
    runTest {
      val vm = readyViewModelWithReminderAndBirthday()
      coordinatorBirthdayPendingIds.value = setOf("b1")

      val state = vm.agendaScreenState.first { (it.listState as? ListState.Ready)?.items?.map { item -> item.id } == listOf("r1") }

      assertEquals(listOf("r1"), (state.listState as ListState.Ready).items.map { it.id })
    }

  @Test
  fun `onDeleteSelectedClick hides selected items and clears selection without deleting yet`() =
    runTest {
      every { textProvider.getText(R.string.agenda_items_deleted_count, 2) } returns "2 items deleted"
      val vm = readyViewModelWithReminderAndBirthday()
      selectReminderAndBirthday(vm)

      vm.onDeleteSelectedClick()

      val state = vm.agendaScreenState.first()
      assertEquals(ListState.Empty, state.listState)
      assertEquals(0, state.selectedCount)
      val event = vm.undoDelete.undoEvents.first()
      assertEquals("2 items deleted", event.message)
      coVerify(exactly = 0) { deleteReminderUseCase(any()) }
      coVerify(exactly = 0) { deleteBirthdayUseCase(any()) }
    }

  @Test
  fun `undoDelete undo after bulk delete restores the items and never runs the use cases`() =
    runTest {
      val vm = readyViewModelWithReminderAndBirthday()
      selectReminderAndBirthday(vm)
      vm.onDeleteSelectedClick()

      vm.undoDelete.undo(lastBatchKey(vm))

      val items = (vm.agendaScreenState.first().listState as ListState.Ready).items
      assertEquals(setOf("r1", "b1"), items.map { it.id }.toSet())
      coVerify(exactly = 0) { deleteReminderUseCase(any()) }
      coVerify(exactly = 0) { deleteBirthdayUseCase(any()) }
    }

  @Test
  fun `undoDelete commit after bulk delete deletes reminders and birthdays once`() =
    runTest {
      val reminder = reminderV2(id = "r1")
      coEvery { reminderV2Repository.getById("r1") } returns reminder
      coEvery { deleteReminderUseCase(reminder) } just Runs
      coEvery { deleteBirthdayUseCase("b1") } just Runs
      val vm = readyViewModelWithReminderAndBirthday()
      selectReminderAndBirthday(vm)
      vm.onDeleteSelectedClick()
      val batchKey = lastBatchKey(vm)

      vm.undoDelete.commit(batchKey)
      vm.undoDelete.commit(batchKey)

      coVerify(exactly = 1) { deleteReminderUseCase(reminder) }
      coVerify(exactly = 1) { deleteBirthdayUseCase("b1") }
    }

  @Test
  fun `onArchiveSelectedClick does nothing when only birthdays are selected`() =
    runTest {
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onItemLongClick("b1")

      vm.onArchiveSelectedClick()

      assertEquals(null, vm.navigationEvent.value)
    }

  @Test
  fun `onArchiveSelectedClick hides selected reminders and clears selection without archiving yet`() =
    runTest {
      every { textProvider.getText(R.string.reminders_archived_count, 1) } returns "1 reminders archived"
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onItemLongClick("r1")

      vm.onArchiveSelectedClick()

      val state = vm.agendaScreenState.first()
      assertEquals(listOf("b1"), (state.listState as ListState.Ready).items.map { it.id })
      assertEquals(0, state.selectedCount)
      val event = vm.undoDelete.undoEvents.first()
      assertEquals("1 reminders archived", event.message)
      coVerify(exactly = 0) { moveReminderToArchiveUseCase(any()) }
    }

  @Test
  fun `undoDelete commit after bulk archive archives each reminder once`() =
    runTest {
      coEvery { moveReminderToArchiveUseCase("r1") } just Runs
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onItemLongClick("r1")
      vm.onArchiveSelectedClick()
      val batchKey = lastBatchKey(vm)

      vm.undoDelete.commit(batchKey)
      vm.undoDelete.commit(batchKey)

      coVerify(exactly = 1) { moveReminderToArchiveUseCase("r1") }
    }

  @Test
  fun `delete menu action on a reminder hides it immediately and posts undo without deleting yet`() =
    runTest {
      every { textProvider.getText(R.string.reminder_deleted) } returns "Reminder deleted"
      val vm = readyViewModelWithReminderAndBirthday()

      vm.onAgendaMenuAction(fakeReminderItem("r1"), AgendaMenuAction.DELETE)

      val items = (vm.agendaScreenState.first().listState as ListState.Ready).items
      assertEquals(listOf("b1"), items.map { it.id })
      assertEquals(UndoEvent(batchKey = "r1", message = "Reminder deleted", token = 1L), vm.undoDelete.undoEvents.first())
      coVerify(exactly = 0) { deleteReminderUseCase(any()) }
    }

  @Test
  fun `undoDelete undo after reminder delete restores it and double undo is a no-op`() =
    runTest {
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onAgendaMenuAction(fakeReminderItem("r1"), AgendaMenuAction.DELETE)

      vm.undoDelete.undo("r1")
      vm.undoDelete.undo("r1")

      val items = (vm.agendaScreenState.first().listState as ListState.Ready).items
      assertEquals(setOf("r1", "b1"), items.map { it.id }.toSet())
      coVerify(exactly = 0) { deleteReminderUseCase(any()) }
    }

  @Test
  fun `undoDelete commit after reminder delete runs the use case once and ignores undo afterwards`() =
    runTest {
      val reminder = reminderV2(id = "r1")
      coEvery { reminderV2Repository.getById("r1") } returns reminder
      coEvery { deleteReminderUseCase(reminder) } just Runs
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onAgendaMenuAction(fakeReminderItem("r1"), AgendaMenuAction.DELETE)

      vm.undoDelete.commit("r1")
      vm.undoDelete.commit("r1")
      vm.undoDelete.undo("r1")

      coVerify(exactly = 1) { deleteReminderUseCase(reminder) }
    }

  @Test
  fun `archive menu action on a reminder hides it and archives only after commit`() =
    runTest {
      every { textProvider.getText(R.string.reminder_archived) } returns "Reminder archived"
      coEvery { moveReminderToArchiveUseCase("r1") } just Runs
      val vm = readyViewModelWithReminderAndBirthday()

      vm.onAgendaMenuAction(fakeReminderItem("r1"), AgendaMenuAction.ARCHIVE)

      assertEquals(listOf("b1"), (vm.agendaScreenState.first().listState as ListState.Ready).items.map { it.id })
      assertEquals(UndoEvent(batchKey = "r1", message = "Reminder archived", token = 1L), vm.undoDelete.undoEvents.first())
      coVerify(exactly = 0) { moveReminderToArchiveUseCase(any()) }

      vm.undoDelete.commit("r1")

      coVerify(exactly = 1) { moveReminderToArchiveUseCase("r1") }
    }

  @Test
  fun `delete menu action on a birthday defers the use case and undo skips it`() =
    runTest {
      every { textProvider.getText(R.string.birthday_deleted) } returns "Birthday deleted"
      coEvery { deleteBirthdayUseCase("b1") } just Runs
      val vm = readyViewModelWithReminderAndBirthday()

      vm.onAgendaMenuAction(fakeBirthdayItem("b1"), AgendaMenuAction.DELETE)

      assertEquals(listOf("r1"), (vm.agendaScreenState.first().listState as ListState.Ready).items.map { it.id })
      coVerify(exactly = 0) { deleteBirthdayUseCase(any()) }

      vm.undoDelete.undo("b1")
      vm.undoDelete.commit("b1")

      assertEquals(
        setOf("r1", "b1"),
        (vm.agendaScreenState.first().listState as ListState.Ready).items.map { it.id }.toSet(),
      )
      coVerify(exactly = 0) { deleteBirthdayUseCase(any()) }
    }

  @Test
  fun `undoDelete commit after birthday delete runs the use case once`() =
    runTest {
      coEvery { deleteBirthdayUseCase("b1") } just Runs
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onAgendaMenuAction(fakeBirthdayItem("b1"), AgendaMenuAction.DELETE)

      vm.undoDelete.commit("b1")
      vm.undoDelete.commit("b1")

      coVerify(exactly = 1) { deleteBirthdayUseCase("b1") }
    }

  @Test
  fun `bulk delete of reminders only uses the reminders deleted message`() =
    runTest {
      every { textProvider.getText(R.string.reminders_deleted_count, 1) } returns "1 reminders deleted"
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onItemLongClick("r1")

      vm.onDeleteSelectedClick()

      val event = vm.undoDelete.undoEvents.first()
      assertEquals("1 reminders deleted", event.message)
    }

  @Test
  fun `bulk delete of birthdays only uses the birthdays deleted message`() =
    runTest {
      every { textProvider.getText(R.string.birthdays_deleted_count, 1) } returns "1 birthdays deleted"
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onItemLongClick("b1")

      vm.onDeleteSelectedClick()

      val event = vm.undoDelete.undoEvents.first()
      assertEquals("1 birthdays deleted", event.message)
    }

  @Test
  fun `undoDelete undo after bulk archive restores the reminder and never archives it`() =
    runTest {
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onItemLongClick("r1")
      vm.onArchiveSelectedClick()

      vm.undoDelete.undo(lastBatchKey(vm))

      val items = (vm.agendaScreenState.first().listState as ListState.Ready).items
      assertEquals(setOf("r1", "b1"), items.map { it.id }.toSet())
      coVerify(exactly = 0) { moveReminderToArchiveUseCase(any()) }
    }

  @Test
  fun `undoDelete undo after reminder archive restores it and never archives it`() =
    runTest {
      every { textProvider.getText(R.string.reminder_archived) } returns "Reminder archived"
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onAgendaMenuAction(fakeReminderItem("r1"), AgendaMenuAction.ARCHIVE)

      vm.undoDelete.undo("r1")
      vm.undoDelete.commit("r1")

      val items = (vm.agendaScreenState.first().listState as ListState.Ready).items
      assertEquals(setOf("r1", "b1"), items.map { it.id }.toSet())
      coVerify(exactly = 0) { moveReminderToArchiveUseCase(any()) }
    }

  @Test
  fun `onCleared commits pending deletes once so leaving the screen does not lose them`() =
    runTest {
      val reminder = reminderV2(id = "r1")
      coEvery { reminderV2Repository.getById("r1") } returns reminder
      coEvery { deleteReminderUseCase(reminder) } just Runs
      coEvery { deleteBirthdayUseCase("b1") } just Runs
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onAgendaMenuAction(fakeReminderItem("r1"), AgendaMenuAction.DELETE)
      vm.onAgendaMenuAction(fakeBirthdayItem("b1"), AgendaMenuAction.DELETE)

      vm.onCleared()
      vm.undoDelete.commit("r1")
      vm.onCleared()

      coVerify(exactly = 1) { deleteReminderUseCase(reminder) }
      coVerify(exactly = 1) { deleteBirthdayUseCase("b1") }
    }

  @Test
  fun `onCleared does not run pending deletes that were undone`() =
    runTest {
      val vm = readyViewModelWithReminderAndBirthday()
      vm.onAgendaMenuAction(fakeReminderItem("r1"), AgendaMenuAction.DELETE)
      vm.undoDelete.undo("r1")

      vm.onCleared()

      coVerify(exactly = 0) { deleteReminderUseCase(any()) }
    }

  private suspend fun selectReminderAndBirthday(vm: AgendaViewModel) {
    vm.onItemLongClick("r1")
    val birthdayItem = (vm.agendaScreenState.first().listState as ListState.Ready)
      .items.first { it.id == "b1" } as UiAgendaBirthday
    vm.onItemClick(birthdayItem)
  }

  private suspend fun lastBatchKey(vm: AgendaViewModel): String =
    vm.undoDelete.undoEvents.first().batchKey

  private fun reminderV2(
    id: String,
    summary: String = "",
    isShopping: Boolean = false,
    isLocation: Boolean = false,
    groupId: String? = null,
    eventDateTime: LocalDateTime? = null,
  ) = ReminderV2(
    uuId = id,
    summary = summary,
    groupId = groupId,
    schedule = ReminderSchedule(startDateTime = LocalDateTime.now(), eventDateTime = eventDateTime),
    action = if (isShopping) ReminderAction.Shopping else ReminderAction.None,
    location = if (isLocation) LocationSettings() else null,
  )

  // Birthday.month is stored 0-based (Calendar.MONTH style, e.g. August == 7) everywhere it's
  // written - see EditBirthdayViewModel/CheckBirthdaysTask - so this 1-based param is converted.
  private fun reminderBirthday(
    id: String,
    name: String = "",
    day: Int = 1,
    month: Int = 1,
  ) = Birthday(uuId = id, name = name, day = day, month = month - 1, syncState = SyncState.Synced)

  private fun fakeReminderItem(id: String): UiAgendaReminder =
    UiAgendaReminder(
      id = id,
      dateTime = LocalDateTime.now(),
      category = AgendaCategory.REMINDERS,
      mainText = UiTextElement(id, UiTextFormat(fontSize = 14f)),
      secondaryText = null,
      tertiaryText = null,
      tags = emptyList(),
      actions = UiReminderListActions(),
      state = UiReminderListState(),
    )

  private fun fakeBirthdayItem(id: String): UiAgendaBirthday =
    UiAgendaBirthday(
      id = id,
      dateTime = LocalDateTime.now(),
      name = id,
      ageFormatted = "",
      remainingTimeFormatted = null,
      color = 0,
      contrastColor = 0,
      dateFormatted = "",
    )

  private fun stubRescheduleTexts() {
    every { textProvider.getQuantityString(any(), any()) } answers { "q${firstArg<Int>()}:${secondArg<Int>()}" }
    every { textProvider.getString(any()) } answers { "s${firstArg<Int>()}" }
    every { textProvider.getString(any(), *anyVararg()) } answers { "f${firstArg<Int>()}" }
  }

  private fun selectedReminderVm(): AgendaViewModel {
    val vm = readyViewModelWithReminderAndBirthday()
    vm.onItemLongClick("r1")
    return vm
  }

  private val originalState = RestoreReminderStatesUseCase.State(
    id = "r1",
    eventDateTime = LocalDateTime.of(2025, 3, 8, 9, 0),
    eventCount = 2L,
    isActive = true,
  )

  @Test
  fun `reschedules selected reminders to the requested target and clears the selection`() =
    runTest {
      stubRescheduleTexts()
      val vm = selectedReminderVm()
      coEvery { restoreReminderStatesUseCase.capture(listOf("r1")) } returns listOf(originalState)
      coEvery { rescheduleRemindersUseCase(listOf("r1"), RescheduleRemindersUseCase.Target.Tomorrow) } returns
        RescheduleRemindersUseCase.Summary(moved = 1, skipped = emptyList())

      vm.onRescheduleSelectedTomorrow()

      coVerify(exactly = 1) { rescheduleRemindersUseCase(listOf("r1"), RescheduleRemindersUseCase.Target.Tomorrow) }
      assertEquals(0, vm.agendaScreenState.first().selectedCount)
      val event = vm.navigationEvent.value!!.peekContent() as AgendaViewModel.NavigationEvent.ShowRescheduleResult
      assertTrue(event.canUndo)
    }

  @Test
  fun `passes the picked date time as reschedule target`() =
    runTest {
      stubRescheduleTexts()
      val vm = selectedReminderVm()
      val picked = LocalDateTime.of(2025, 4, 1, 10, 30)
      coEvery { restoreReminderStatesUseCase.capture(any()) } returns listOf(originalState)
      coEvery { rescheduleRemindersUseCase(any(), any()) } returns
        RescheduleRemindersUseCase.Summary(moved = 1, skipped = emptyList())

      vm.onRescheduleSelectedPicked(picked)

      coVerify { rescheduleRemindersUseCase(listOf("r1"), RescheduleRemindersUseCase.Target.Picked(picked)) }
    }

  @Test
  fun `reports skipped reminders without offering undo when nothing moved`() =
    runTest {
      stubRescheduleTexts()
      val vm = selectedReminderVm()
      coEvery { restoreReminderStatesUseCase.capture(any()) } returns listOf(originalState)
      coEvery { rescheduleRemindersUseCase(any(), any()) } returns
        RescheduleRemindersUseCase.Summary(
          moved = 0,
          skipped = listOf(
            RescheduleRemindersUseCase.Skipped("r1", RescheduleRemindersUseCase.SkipReason.UNSUPPORTED_TYPE),
          ),
        )

      vm.onRescheduleSelectedToday()

      val event = vm.navigationEvent.value!!.peekContent() as AgendaViewModel.NavigationEvent.ShowRescheduleResult
      assertFalse(event.canUndo)
    }

  @Test
  fun `undo restores only the reminders that were moved`() =
    runTest {
      stubRescheduleTexts()
      val vm = selectedReminderVm()
      coEvery { restoreReminderStatesUseCase.capture(any()) } returns listOf(originalState)
      coEvery { rescheduleRemindersUseCase(any(), any()) } returns
        RescheduleRemindersUseCase.Summary(moved = 1, skipped = emptyList())
      coEvery { restoreReminderStatesUseCase(any()) } just Runs
      vm.onRescheduleSelectedToday()

      vm.onRescheduleUndoClicked()

      coVerify(exactly = 1) { restoreReminderStatesUseCase(listOf(originalState)) }
    }

  @Test
  fun `undo does nothing when the reminder was skipped`() =
    runTest {
      stubRescheduleTexts()
      val vm = selectedReminderVm()
      coEvery { restoreReminderStatesUseCase.capture(any()) } returns listOf(originalState)
      coEvery { rescheduleRemindersUseCase(any(), any()) } returns
        RescheduleRemindersUseCase.Summary(
          moved = 0,
          skipped = listOf(
            RescheduleRemindersUseCase.Skipped("r1", RescheduleRemindersUseCase.SkipReason.NOTHING_TO_MOVE),
          ),
        )
      vm.onRescheduleSelectedToday()

      vm.onRescheduleUndoClicked()

      coVerify(exactly = 0) { restoreReminderStatesUseCase(any()) }
    }

  @Test
  fun `custom smart list keeps only reminders returned by the smart list use case`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(reminderV2(id = "in-list"), reminderV2(id = "outside-list"))
      stubCustomSmartList("list-a", listOf("in-list"))

      val result = viewModel.loadMerged("", setOf(AgendaCategory.REMINDERS), customSmartListId = "list-a")

      assertEquals(listOf("in-list"), result.items.map { it.id })
    }

  @Test
  fun `selecting a custom smart list shows only its reminders in the screen state`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(reminderV2(id = "in-list"), reminderV2(id = "outside-list"))
      stubCustomSmartList("list-a", listOf("in-list"))

      viewModel.onCustomSmartListSelected("list-a")

      val items = (viewModel.agendaScreenState.first().listState as ListState.Ready).items
      assertEquals(listOf("in-list"), items.map { it.id })
    }

  @Test
  fun `custom smart list drops birthdays even when birthdays category is selected`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns listOf(reminderV2(id = "r1"))
      coEvery { birthdayRepository.getAll() } returns listOf(reminderBirthday("b1"))
      stubCustomSmartList("list-a", listOf("r1"))

      val result = viewModel.loadMerged("", AgendaCategory.entries.toSet(), customSmartListId = "list-a")

      assertEquals(listOf("r1"), result.items.map { it.id })
    }

  @Test
  fun `custom smart list returns no items when the smart list is missing`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns listOf(reminderV2(id = "r1"))
      coEvery { getSmartListRemindersUseCase("missing", any()) } returns null

      val result = viewModel.loadMerged("", setOf(AgendaCategory.REMINDERS), customSmartListId = "missing")

      assertEquals(emptyList<UiAgendaItem>(), result.items)
    }

  @Test
  fun `custom smart list returns no items when it matches no reminders`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns listOf(reminderV2(id = "r1"))
      stubCustomSmartList("list-a", emptyList())

      val result = viewModel.loadMerged("", setOf(AgendaCategory.REMINDERS), customSmartListId = "list-a")

      assertEquals(emptyList<UiAgendaItem>(), result.items)
    }

  @Test
  fun `custom smart list still intersects with the group filter`() =
    runTest {
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(
          reminderV2(id = "in-list-and-group", groupId = "group-1"),
          reminderV2(id = "in-list-only", groupId = "group-2"),
          reminderV2(id = "in-group-only", groupId = "group-1"),
        )
      stubCustomSmartList("list-a", listOf("in-list-and-group", "in-list-only"))

      val result = viewModel.loadMerged(
        "",
        setOf(AgendaCategory.REMINDERS),
        customSmartListId = "list-a",
        groupId = "group-1",
      )

      assertEquals(listOf("in-list-and-group"), result.items.map { it.id })
    }

  @Test
  fun `selecting a custom smart list clears the built-in smart list selection`() =
    runTest {
      stubNow(LocalDateTime.of(2026, 8, 2, 12, 0))
      stubCustomSmartList("list-a", emptyList())
      viewModel.onSmartListSelected(SmartListFilter.TODAY)

      viewModel.onCustomSmartListSelected("list-a")

      val state = viewModel.agendaScreenState.first()
      assertNull(state.selectedSmartList)
      assertEquals("list-a", state.selectedCustomSmartListId)
    }

  @Test
  fun `selecting a built-in smart list clears the custom smart list selection`() =
    runTest {
      stubNow(LocalDateTime.of(2026, 8, 2, 12, 0))
      stubCustomSmartList("list-a", emptyList())
      viewModel.onCustomSmartListSelected("list-a")

      viewModel.onSmartListSelected(SmartListFilter.TODAY)

      val state = viewModel.agendaScreenState.first()
      assertEquals(SmartListFilter.TODAY, state.selectedSmartList)
      assertNull(state.selectedCustomSmartListId)
    }

  @Test
  fun `selecting the same custom smart list again deselects it`() =
    runTest {
      stubCustomSmartList("list-a", emptyList())
      viewModel.onCustomSmartListSelected("list-a")

      viewModel.onCustomSmartListSelected("list-a")

      assertNull(viewModel.agendaScreenState.first().selectedCustomSmartListId)
    }

  @Test
  fun `custom smart list chips are sorted by sort order and carry their counts`() =
    runTest {
      val now = LocalDateTime.of(2026, 8, 3, 1, 0)
      stubNow(now)
      val listA = smartList("list-a", sortOrder = 1)
      val listB = smartList("list-b", sortOrder = 2)
      coEvery { getSmartListRemindersUseCase.counts(listOf(listA, listB), now) } returns
        mapOf("list-a" to 3, "list-b" to 0)

      val vm = viewModelObservingSmartLists(flowOf(listOf(listB, listA)))

      assertEquals(
        listOf(SmartListChipItem("list-a", "list-a", 3), SmartListChipItem("list-b", "list-b", 0)),
        vm.agendaScreenState.first().customSmartLists,
      )
    }

  @Test
  fun `pinned custom smart list chips come first, each group sorted by sort order`() =
    runTest {
      stubNow(LocalDateTime.of(2026, 8, 3, 1, 0))
      val unpinnedLate = smartList("unpinned-late", sortOrder = 3)
      val unpinnedEarly = smartList("unpinned-early", sortOrder = 1)
      val pinnedLate = smartList("pinned-late", sortOrder = 2, pinned = true)
      val pinnedEarly = smartList("pinned-early", sortOrder = 0, pinned = true)
      coEvery { getSmartListRemindersUseCase.counts(any(), any()) } returns emptyMap()

      val vm = viewModelObservingSmartLists(
        flowOf(listOf(unpinnedLate, pinnedLate, unpinnedEarly, pinnedEarly)),
      )

      assertEquals(
        listOf("pinned-early", "pinned-late", "unpinned-early", "unpinned-late"),
        vm.agendaScreenState.first().customSmartLists.map { it.id },
      )
    }

  @Test
  fun `unpinned custom smart list chips keep sort order when no list is pinned`() =
    runTest {
      stubNow(LocalDateTime.of(2026, 8, 3, 1, 0))
      coEvery { getSmartListRemindersUseCase.counts(any(), any()) } returns emptyMap()

      val vm = viewModelObservingSmartLists(
        flowOf(
          listOf(
            smartList("c", sortOrder = 2),
            smartList("a", sortOrder = 0),
            smartList("b", sortOrder = 1),
          ),
        ),
      )

      assertEquals(
        listOf("a", "b", "c"),
        vm.agendaScreenState.first().customSmartLists.map { it.id },
      )
    }

  @Test
  fun `pinning a custom smart list does not hide any other chip`() =
    runTest {
      stubNow(LocalDateTime.of(2026, 8, 3, 1, 0))
      coEvery { getSmartListRemindersUseCase.counts(any(), any()) } returns emptyMap()

      val vm = viewModelObservingSmartLists(
        flowOf(
          listOf(
            smartList("pinned", sortOrder = 5, pinned = true),
            smartList("plain-1", sortOrder = 0),
            smartList("plain-2", sortOrder = 1),
          ),
        ),
      )

      assertEquals(
        setOf("pinned", "plain-1", "plain-2"),
        vm.agendaScreenState.first().customSmartLists.map { it.id }.toSet(),
      )
      assertEquals(3, vm.agendaScreenState.first().customSmartLists.size)
    }

  @Test
  fun `custom smart list counts stay attached to their own chip after pinned reordering`() =
    runTest {
      val now = LocalDateTime.of(2026, 8, 3, 1, 0)
      stubNow(now)
      val unpinned = smartList("unpinned", sortOrder = 0)
      val pinned = smartList("pinned", sortOrder = 1, pinned = true)
      coEvery { getSmartListRemindersUseCase.counts(any(), now) } returns
        mapOf("unpinned" to 7, "pinned" to 2)

      val vm = viewModelObservingSmartLists(flowOf(listOf(unpinned, pinned)))

      assertEquals(
        listOf(
          SmartListChipItem("pinned", "pinned", 2),
          SmartListChipItem("unpinned", "unpinned", 7),
        ),
        vm.agendaScreenState.first().customSmartLists,
      )
    }

  @Test
  fun `smart list counts are computed from local now`() =
    runTest {
      val localNow = LocalDateTime.of(2026, 8, 3, 1, 0)
      stubNow(localNow)
      val list = smartList("list-a")
      coEvery { getSmartListRemindersUseCase.counts(listOf(list), localNow) } returns mapOf("list-a" to 2)

      viewModelObservingSmartLists(flowOf(listOf(list)))

      coVerify(exactly = 1) { getSmartListRemindersUseCase.counts(listOf(list), localNow) }
    }

  @Test
  fun `built-in smart list still compares against UTC now while counts use local now`() =
    runTest {
      val localNow = LocalDateTime.of(2026, 8, 3, 1, 0)
      val utcNow = LocalDateTime.of(2026, 8, 2, 23, 0)
      stubNow(localNow)
      every { dateTimeManager.localToUtc(localNow) } returns utcNow
      coEvery { reminderV2Repository.getByRemovedStatus(removed = false) } returns
        listOf(reminderV2(id = "due-utc-today", eventDateTime = LocalDateTime.of(2026, 8, 2, 23, 30)))

      val result = viewModel.loadMerged("", setOf(AgendaCategory.REMINDERS), SmartListFilter.TODAY)

      assertEquals(listOf("due-utc-today"), result.items.map { it.id })
      verify(exactly = 1) { dateTimeManager.localToUtc(localNow) }
    }

  @Test
  fun `clears the custom selection once the selected smart list disappears`() =
    runTest {
      stubNow(LocalDateTime.of(2026, 8, 2, 12, 0))
      val smartLists = MutableStateFlow(listOf(smartList("list-a")))
      val vm = viewModelObservingSmartLists(smartLists)
      stubCustomSmartList("list-a", emptyList())
      vm.onCustomSmartListSelected("list-a")
      assertEquals("list-a", vm.agendaScreenState.first().selectedCustomSmartListId)

      smartLists.value = emptyList()

      // Chip rebuild is debounced by 200ms of real time, so wait for the state rather than a fixed delay.
      val state = vm.agendaScreenState.first { it.selectedCustomSmartListId == null && it.customSmartLists.isEmpty() }
      assertNull(state.selectedCustomSmartListId)
    }

  @Test
  fun `add smart list click opens the smart list editor for a new list`() {
    viewModel.onAddSmartListClick()

    assertEquals(
      AgendaViewModel.NavigationEvent.OpenSmartListEdit(null),
      viewModel.navigationEvent.value!!.peekContent(),
    )
  }

  @Test
  fun `edit smart list click opens the smart list editor for that list`() {
    viewModel.onEditSmartListClick("list-a")

    assertEquals(
      AgendaViewModel.NavigationEvent.OpenSmartListEdit("list-a"),
      viewModel.navigationEvent.value!!.peekContent(),
    )
  }

  private fun stubNow(now: LocalDateTime) {
    every { dateTimeManager.getCurrentDateTime() } returns now
  }

  @Test
  fun `add smart list click opens the smart list editor without an id under the free limit`() {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.Allowed

    viewModel.onAddSmartListClick()

    assertEquals(
      AgendaViewModel.NavigationEvent.OpenSmartListEdit(null),
      viewModel.navigationEvent.value?.peekContent(),
    )
  }

  @Test
  fun `add smart list click does not send a feature gate event under the free limit`() {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.Allowed

    viewModel.onAddSmartListClick()

    verify(exactly = 0) { analyticsEventSender.send(FeatureGateTappedEvent(Feature.SMART_LIST)) }
  }

  @Test
  fun `add smart list click opens the Pro screen at the free limit`() {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.LimitReached

    viewModel.onAddSmartListClick()

    assertEquals(
      AgendaViewModel.NavigationEvent.OpenProVersion,
      viewModel.navigationEvent.value?.peekContent(),
    )
  }

  @Test
  fun `add smart list click never opens the smart list editor at the free limit`() {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.LimitReached

    viewModel.onAddSmartListClick()

    val emitted = viewModel.navigationEvent.value?.peekContent()
    assertFalse(emitted is AgendaViewModel.NavigationEvent.OpenSmartListEdit)
  }

  @Test
  fun `add smart list click sends a smart list feature gate event at the free limit`() {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.LimitReached

    viewModel.onAddSmartListClick()

    verify(exactly = 1) { analyticsEventSender.send(FeatureGateTappedEvent(Feature.SMART_LIST)) }
  }

  private fun stubCustomSmartList(id: String, reminderIds: List<String>) {
    coEvery { getSmartListRemindersUseCase(id, any()) } returns
      SmartListReminders(reminders = reminderIds.map { reminderV2(id = it) }, count = reminderIds.size)
  }

  private fun smartList(id: String, sortOrder: Int = 0, pinned: Boolean = false) =
    SmartList(id = id, name = id, sortOrder = sortOrder, pinned = pinned)

  private fun viewModelObservingSmartLists(smartLists: Flow<List<SmartList>>): AgendaViewModel {
    every { smartListRepository.observeAll() } returns smartLists
    return AgendaViewModel(
      dispatcherProvider = mockDispatcherProvider(),
      textProvider = textProvider,
      reminderV2Repository = reminderV2Repository,
      groupV2Repository = groupV2Repository,
      birthdayRepository = birthdayRepository,
      tagRepository = tagRepository,
      tagAssignmentRepository = tagAssignmentRepository,
      uiAgendaItemAdapter = uiAgendaItemAdapter,
      resolveWaitingTitlesUseCase = resolveWaitingTitlesUseCase,
      dateTimeManager = dateTimeManager,
      birthdaySmartListPredicate = birthdaySmartListPredicate,
      moveReminderToArchiveUseCase = moveReminderToArchiveUseCase,
      skipReminderUseCase = skipReminderUseCase,
      toggleReminderStateUseCase = toggleReminderStateUseCase,
      togglePinnedReminderUseCase = togglePinnedReminderUseCase,
      deleteReminderUseCase = deleteReminderUseCase,
      deleteBirthdayUseCase = deleteBirthdayUseCase,
      reminderPreferences = reminderPreferences,
      pendingDeleteCoordinator = pendingDeleteCoordinator,
      rescheduleRemindersUseCase = rescheduleRemindersUseCase,
      restoreReminderStatesUseCase = restoreReminderStatesUseCase,
      smartListRepository = smartListRepository,
      getSmartListRemindersUseCase = getSmartListRemindersUseCase,
      canCreateSmartListUseCase = canCreateSmartListUseCase,
      analyticsEventSender = analyticsEventSender,
    )
  }
}
