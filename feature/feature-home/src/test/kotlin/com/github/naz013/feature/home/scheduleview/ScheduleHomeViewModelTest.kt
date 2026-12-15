package com.github.naz013.feature.home.scheduleview

import com.github.naz013.testing.BaseTest
import com.github.naz013.featureflags.FeatureFlag
import com.github.naz013.featureflags.FeatureFlags
import com.github.naz013.feature.home.HomePreferences
import com.github.naz013.feature.home.ResolvedEventAction
import com.github.naz013.feature.home.BannerState
import com.github.naz013.feature.home.EmptyKind
import com.github.naz013.feature.home.HeaderNavigationItem
import com.github.naz013.feature.home.HomeEvent
import com.github.naz013.feature.home.HomeScreenState
import com.github.naz013.feature.home.ListState
import com.github.naz013.feature.home.TimeSection
import com.github.naz013.feature.home.TodaySchedule
import com.github.naz013.feature.home.events
import com.github.naz013.feature.home.withSelectedEvent
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.analytics.AnalyticsEventSender
import com.github.naz013.analytics.Feature
import com.github.naz013.analytics.FeatureGateTappedEvent
import com.github.naz013.cloudapi.googletasks.GoogleTasksAuthManager
import com.github.naz013.common.TextProvider
import com.github.naz013.common.system.ProTrialController
import com.github.naz013.platform.BuildInfo
import kotlinx.coroutines.flow.MutableStateFlow
import com.github.naz013.ui.common.R
import com.github.naz013.legal.LegalDocumentRepository
import com.github.naz013.legal.LegalDocumentType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.slot
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import androidx.compose.ui.graphics.Color
import com.github.naz013.domain.Birthday
import com.github.naz013.domain.Tag
import com.github.naz013.domain.TaggedItemType
import com.github.naz013.domain.reminder.v2.GroupV2
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.reminder.v2.SyncMetadata
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.feature.home.GroupOption
import com.github.naz013.feature.home.SelectionSheet
import com.github.naz013.ui.tag.TagChipState
import com.github.naz013.logic.reminder.today.TodayBucket
import com.github.naz013.logic.reminder.today.TodayItem
import com.github.naz013.logic.reminder.usecase.CompleteReminderUseCase
import com.github.naz013.logic.reminder.usecase.DeleteReminderUseCase
import com.github.naz013.logic.reminder.usecase.MoveReminderToArchiveUseCase
import com.github.naz013.logic.reminder.usecase.RescheduleRemindersUseCase
import com.github.naz013.repository.ReminderV2Repository
import com.github.naz013.repository.GroupV2Repository
import com.github.naz013.repository.TagRepository
import com.github.naz013.repository.SmartListRepository
import com.github.naz013.logic.reminder.smartlist.CanCreateSmartListUseCase
import com.github.naz013.logic.reminder.smartlist.GetSmartListRemindersUseCase
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.logic.reminder.usecase.SaveReminderUseCase
import com.github.naz013.logic.tag.ToggleTagAssignmentUseCase
import com.github.naz013.ui.common.theme.ThemeProvider
import com.github.naz013.ui.tag.TagChipStateAdapter
import com.github.naz013.logic.reminder.usecase.RestoreReminderStatesUseCase
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import com.github.naz013.logic.reminder.smartlist.SmartListReminders
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.ui.common.compose.smartlist.SmartListChipItem
import org.threeten.bp.LocalDateTime
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDate
import org.threeten.bp.LocalTime

class ScheduleHomeViewModelTest : BaseTest() {
  private val observeTodayScheduleUseCase = mockk<ObserveTodayScheduleUseCase>()
  private val todayItemHomeEventMapper = mockk<TodayItemHomeEventMapper>()
  private val getTimeSectionsUseCase = mockk<GetTimeSectionsUseCase>()
  private val getGreetingTextUseCase = mockk<GetGreetingTextUseCase>()
  private val googleTasksAuthManager = mockk<GoogleTasksAuthManager>()
  private val getNavigationItemsUseCase = mockk<GetNavigationItemsUseCase>()
  private val homePreferences = mockk<HomePreferences>(relaxed = true)
  private val featureFlags = mockk<FeatureFlags>()
  private val whatsNewManager = mockk<WhatsNewManager>(relaxed = true)
  private val analyticsEventSender = mockk<AnalyticsEventSender>(relaxed = true)
  private val legalDocumentRepository = mockk<LegalDocumentRepository>(relaxed = true)
  private val buildInfo = mockk<BuildInfo>(relaxed = true)
  private val textProvider = mockk<TextProvider>()
  private val hasAnyUserContentUseCase = mockk<HasAnyUserContentUseCase>()
  private val proTrialController = mockk<ProTrialController>()
  private val rescheduleRemindersUseCase = mockk<RescheduleRemindersUseCase>()
  private val restoreReminderStatesUseCase = mockk<RestoreReminderStatesUseCase>()
  private val reminderV2Repository = mockk<ReminderV2Repository>()
  private val completeReminderUseCase = mockk<CompleteReminderUseCase>()
  private val moveReminderToArchiveUseCase = mockk<MoveReminderToArchiveUseCase>()
  private val deleteReminderUseCase = mockk<DeleteReminderUseCase>()
  private val groupV2Repository = mockk<GroupV2Repository>()
  private val tagRepository = mockk<TagRepository>()
  private val themeProvider = mockk<ThemeProvider>()
  private val tagChipStateAdapter = mockk<TagChipStateAdapter>()
  private val saveReminderUseCase = mockk<SaveReminderUseCase>()
  private val toggleTagAssignmentUseCase = mockk<ToggleTagAssignmentUseCase>()
  private val smartListRepository = mockk<SmartListRepository>()
  private val getSmartListRemindersUseCase = mockk<GetSmartListRemindersUseCase>()
  private val dateTimeManager = mockk<DateTimeManager>()
  private val canCreateSmartListUseCase = mockk<CanCreateSmartListUseCase>()
  private val remainingMillis = MutableStateFlow(0L)

  private lateinit var viewModel: ScheduleHomeViewModel

  @Before
  override fun setUp() {
    super.setUp()
    // GetGreetingTextUseCase.invoke has a `time: LocalTime = LocalTime.now()` default param,
    // evaluated fresh at every call site - stubbing the bare `()` call captures one exact
    // instant, which won't match the real call's (different) instant. Use any() instead.
    every { getGreetingTextUseCase(any()) } returns "Good morning"
    every { googleTasksAuthManager.isAuthorized() } returns true
    // Pro by default so existing menu/gating expectations don't all need to opt in; tests that
    // care about the free-user experience override this locally.
    every { buildInfo.isPro } returns true
    every { proTrialController.observeRemainingMillis() } returns remainingMillis
    every { observeTodayScheduleUseCase() } returns flowOf(snapshot())
    coEvery { todayItemHomeEventMapper(any(), any()) } returns emptyList()
    every { getTimeSectionsUseCase(any()) } returns emptyList()
    coEvery { getNavigationItemsUseCase(any(), any()) } returns emptyList()
    every { legalDocumentRepository.hasUpdate(any()) } returns false
    every { homePreferences.isUserLogged } returns true
    every { featureFlags.isEnabled(any()) } returns false
    every { whatsNewManager.hasChanges() } returns false
    coEvery { hasAnyUserContentUseCase() } returns true
    every { smartListRepository.observeAll() } returns flowOf(emptyList())
    every { reminderV2Repository.observeByRemovedStatus(any()) } returns flowOf()
    every { dateTimeManager.getCurrentDateTime() } returns LocalDateTime.of(2026, 8, 2, 12, 0)
    coEvery { getSmartListRemindersUseCase.counts(any(), any()) } returns emptyMap()
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.Allowed
    every { textProvider.getQuantityString(any(), any()) } answers {
      val label = when (firstArg<Int>()) {
        R.plurals.home_summary_left -> "left"
        R.plurals.home_summary_done -> "done"
        else -> "overdue"
      }
      "${secondArg<Int>()} $label"
    }

    viewModel = newViewModel(defaultDispatcher = Dispatchers.Unconfined)
  }

  @Test
  fun `header navigation items are reloaded when the pro trial starts and ends`() = runTest {
    val before = listOf(headerItem("before"))
    val during = listOf(headerItem("during"))
    val after = listOf(headerItem("after"))
    coEvery { getNavigationItemsUseCase(any(), any()) } returnsMany listOf(before, during, after)
    val states = mutableListOf<HomeScreenState>()
    val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }
    assertEquals(before, states.last().headerNavigationItems)

    remainingMillis.value = TimeUnit.HOURS.toMillis(1)
    assertEquals(during, states.last().headerNavigationItems)

    remainingMillis.value = 0L
    assertEquals(after, states.last().headerNavigationItems)
    coVerify(exactly = 3) { getNavigationItemsUseCase(any(), any()) }
    job.cancel()
  }

  private fun headerItem(subtitle: String) =
    HeaderNavigationItem(
      titleRes = 0,
      iconRes = 0,
      color = androidx.compose.ui.graphics.Color.Unspecified,
      navigationEvent = ScheduleHomeViewModel.ViewModelEvent.OpenCalendar,
      subtitle = subtitle,
    )

  @Test
  fun `add menu offers quick add once the pro trial makes the user pro`() = runTest {
    every { buildInfo.isPro } returns false
    val states = mutableListOf<HomeScreenState>()
    val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }
    assertFalse(states.last().addMenuItems.contains(ScheduleHomeViewModel.EventType.QuickAdd))

    every { buildInfo.isPro } returns true
    remainingMillis.value = TimeUnit.HOURS.toMillis(1)

    assertTrue(states.last().addMenuItems.contains(ScheduleHomeViewModel.EventType.QuickAdd))
    job.cancel()
  }

  @Test
  fun `loadData populates greeting, menu items, and header navigation items`() =
    runTest {
      coEvery { getNavigationItemsUseCase(any(), any()) } returns
        listOf(mockk<HeaderNavigationItem>())

      val state = viewModel.state.first()

      assertEquals("Good morning", state.greeting)
      assertEquals(1, state.headerNavigationItems.size)
      assertEquals(ScheduleHomeViewModel.EventType.entries, state.addMenuItems)
    }

  @Test
  fun `loadData restricts the add menu when Google Tasks is not authorized`() =
    runTest {
      every { googleTasksAuthManager.isAuthorized() } returns false

      val state = viewModel.state.first()

      assertEquals(
        listOf(
          ScheduleHomeViewModel.EventType.QuickAdd,
          ScheduleHomeViewModel.EventType.Reminder,
          ScheduleHomeViewModel.EventType.Birthday,
          ScheduleHomeViewModel.EventType.Note,
          ScheduleHomeViewModel.EventType.Todo,
        ),
        state.addMenuItems,
      )
    }

  @Test
  fun `loadData hides quick add from the menu for free users`() =
    runTest {
      every { buildInfo.isPro } returns false

      val state = viewModel.state.first()

      assertEquals(
        listOf(
          ScheduleHomeViewModel.EventType.Reminder,
          ScheduleHomeViewModel.EventType.Birthday,
          ScheduleHomeViewModel.EventType.GoogleTask,
          ScheduleHomeViewModel.EventType.Note,
          ScheduleHomeViewModel.EventType.Todo,
        ),
        state.addMenuItems,
      )
    }

  @Test
  fun `loadData shows an empty list state when there are no sections`() =
    runTest {
      val state = viewModel.state.first()

      assertEquals(ListState.Empty(EmptyKind.NothingPlanned), state.listState)
    }

  @Test
  fun `loadData marks the empty state as first run when the user has no content at all`() =
    runTest {
      coEvery { hasAnyUserContentUseCase() } returns false

      val state = viewModel.state.first()

      assertEquals(ListState.Empty(EmptyKind.FirstRun), state.listState)
      assertEquals("", state.daySummary)
    }

  @Test
  fun `loadData does not mark a clear day as first run when the user has content`() =
    runTest {
      coEvery { hasAnyUserContentUseCase() } returns true

      val state = viewModel.state.first()

      assertEquals(ListState.Empty(EmptyKind.NothingPlanned), state.listState)
    }

  @Test
  fun `loadData builds the day summary from left, done and overdue counts`() =
    runTest {
      val items = listOf(
        birthdayItem("done1", TodayBucket.Timed, NOW.minusHours(2)),
        birthdayItem("done2", TodayBucket.Timed, NOW.minusHours(1)),
        birthdayItem("timed", TodayBucket.Timed, NOW.plusHours(1)),
        birthdayItem("allDay", TodayBucket.AllDay, NOW.toLocalDate().atStartOfDay()),
        birthdayItem("anytime", TodayBucket.Anytime, NOW.toLocalDate().atStartOfDay()),
        overdueReminder(),
      )
      stubSchedule(items)

      val state = viewModel.state.first()

      assertEquals("3 left · 2 done · 1 overdue", state.daySummary)
    }

  @Test
  fun `loadData omits zero counts from the day summary`() =
    runTest {
      stubSchedule(listOf(birthdayItem("anytime", TodayBucket.Anytime, NOW.toLocalDate().atStartOfDay())))

      val state = viewModel.state.first()

      assertEquals("1 left", state.daySummary)
    }

  @Test
  fun `loadData extracts earlier day reminders into the overdue strip only`() =
    runTest {
      val overdue = overdueReminder("late")
      val timed = birthdayItem("timed", TodayBucket.Timed, NOW.plusHours(1))
      stubSchedule(listOf(overdue, timed))

      val state = viewModel.state.first()

      val schedule = (state.listState as ListState.Ready).schedule
      assertEquals(listOf("late"), schedule.overdue.map { it.id })
      assertEquals(listOf("timed"), schedule.upcomingTimed.map { it.event.id })
      assertTrue(schedule.earlierTimed.isEmpty())
      assertEquals(1, schedule.overdueCount)
    }

  @Test
  fun `loadData shows a ready state when only overdue reminders exist`() =
    runTest {
      stubSchedule(listOf(overdueReminder("late")))

      val state = viewModel.state.first()

      val schedule = (state.listState as ListState.Ready).schedule
      assertEquals(listOf("late"), schedule.overdue.map { it.id })
      assertEquals("1 overdue", state.daySummary)
    }

  @Test
  fun `onOverdueToggled expands and re-collapses the overdue strip`() =
    runTest {
      stubSchedule(listOf(overdueReminder("late")))
      val states = mutableListOf<HomeScreenState>()
      val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }

      val initial = (states.last().listState as ListState.Ready).schedule.isOverdueExpanded
      viewModel.onOverdueToggled()
      val afterFirst = (states.last().listState as ListState.Ready).schedule.isOverdueExpanded
      viewModel.onOverdueToggled()
      val afterSecond = (states.last().listState as ListState.Ready).schedule.isOverdueExpanded
      job.cancel()

      assertFalse(initial)
      assertTrue(afterFirst)
      assertFalse(afterSecond)
    }

  @Test
  fun `loadData shows a ready list state with time sections when events exist`() =
    runTest {
      val event =
        HomeEvent(
          id = "r1",
          text = "Buy milk",
          description = null,
          groupName = null,
          remaining = null,
          color = androidx.compose.ui.graphics.Color.Black,
          action = null,
          date = LocalDate.of(2026, 7, 15),
          time = LocalTime.of(9, 0),
          type = HomeEvent.EventType.Reminder,
        )
      val item = birthdayItem("r1", TodayBucket.Timed, NOW.plusHours(1))
      every { observeTodayScheduleUseCase() } returns flowOf(snapshot(item))
      coEvery { todayItemHomeEventMapper(listOf(item), NOW) } returns listOf(event)
      every { getTimeSectionsUseCase(listOf(event)) } returns
        listOf(com.github.naz013.feature.home.TimeSection(time = "9:00", event = event))

      val state = viewModel.state.first()

      val listState = state.listState
      assertTrue(listState is ListState.Ready)
      assertEquals(1, (listState as ListState.Ready).schedule.upcomingTimed.size)
    }

  @Test
  fun `loadData splits timed items into earlier and upcoming and keeps all-day and anytime buckets`() =
    runTest {
      val past = birthdayItem("past", TodayBucket.Timed, NOW.minusHours(2))
      val future = birthdayItem("future", TodayBucket.Timed, NOW.plusHours(2))
      val allDay = birthdayItem("allDay", TodayBucket.AllDay, NOW.toLocalDate().atStartOfDay())
      val anytime = birthdayItem("anytime", TodayBucket.Anytime, NOW.toLocalDate().atStartOfDay())
      every { observeTodayScheduleUseCase() } returns flowOf(snapshot(allDay, past, future, anytime))
      listOf(past, future, allDay, anytime).forEach { item ->
        coEvery { todayItemHomeEventMapper(listOf(item), NOW) } returns listOf(homeEvent(item.id))
      }
      every { getTimeSectionsUseCase(any()) } answers {
        firstArg<List<HomeEvent>>().map { TimeSection(time = "t", event = it) }
      }

      val state = viewModel.state.first()

      val schedule = (state.listState as ListState.Ready).schedule
      assertEquals(listOf("past"), schedule.earlierTimed.map { it.event.id })
      assertEquals(listOf("future"), schedule.upcomingTimed.map { it.event.id })
      assertEquals(listOf("allDay"), schedule.allDay.map { it.id })
      assertEquals(listOf("anytime"), schedule.anytime.map { it.id })
      assertEquals(1, schedule.earlierCount)
      assertTrue(schedule.showNowMarker)
      assertFalse(schedule.isEarlierExpanded)
    }

  @Test
  fun `loadData shows a ready state when only anytime items exist`() =
    runTest {
      val anytime = birthdayItem("anytime", TodayBucket.Anytime, NOW.toLocalDate().atStartOfDay())
      every { observeTodayScheduleUseCase() } returns flowOf(snapshot(anytime))
      coEvery { todayItemHomeEventMapper(any(), any()) } returns listOf(homeEvent("anytime"))

      val state = viewModel.state.first()

      val schedule = (state.listState as ListState.Ready).schedule
      assertEquals(listOf("anytime"), schedule.anytime.map { it.id })
      assertFalse(schedule.showNowMarker)
    }

  @Test
  fun `withSelectedEvent marks all-day and earlier timed events as selected`() {
    val schedule = TodaySchedule(
      earlierTimed = listOf(TimeSection("t", homeEvent("early"))),
      allDay = listOf(homeEvent("allDay")),
    )
    val state = HomeScreenState(listState = ListState.Ready(schedule))

    val allDaySelected = (state.withSelectedEvent("allDay").listState as ListState.Ready).schedule
    val earlierSelected = (state.withSelectedEvent("early").listState as ListState.Ready).schedule

    assertTrue(allDaySelected.allDay.single().isHighlighted)
    assertFalse(allDaySelected.earlierTimed.single().event.isHighlighted)
    assertTrue(earlierSelected.earlierTimed.single().event.isHighlighted)
    assertFalse(earlierSelected.allDay.single().isHighlighted)
  }

  @Test
  fun `loadData does not show the now marker when the day has only all-day items`() =
    runTest {
      val allDay = birthdayItem("allDay", TodayBucket.AllDay, NOW.toLocalDate().atStartOfDay())
      every { observeTodayScheduleUseCase() } returns flowOf(snapshot(allDay))
      coEvery { todayItemHomeEventMapper(any(), any()) } returns listOf(homeEvent("allDay"))

      val state = viewModel.state.first()

      val schedule = (state.listState as ListState.Ready).schedule
      assertFalse(schedule.showNowMarker)
      assertFalse(schedule.showEarlierHeader)
      assertEquals(listOf("allDay"), schedule.allDay.map { it.id })
    }

  @Test
  fun `loadData shows a ready list state when only calendar or task items exist`() =
    runTest {
      val task = TodayItem.Task(mockk(), NOW, TodayBucket.Anytime)
      every { observeTodayScheduleUseCase() } returns flowOf(snapshot(task))
      coEvery { todayItemHomeEventMapper(any(), any()) } returns listOf(homeEvent("task"))

      val state = viewModel.state.first()

      assertEquals(listOf("task"), (state.listState as ListState.Ready).schedule.anytime.map { it.id })
    }

  @Test
  fun `onEarlierTodayToggled flips the earlier today expanded flag`() =
    runTest {
      val past = birthdayItem("past", TodayBucket.Timed, NOW.minusHours(2))
      every { observeTodayScheduleUseCase() } returns flowOf(snapshot(past))
      coEvery { todayItemHomeEventMapper(any(), any()) } returns listOf(homeEvent("x"))
      every { getTimeSectionsUseCase(any()) } answers {
        firstArg<List<HomeEvent>>().map { TimeSection(time = "t", event = it) }
      }
      val states = mutableListOf<HomeScreenState>()
      val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }

      viewModel.onEarlierTodayToggled()
      val expandedAfterFirst = (states.last().listState as ListState.Ready).schedule.isEarlierExpanded
      viewModel.onEarlierTodayToggled()
      val expandedAfterSecond = (states.last().listState as ListState.Ready).schedule.isEarlierExpanded
      job.cancel()

      assertTrue(expandedAfterFirst)
      assertFalse(expandedAfterSecond)
    }

  @Test
  fun `loadData shows the privacy banner when the privacy policy has an update`() =
    runTest {
      every { legalDocumentRepository.hasUpdate(LegalDocumentType.PRIVACY_POLICY) } returns true

      val state = viewModel.state.first()

      assertEquals(BannerState.Privacy, state.bannerState)
    }

  @Test
  fun `loadData shows the login banner when the user is logged out and google drive is enabled`() =
    runTest {
      every { homePreferences.isUserLogged } returns false
      every { featureFlags.isEnabled(FeatureFlag.GOOGLE_DRIVE) } returns true

      val state = viewModel.state.first()

      assertEquals(BannerState.Login, state.bannerState)
    }

  @Test
  fun `loadData shows the whats-new banner when there are changes and no higher-priority banner`() =
    runTest {
      every { whatsNewManager.hasChanges() } returns true

      val state = viewModel.state.first()

      assertEquals(BannerState.WhatsNew, state.bannerState)
    }

  @Test
  fun `loadData shows no banner when nothing applies`() =
    runTest {
      val state = viewModel.state.first()

      assertEquals(null, state.bannerState)
    }

  @Test
  fun `onEventTypeSelected Reminder posts OpenCreateReminder`() {
    viewModel.onEventTypeSelected(ScheduleHomeViewModel.EventType.Reminder)

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenCreateReminder,
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onEventTypeSelected Birthday posts OpenCreateBirthday`() {
    viewModel.onEventTypeSelected(ScheduleHomeViewModel.EventType.Birthday)

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenCreateBirthday,
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onEventTypeSelected GoogleTask posts OpenCreateGoogleTask`() {
    viewModel.onEventTypeSelected(ScheduleHomeViewModel.EventType.GoogleTask)

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenCreateGoogleTask,
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onEventTypeSelected Note posts OpenCreateNote`() {
    viewModel.onEventTypeSelected(ScheduleHomeViewModel.EventType.Note)

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenCreateNote,
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onEventTypeSelected QuickAdd posts OpenQuickAdd for pro users`() {
    every { buildInfo.isPro } returns true

    viewModel.onEventTypeSelected(ScheduleHomeViewModel.EventType.QuickAdd)

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenQuickAdd,
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onEventTypeSelected QuickAdd posts OpenProVersion and sends a gate event for free users`() {
    every { buildInfo.isPro } returns false

    viewModel.onEventTypeSelected(ScheduleHomeViewModel.EventType.QuickAdd)

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenProVersion,
      viewModel.event.value?.peekContent(),
    )
    verify { analyticsEventSender.send(FeatureGateTappedEvent(Feature.QUICK_ADD)) }
  }

  @Test
  fun `onPrivacyPolicyClick marks the policy seen and posts OpenPrivacy`() =
    runTest {
      viewModel.onPrivacyPolicyClick()

      verify { legalDocumentRepository.markSeen(LegalDocumentType.PRIVACY_POLICY) }
      assertEquals(
        ScheduleHomeViewModel.ViewModelEvent.OpenPrivacy,
        viewModel.event.value?.peekContent(),
      )
    }

  @Test
  fun `onPrivacyAcceptClick marks the policy seen without posting an event`() {
    viewModel.onPrivacyAcceptClick()

    verify { legalDocumentRepository.markSeen(LegalDocumentType.PRIVACY_POLICY) }
    assertEquals(null, viewModel.event.value?.peekContent())
  }

  @Test
  fun `onLoginDismissClick marks the user logged in without posting an event`() {
    viewModel.onLoginDismissClick()

    verify { homePreferences.isUserLogged = true }
    assertEquals(null, viewModel.event.value?.peekContent())
  }

  @Test
  fun `onLoginClick marks the user logged in and posts OpenCloudDrives`() {
    viewModel.onLoginClick()

    verify { homePreferences.isUserLogged = true }
    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenCloudDrives,
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onWhatsNewDetailsClick hides whats-new, sends analytics, and posts OpenWhatsNew`() {
    viewModel.onWhatsNewDetailsClick()

    verify { whatsNewManager.hideWhatsNew() }
    verify { analyticsEventSender.send(any()) }
    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenWhatsNew,
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onWhatsNewDismissClick hides whats-new without posting an event`() {
    viewModel.onWhatsNewDismissClick()

    verify { whatsNewManager.hideWhatsNew() }
    assertEquals(null, viewModel.event.value?.peekContent())
  }

  @Test
  fun `onSettingsClicked posts OpenSettings`() {
    viewModel.onSettingsClicked()

    assertEquals(ScheduleHomeViewModel.ViewModelEvent.OpenSettings, viewModel.event.value?.peekContent())
  }

  @Test
  fun `onSearchClicked posts OpenSearch`() {
    viewModel.onSearchClicked()

    assertEquals(ScheduleHomeViewModel.ViewModelEvent.OpenSearch, viewModel.event.value?.peekContent())
  }

  @Test
  fun `onEventClicked on a reminder posts OpenReminderDetails`() {
    val event =
      HomeEvent(
        id = "r1",
        text = null,
        description = null,
        groupName = null,
        remaining = null,
        color = androidx.compose.ui.graphics.Color.Black,
        action = null,
        date = LocalDate.now(),
        time = LocalTime.now(),
        type = HomeEvent.EventType.Reminder,
      )

    viewModel.onEventClicked(event)

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenReminderDetails("r1"),
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onEventClicked on a birthday posts OpenBirthdayDetails`() {
    val event =
      HomeEvent(
        id = "b1",
        text = null,
        description = null,
        groupName = null,
        remaining = null,
        color = androidx.compose.ui.graphics.Color.Black,
        action = null,
        date = LocalDate.now(),
        time = LocalTime.now(),
        type = HomeEvent.EventType.Birthday,
      )

    viewModel.onEventClicked(event)

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenBirthdayDetails("b1"),
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onEventClicked on a calendar event posts OpenCalendar and on a task posts OpenGoogleTasks`() {
    viewModel.onEventClicked(homeEvent("c1").copy(type = HomeEvent.EventType.CalendarEvent))
    assertEquals(ScheduleHomeViewModel.ViewModelEvent.OpenCalendar, viewModel.event.value?.peekContent())

    viewModel.onEventClicked(homeEvent("t1").copy(type = HomeEvent.EventType.Task))
    assertEquals(ScheduleHomeViewModel.ViewModelEvent.OpenGoogleTasks, viewModel.event.value?.peekContent())
  }

  @Test
  fun `onEventActionClicked posts an EventAction event with the resolved action`() {
    val resolvedAction = mockk<ResolvedEventAction>()
    val action = HomeEvent.EventAction(icon = 1, value = resolvedAction)

    viewModel.onEventActionClicked(action)

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.EventAction(resolvedAction),
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onHeaderNavigationItemClicked posts the item's navigation event`() {
    val item =
      HeaderNavigationItem(
        titleRes = 1,
        iconRes = 1,
        color = androidx.compose.ui.graphics.Color.Black,
        navigationEvent = ScheduleHomeViewModel.ViewModelEvent.OpenCalendar,
        subtitle = "",
      )

    viewModel.onHeaderNavigationItemClicked(item)

    assertEquals(ScheduleHomeViewModel.ViewModelEvent.OpenCalendar, viewModel.event.value?.peekContent())
  }

  @Test
  fun `onHeaderNavigationItemLongClicked posts OpenHeaderItemsSettings`() {
    viewModel.onHeaderNavigationItemLongClicked()

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenHeaderItemsSettings,
      viewModel.event.value?.peekContent(),
    )
  }

  private fun stubOverdueAndTexts(vararg ids: String) {
    stubSchedule(ids.map { overdueReminder(it) })
    every { textProvider.getQuantityString(any(), any()) } answers {
      val label = when (firstArg<Int>()) {
        R.plurals.reschedule_summary_moved -> "moved"
        R.plurals.reschedule_summary_skipped -> "skipped"
        else -> "other"
      }
      "$label ${secondArg<Int>()}"
    }
    every { textProvider.getString(any()) } answers { "s${firstArg<Int>()}" }
    every { textProvider.getString(any(), *anyVararg()) } answers { "f${firstArg<Int>()}" }
  }

  private val before = RestoreReminderStatesUseCase.State(
    id = "late",
    eventDateTime = LocalDateTime.of(2025, 3, 8, 9, 0),
    eventCount = 3L,
    isActive = true,
  )

  @Test
  fun `reschedule all shows the target sheet only when there are overdue reminders`() =
    runTest {
      stubOverdueAndTexts("late")
      viewModel.state.first()

      viewModel.onRescheduleAllClicked()

      assertTrue(viewModel.state.first().isRescheduleSheetVisible)
    }

  @Test
  fun `reschedule all does nothing when nothing is overdue`() =
    runTest {
      stubSchedule(emptyList())
      viewModel.state.first()

      viewModel.onRescheduleAllClicked()

      assertFalse(viewModel.state.first().isRescheduleSheetVisible)
    }

  @Test
  fun `rescheduling moves all overdue reminders and reports a moved summary with undo`() =
    runTest {
      stubOverdueAndTexts("late", "later")
      viewModel.state.first()
      coEvery { restoreReminderStatesUseCase.capture(listOf("late", "later")) } returns
        listOf(before, before.copy(id = "later"))
      coEvery { rescheduleRemindersUseCase(listOf("late", "later"), RescheduleRemindersUseCase.Target.Today) } returns
        RescheduleRemindersUseCase.Summary(moved = 2, skipped = emptyList())

      viewModel.onRescheduleTodayClicked()

      coVerify(exactly = 1) {
        rescheduleRemindersUseCase(listOf("late", "later"), RescheduleRemindersUseCase.Target.Today)
      }
      val result = viewModel.event.value!!.peekContent() as ScheduleHomeViewModel.ViewModelEvent.ShowRescheduleResult
      assertEquals("moved 2", result.message)
      assertTrue(result.canUndo)
      assertFalse(viewModel.state.first().isRescheduleSheetVisible)
    }

  @Test
  fun `rescheduling with skipped reminders appends the skip summary and undoes only moved ones`() =
    runTest {
      stubOverdueAndTexts("late", "loc")
      viewModel.state.first()
      coEvery { restoreReminderStatesUseCase.capture(any()) } returns listOf(before, before.copy(id = "loc"))
      coEvery { rescheduleRemindersUseCase(any(), any()) } returns
        RescheduleRemindersUseCase.Summary(
          moved = 1,
          skipped = listOf(RescheduleRemindersUseCase.Skipped("loc", RescheduleRemindersUseCase.SkipReason.UNSUPPORTED_TYPE)),
        )
      coEvery { restoreReminderStatesUseCase(any()) } just Runs

      viewModel.onRescheduleTomorrowClicked()
      viewModel.onRescheduleUndoClicked()

      val result = viewModel.event.value!!.peekContent() as ScheduleHomeViewModel.ViewModelEvent.ShowRescheduleResult
      assertTrue(result.message.startsWith("moved 1, "))
      coVerify(exactly = 1) { restoreReminderStatesUseCase(listOf(before)) }
    }

  @Test
  fun `picked date time is passed to the use case as the picked target`() =
    runTest {
      stubOverdueAndTexts("late")
      viewModel.state.first()
      val picked = LocalDateTime.of(2025, 4, 1, 10, 30)
      coEvery { restoreReminderStatesUseCase.capture(any()) } returns listOf(before)
      coEvery { rescheduleRemindersUseCase(any(), any()) } returns
        RescheduleRemindersUseCase.Summary(moved = 1, skipped = emptyList())

      viewModel.onReschedulePicked(picked)

      coVerify { rescheduleRemindersUseCase(listOf("late"), RescheduleRemindersUseCase.Target.Picked(picked)) }
    }

  @Test
  fun `nothing moved offers no undo`() =
    runTest {
      stubOverdueAndTexts("late")
      viewModel.state.first()
      coEvery { restoreReminderStatesUseCase.capture(any()) } returns listOf(before)
      coEvery { rescheduleRemindersUseCase(any(), any()) } returns
        RescheduleRemindersUseCase.Summary(
          moved = 0,
          skipped = listOf(RescheduleRemindersUseCase.Skipped("late", RescheduleRemindersUseCase.SkipReason.TARGET_IN_PAST)),
        )

      viewModel.onRescheduleTodayClicked()
      viewModel.onRescheduleUndoClicked()

      val result = viewModel.event.value!!.peekContent() as ScheduleHomeViewModel.ViewModelEvent.ShowRescheduleResult
      assertFalse(result.canUndo)
      coVerify(exactly = 0) { restoreReminderStatesUseCase(any()) }
    }

  @Test
  fun `long pressing a reminder starts multi-select and marks it selected`() = runTest {
    stubSchedule(listOf(overdueReminder("r1"), overdueReminder("r2")))
    val current = observeLatestState()

    viewModel.onEventLongClicked(homeEvent("r1"))

    assertEquals(setOf("r1"), current().selectedIdsOnScreen())
    assertEquals(1, current().selectedCount)
  }

  @Test
  fun `long pressing a birthday does not start multi-select`() = runTest {
    stubSchedule(listOf(overdueReminder("r1")))
    val current = observeLatestState()

    viewModel.onEventLongClicked(homeEvent("b1").copy(type = HomeEvent.EventType.Birthday))

    assertEquals(0, current().selectedCount)
  }

  @Test
  fun `tapping a reminder while selecting toggles it without opening details`() = runTest {
    stubSchedule(listOf(overdueReminder("r1"), overdueReminder("r2")))
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("r1"))

    viewModel.onEventClicked(homeEvent("r2"))
    assertEquals(setOf("r1", "r2"), current().selectedIdsOnScreen())
    viewModel.onEventClicked(homeEvent("r1"))

    assertEquals(setOf("r2"), current().selectedIdsOnScreen())
    assertNull(viewModel.event.value?.peekContent())
  }

  @Test
  fun `deselecting the last reminder exits selection so the next tap opens its details`() = runTest {
    stubSchedule(listOf(overdueReminder("r1")))
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("r1"))

    viewModel.onEventClicked(homeEvent("r1"))
    assertEquals(0, current().selectedCount)
    viewModel.onEventClicked(homeEvent("r1"))

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenReminderDetails("r1"),
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `cancelling selection clears every selected reminder`() = runTest {
    stubSchedule(listOf(overdueReminder("r1"), overdueReminder("r2")))
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("r1"))
    viewModel.onEventLongClicked(homeEvent("r2"))

    viewModel.onSelectionCancel()

    assertEquals(0, current().selectedCount)
    assertTrue(current().selectedIdsOnScreen().isEmpty())
  }

  @Test
  fun `tapping a birthday while selecting still opens its details and keeps the selection`() = runTest {
    stubSchedule(listOf(overdueReminder("r1")))
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("r1"))

    viewModel.onEventClicked(homeEvent("b1").copy(type = HomeEvent.EventType.Birthday))

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenBirthdayDetails("b1"),
      viewModel.event.value?.peekContent(),
    )
    assertEquals(1, current().selectedCount)
  }

  @Test
  fun `selected reminders that leave the live list are dropped and do not come back selected`() = runTest {
    val snapshots = MutableStateFlow(
      TodaySnapshot(listOf(overdueReminder("r1"), overdueReminder("r2")), NOW),
    )
    stubSchedule(emptyList())
    every { observeTodayScheduleUseCase() } returns snapshots
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("r1"))
    viewModel.onEventLongClicked(homeEvent("r2"))

    snapshots.value = TodaySnapshot(listOf(overdueReminder("r2")), NOW)
    assertEquals(setOf("r2"), current().selectedIdsOnScreen())
    assertEquals(1, current().selectedCount)

    snapshots.value = TodaySnapshot(listOf(overdueReminder("r1"), overdueReminder("r2")), NOW)
    assertEquals(setOf("r2"), current().selectedIdsOnScreen())
  }

  @Test
  fun `highlighting a reminder keeps it separate from the multi-selected one`() = runTest {
    stubSchedule(listOf(overdueReminder("r1"), overdueReminder("r2")))
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("r1"))

    viewModel.onSelectedEventIdChanged("r2")

    val byId = current().allEvents().associateBy { it.id }
    assertTrue(byId.getValue("r1").isSelected)
    assertFalse(byId.getValue("r1").isHighlighted)
    assertTrue(byId.getValue("r2").isHighlighted)
    assertFalse(byId.getValue("r2").isSelected)
  }

  @Test
  fun `completing the selection completes each selected reminder and offers no undo`() = runTest {
    val reminderA = mockk<ReminderV2>(relaxed = true)
    val reminderB = mockk<ReminderV2>(relaxed = true)
    stubSchedule(listOf(overdueReminder("a"), overdueReminder("b"), overdueReminder("c")))
    coEvery { reminderV2Repository.getById("a") } returns reminderA
    coEvery { reminderV2Repository.getById("b") } returns reminderB
    coEvery { completeReminderUseCase(any()) } answers { firstArg() }
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("a"))
    viewModel.onEventLongClicked(homeEvent("b"))

    viewModel.onCompleteSelectedClicked()

    coVerify(exactly = 1) { completeReminderUseCase(reminderA) }
    coVerify(exactly = 1) { completeReminderUseCase(reminderB) }
    assertEquals(0, current().selectedCount)
    assertNull(viewModel.undoDelete.latestEvent.value)
    assertNull(viewModel.event.value?.peekContent())
  }

  @Test
  fun `archiving the selection hides those reminders while the undo window is open`() = runTest {
    stubSchedule(listOf(overdueReminder("a"), overdueReminder("b"), overdueReminder("c")))
    stubBulkTexts()
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("a"))
    viewModel.onEventLongClicked(homeEvent("b"))

    viewModel.onArchiveSelectedClicked()

    assertEquals(listOf("c"), current().allEvents().map { it.id })
    assertEquals(0, current().selectedCount)
    assertEquals("archived", viewModel.undoDelete.latestEvent.value?.message)
    coVerify(exactly = 0) { moveReminderToArchiveUseCase(any()) }
  }

  @Test
  fun `undoing an archive restores the reminders and never archives them`() = runTest {
    stubSchedule(listOf(overdueReminder("a"), overdueReminder("b"), overdueReminder("c")))
    stubBulkTexts()
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("a"))
    viewModel.onEventLongClicked(homeEvent("b"))
    viewModel.onArchiveSelectedClicked()

    viewModel.undoDelete.undo(viewModel.undoDelete.latestEvent.value!!)
    clearViewModel()

    assertEquals(setOf("a", "b", "c"), current().allEvents().map { it.id }.toSet())
    coVerify(exactly = 0) { moveReminderToArchiveUseCase(any()) }
  }

  @Test
  fun `committing an archive moves each selected reminder to the archive`() = runTest {
    stubSchedule(listOf(overdueReminder("a"), overdueReminder("b"), overdueReminder("c")))
    stubBulkTexts()
    coEvery { moveReminderToArchiveUseCase(any()) } just Runs
    observeLatestState()
    viewModel.onEventLongClicked(homeEvent("a"))
    viewModel.onEventLongClicked(homeEvent("b"))
    viewModel.onArchiveSelectedClicked()

    viewModel.undoDelete.commit(viewModel.undoDelete.latestEvent.value!!)

    coVerify(exactly = 1) { moveReminderToArchiveUseCase("a") }
    coVerify(exactly = 1) { moveReminderToArchiveUseCase("b") }
    coVerify(exactly = 0) { moveReminderToArchiveUseCase("c") }
  }

  @Test
  fun `leaving the screen commits a pending archive instead of dropping it`() = runTest {
    stubSchedule(listOf(overdueReminder("a")))
    stubBulkTexts()
    coEvery { moveReminderToArchiveUseCase(any()) } just Runs
    observeLatestState()
    viewModel.onEventLongClicked(homeEvent("a"))
    viewModel.onArchiveSelectedClicked()

    clearViewModel()

    coVerify(exactly = 1) { moveReminderToArchiveUseCase("a") }
  }

  @Test
  fun `deleting the selection hides the reminders and deletes each one once committed`() = runTest {
    val reminderA = mockk<ReminderV2>(relaxed = true)
    val reminderB = mockk<ReminderV2>(relaxed = true)
    stubSchedule(listOf(overdueReminder("a"), overdueReminder("b"), overdueReminder("c")))
    stubBulkTexts()
    coEvery { reminderV2Repository.getById("a") } returns reminderA
    coEvery { reminderV2Repository.getById("b") } returns reminderB
    coEvery { deleteReminderUseCase(any()) } just Runs
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("a"))
    viewModel.onEventLongClicked(homeEvent("b"))

    viewModel.onDeleteSelectedClicked()
    assertEquals(listOf("c"), current().allEvents().map { it.id })
    assertEquals("deleted", viewModel.undoDelete.latestEvent.value?.message)
    coVerify(exactly = 0) { deleteReminderUseCase(any()) }

    viewModel.undoDelete.commit(viewModel.undoDelete.latestEvent.value!!)

    coVerify(exactly = 1) { deleteReminderUseCase(reminderA) }
    coVerify(exactly = 1) { deleteReminderUseCase(reminderB) }
  }

  @Test
  fun `reschedule selected does nothing when no reminder is selected`() = runTest {
    stubSchedule(listOf(overdueReminder("late")))
    stubRescheduleTexts()
    val current = observeLatestState()

    viewModel.onRescheduleSelectedClicked()

    assertFalse(current().isRescheduleSheetVisible)
  }

  @Test
  fun `reschedule selected moves only the selected reminders and clears the selection`() = runTest {
    stubSchedule(listOf(overdueReminder("late"), upcomingReminder("later")))
    stubRescheduleTexts()
    coEvery { restoreReminderStatesUseCase.capture(listOf("later")) } returns listOf(before.copy(id = "later"))
    coEvery { rescheduleRemindersUseCase(any(), any()) } returns
      RescheduleRemindersUseCase.Summary(moved = 1, skipped = emptyList())
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("later"))

    viewModel.onRescheduleSelectedClicked()
    assertTrue(current().isRescheduleSheetVisible)
    viewModel.onRescheduleTodayClicked()

    coVerify(exactly = 1) {
      rescheduleRemindersUseCase(listOf("later"), RescheduleRemindersUseCase.Target.Today)
    }
    assertEquals(0, current().selectedCount)
    assertFalse(current().isRescheduleSheetVisible)
  }

  @Test
  fun `reschedule all still targets only overdue reminders while a selection exists`() = runTest {
    stubSchedule(listOf(overdueReminder("late"), upcomingReminder("later")))
    stubRescheduleTexts()
    coEvery { restoreReminderStatesUseCase.capture(any()) } returns listOf(before)
    coEvery { rescheduleRemindersUseCase(any(), any()) } returns
      RescheduleRemindersUseCase.Summary(moved = 1, skipped = emptyList())
    observeLatestState()
    viewModel.onEventLongClicked(homeEvent("later"))

    viewModel.onRescheduleAllClicked()
    viewModel.onRescheduleTodayClicked()

    coVerify(exactly = 1) {
      rescheduleRemindersUseCase(listOf("late"), RescheduleRemindersUseCase.Target.Today)
    }
    coVerify(exactly = 0) { rescheduleRemindersUseCase(listOf("later"), any()) }
  }

  @Test
  fun `reschedule all after a selection reschedule goes back to overdue reminders`() = runTest {
    stubSchedule(listOf(overdueReminder("late"), upcomingReminder("later")))
    stubRescheduleTexts()
    coEvery { restoreReminderStatesUseCase.capture(any()) } returns listOf(before)
    coEvery { rescheduleRemindersUseCase(any(), any()) } returns
      RescheduleRemindersUseCase.Summary(moved = 1, skipped = emptyList())
    observeLatestState()
    viewModel.onEventLongClicked(homeEvent("later"))
    viewModel.onRescheduleSelectedClicked()
    viewModel.onRescheduleTodayClicked()

    viewModel.onRescheduleAllClicked()
    viewModel.onRescheduleTodayClicked()

    coVerify(exactly = 1) {
      rescheduleRemindersUseCase(listOf("later"), RescheduleRemindersUseCase.Target.Today)
    }
    coVerify(exactly = 1) {
      rescheduleRemindersUseCase(listOf("late"), RescheduleRemindersUseCase.Target.Today)
    }
  }

  @Test
  fun `move to group sheet lists every group`() = runTest {
    stubSchedule(listOf(overdueReminder("r1")))
    stubGroupsAndTags()
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("r1"))

    viewModel.onMoveSelectedToGroupClicked()

    assertEquals(
      SelectionSheet.MoveToGroup(
        listOf(
          GroupOption(id = "home", title = "Home", color = Color.Black),
          GroupOption(id = "work", title = "Work", color = Color.Black),
        ),
      ),
      current().selectionSheet,
    )
  }

  @Test
  fun `picking a group saves each reminder into it with a bumped version and clears the selection`() = runTest {
    stubSchedule(listOf(overdueReminder("r1"), overdueReminder("r2"), overdueReminder("r3")))
    stubGroupsAndTags()
    coEvery { reminderV2Repository.getById("r1") } returns reminderV2("r1", groupId = null, version = 3L)
    coEvery { reminderV2Repository.getById("r2") } returns null
    coEvery { reminderV2Repository.getById("r3") } returns reminderV2("r3", groupId = "work", version = 5L)
    coEvery { saveReminderUseCase(any()) } just Runs
    val current = observeLatestState()
    listOf("r1", "r2", "r3").forEach { viewModel.onEventLongClicked(homeEvent(it)) }
    viewModel.onMoveSelectedToGroupClicked()

    viewModel.onSelectionGroupPicked("work")

    coVerify(exactly = 1) {
      saveReminderUseCase(
        match {
          it.uuId == "r1" && it.groupId == "work" && it.sync.version == 4L &&
            it.sync.syncState == SyncState.WaitingForUpload
        },
      )
    }
    coVerify(exactly = 1) { saveReminderUseCase(any()) }
    assertEquals(0, current().selectedCount)
    assertNull(current().selectionSheet)
  }

  @Test
  fun `no move sheet opens when the selection is cleared while groups are loading`() = runTest {
    stubSchedule(listOf(overdueReminder("r1")))
    stubGroupsAndTags()
    coEvery { groupV2Repository.getAll() } coAnswers {
      viewModel.onSelectionCancel()
      listOf(group("work", "Work"))
    }
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("r1"))

    viewModel.onMoveSelectedToGroupClicked()

    assertNull(current().selectionSheet)
  }

  @Test
  fun `confirming tags attaches every chosen tag to every selected reminder and clears the selection`() = runTest {
    stubSchedule(listOf(overdueReminder("r1"), overdueReminder("r2")))
    stubGroupsAndTags()
    coEvery { toggleTagAssignmentUseCase(any(), any(), any(), any()) } just Runs
    val current = observeLatestState()
    listOf("r1", "r2").forEach { viewModel.onEventLongClicked(homeEvent(it)) }
    viewModel.onApplyTagsSelectedClicked()
    viewModel.onSelectionTagToggled("t1")
    viewModel.onSelectionTagToggled("t2")

    viewModel.onApplyTagsConfirmed()

    listOf("r1", "r2").forEach { id ->
      listOf("t1", "t2").forEach { tagId ->
        coVerify(exactly = 1) {
          toggleTagAssignmentUseCase(id, TaggedItemType.REMINDER, tagId, isSelected = false)
        }
      }
    }
    assertEquals(0, current().selectedCount)
    assertNull(current().selectionSheet)
  }

  @Test
  fun `confirming with no tags chosen keeps the selection and attaches nothing`() = runTest {
    stubSchedule(listOf(overdueReminder("r1")))
    stubGroupsAndTags()
    coEvery { toggleTagAssignmentUseCase(any(), any(), any(), any()) } just Runs
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("r1"))
    viewModel.onApplyTagsSelectedClicked()

    viewModel.onApplyTagsConfirmed()

    coVerify(exactly = 0) { toggleTagAssignmentUseCase(any(), any(), any(), any()) }
    assertEquals(1, current().selectedCount)
  }

  @Test
  fun `dismissing the sheet closes it and keeps the selection`() = runTest {
    stubSchedule(listOf(overdueReminder("r1")))
    stubGroupsAndTags()
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("r1"))
    viewModel.onMoveSelectedToGroupClicked()

    viewModel.onSelectionSheetDismissed()

    assertNull(current().selectionSheet)
    assertEquals(1, current().selectedCount)
  }

  @Test
  fun `manage tags closes the tag sheet and opens the tags screen`() = runTest {
    stubSchedule(listOf(overdueReminder("r1")))
    stubGroupsAndTags()
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("r1"))
    viewModel.onApplyTagsSelectedClicked()

    viewModel.onManageTagsClicked()

    assertNull(current().selectionSheet)
    assertEquals(ScheduleHomeViewModel.ViewModelEvent.OpenTags, viewModel.event.value?.peekContent())
  }

  @Test
  fun `cancelling the selection closes the open sheet and clears the selection`() = runTest {
    stubSchedule(listOf(overdueReminder("r1")))
    stubGroupsAndTags()
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("r1"))
    viewModel.onMoveSelectedToGroupClicked()

    viewModel.onSelectionCancel()

    assertNull(current().selectionSheet)
    assertEquals(0, current().selectedCount)
  }

  @Test
  fun `sheet closes when every selected reminder leaves the live list`() = runTest {
    val snapshots = MutableStateFlow(TodaySnapshot(listOf(overdueReminder("r1")), NOW))
    stubSchedule(emptyList())
    every { observeTodayScheduleUseCase() } returns snapshots
    stubGroupsAndTags()
    val current = observeLatestState()
    viewModel.onEventLongClicked(homeEvent("r1"))
    viewModel.onMoveSelectedToGroupClicked()
    assertTrue(current().selectionSheet is SelectionSheet.MoveToGroup)

    snapshots.value = TodaySnapshot(emptyList(), NOW)

    assertNull(current().selectionSheet)
    assertEquals(0, current().selectedCount)
  }

  private fun stubGroupsAndTags() {
    coEvery { groupV2Repository.getAll() } returns listOf(group("home", "Home"), group("work", "Work"))
    every { themeProvider.themedColor(any()) } returns Color.Black
    coEvery { tagRepository.getAll() } returns listOf(tag("t1", "Urgent"), tag("t2", "Errand"))
    every { tagChipStateAdapter(any()) } answers {
      firstArg<Tag>().let { TagChipState(id = it.id, name = it.name, color = Color.Black) }
    }
  }

  private fun group(id: String, title: String) = GroupV2(uuId = id, title = title)

  private fun tag(id: String, name: String) = Tag(id = id, name = name, color = 0)

  private fun reminderV2(id: String, groupId: String?, version: Long) =
    ReminderV2(
      uuId = id,
      groupId = groupId,
      schedule = ReminderSchedule(startDateTime = NOW),
      sync = SyncMetadata(version = version, syncState = SyncState.Synced),
    )

  private fun TestScope.observeLatestState(): () -> HomeScreenState {
    var latest = HomeScreenState()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      viewModel.state.collect { latest = it }
    }
    return { latest }
  }

  private fun HomeScreenState.allEvents(): List<HomeEvent> =
    (listState as? ListState.Ready)?.schedule?.events().orEmpty()

  private fun HomeScreenState.selectedIdsOnScreen(): Set<String> =
    allEvents().filter { it.isSelected }.mapTo(mutableSetOf()) { it.id }

  private fun clearViewModel() {
    ScheduleHomeViewModel::class.java.getDeclaredMethod("onCleared")
      .apply { isAccessible = true }
      .invoke(viewModel)
  }

  private fun stubBulkTexts() {
    every { textProvider.getText(R.string.reminders_archived_count, *anyVararg()) } returns "archived"
    every { textProvider.getText(R.string.reminders_deleted_count, *anyVararg()) } returns "deleted"
  }

  private fun stubRescheduleTexts() {
    every { textProvider.getQuantityString(any(), any()) } answers { "${secondArg<Int>()} other" }
    every { textProvider.getString(any()) } answers { "s${firstArg<Int>()}" }
    every { textProvider.getString(any(), *anyVararg()) } answers { "f${firstArg<Int>()}" }
  }

  private fun upcomingReminder(id: String): TodayItem =
    mockk<TodayItem.Reminder>(relaxed = true) {
      every { this@mockk.id } returns id
      every { bucket } returns TodayBucket.Timed
      every { dateTime } returns NOW.plusHours(2)
      every { isOverdue } returns false
    }

  private fun snapshot(vararg items: TodayItem) = TodaySnapshot(items.toList(), NOW)

  private fun overdueReminder(id: String = "overdue"): TodayItem =
    mockk<TodayItem.Reminder>(relaxed = true) {
      every { this@mockk.id } returns id
      every { bucket } returns TodayBucket.Timed
      every { dateTime } returns NOW.minusDays(1)
      every { isOverdue } returns true
    }

  private fun stubSchedule(items: List<TodayItem>) {
    every { observeTodayScheduleUseCase() } returns flowOf(TodaySnapshot(items, NOW))
    coEvery { todayItemHomeEventMapper(any(), any()) } answers {
      firstArg<List<TodayItem>>().map { homeEvent(it.id) }
    }
    every { getTimeSectionsUseCase(any()) } answers {
      firstArg<List<HomeEvent>>().map { TimeSection(time = "t", event = it) }
    }
  }

  private fun homeEvent(id: String) =
    HomeEvent(
      id = id,
      text = null,
      description = null,
      groupName = null,
      remaining = null,
      color = androidx.compose.ui.graphics.Color.Black,
      action = null,
      date = NOW.toLocalDate(),
      time = NOW.toLocalTime(),
      type = HomeEvent.EventType.Reminder,
    )

  private fun birthdayItem(
    id: String,
    bucket: TodayBucket,
    dateTime: LocalDateTime,
  ) = TodayItem.Birthday(Birthday(uuId = id, name = id, syncState = SyncState.Synced), dateTime, bucket)

  @Test
  fun `onSmartListSelected selects the list and a second tap on the same chip clears it`() =
    runTest {
      stubSchedule(listOf(overdueReminder("late")))
      stubSmartListMembers("work", "late")
      val states = mutableListOf<HomeScreenState>()
      val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }

      viewModel.onSmartListSelected("work")
      val selected = states.last().selectedSmartListId
      viewModel.onSmartListSelected("work")
      val cleared = states.last().selectedSmartListId
      job.cancel()

      assertEquals("work", selected)
      assertNull(cleared)
    }

  @Test
  fun `selected smart list keeps only its reminders and hides birthdays, calendar events and tasks`() =
    runTest {
      val member = upcomingReminder("member")
      val other = upcomingReminder("other")
      val late = overdueReminder("late")
      stubMixedSchedule(
        listOf(
          member,
          other,
          late,
          birthdayItem("bday", TodayBucket.Anytime, NOW.toLocalDate().atStartOfDay()),
          calendarItem("cal", TodayBucket.AllDay),
          taskItem("task", TodayBucket.Anytime),
        )
      )
      stubSmartListMembers("work", "member", "late")
      val states = mutableListOf<HomeScreenState>()
      val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }

      viewModel.onSmartListSelected("work")
      job.cancel()

      val schedule = (states.last().listState as ListState.Ready).schedule
      assertEquals(listOf("member"), schedule.upcomingTimed.map { it.event.id })
      assertEquals(listOf("late"), schedule.overdue.map { it.id })
      assertTrue(schedule.allDay.isEmpty())
      assertTrue(schedule.anytime.isEmpty())
    }

  @Test
  fun `day summary counts only the selected smart list reminders once a list is selected`() =
    runTest {
      stubMixedSchedule(
        listOf(
          upcomingReminder("a"),
          upcomingReminder("b"),
          birthdayItem("bday", TodayBucket.Anytime, NOW.toLocalDate().atStartOfDay()),
        )
      )
      stubSmartListMembers("work", "a")
      val states = mutableListOf<HomeScreenState>()
      val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }
      val unfiltered = states.last().daySummary

      viewModel.onSmartListSelected("work")
      job.cancel()

      assertEquals("3 left", unfiltered)
      assertEquals("1 left", states.last().daySummary)
    }

  @Test
  fun `selected smart list with no matching reminders shows the no-matches empty state`() =
    runTest {
      stubMixedSchedule(listOf(birthdayItem("bday", TodayBucket.Anytime, NOW.toLocalDate().atStartOfDay())))
      stubSmartListMembers("work")
      val states = mutableListOf<HomeScreenState>()
      val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }

      viewModel.onSmartListSelected("work")
      job.cancel()

      assertEquals(ListState.Empty(EmptyKind.NoSmartListMatches), states.last().listState)
      assertEquals("", states.last().daySummary)
    }

  @Test
  fun `selected smart list whose lookup returns null clears the selection and shows the unfiltered list`() =
    runTest {
      stubMixedSchedule(
        listOf(
          upcomingReminder("a"),
          birthdayItem("bday", TodayBucket.Anytime, NOW.toLocalDate().atStartOfDay()),
        )
      )
      coEvery { getSmartListRemindersUseCase(any<String>(), any()) } returns null
      val states = mutableListOf<HomeScreenState>()
      val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }

      viewModel.onSmartListSelected("gone")
      job.cancel()

      assertNull(states.last().selectedSmartListId)
      assertTrue(states.last().listState is ListState.Ready)
      assertEquals("2 left", states.last().daySummary)
    }

  @Test
  fun `smart list lookup uses the current date time from the date time manager`() =
    runTest {
      stubSchedule(emptyList())
      stubSmartListMembers("work")
      val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(mutableListOf()) }

      viewModel.onSmartListSelected("work")
      job.cancel()

      coVerify { getSmartListRemindersUseCase("work", LocalDateTime.of(2026, 8, 2, 12, 0)) }
    }

  @Test
  fun `selection clears when the selected smart list disappears from the chips`() =
    runTest {
      val lists = MutableStateFlow(listOf(smartList("work", "Work"), smartList("home", "Home")))
      every { smartListRepository.observeAll() } returns lists
      stubSchedule(listOf(upcomingReminder("a")))
      stubSmartListMembers("work", "a")
      viewModel = newViewModel(defaultDispatcher = StandardTestDispatcher(testScheduler))
      val states = mutableListOf<HomeScreenState>()
      val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }
      testScheduler.advanceUntilIdle()

      viewModel.onSmartListSelected("work")
      testScheduler.advanceUntilIdle()
      val selectedBefore = states.last().selectedSmartListId
      lists.value = listOf(smartList("home", "Home"))
      testScheduler.advanceUntilIdle()
      job.cancel()

      assertEquals("work", selectedBefore)
      assertNull(states.last().selectedSmartListId)
      assertEquals(listOf("home"), states.last().smartListChips.map { it.id })
    }

  @Test
  fun `onAddSmartListClick posts OpenSmartListEdit without an id`() {
    viewModel.onAddSmartListClick()

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenSmartListEdit(null),
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onAddSmartListClick does not send a smart list feature gate event under the free limit`() {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.Allowed

    viewModel.onAddSmartListClick()

    verify(exactly = 0) { analyticsEventSender.send(FeatureGateTappedEvent(Feature.SMART_LIST)) }
  }

  @Test
  fun `onAddSmartListClick posts OpenProVersion at the free limit`() {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.LimitReached

    viewModel.onAddSmartListClick()

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenProVersion,
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onAddSmartListClick never posts OpenSmartListEdit at the free limit`() {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.LimitReached

    viewModel.onAddSmartListClick()

    val emitted = viewModel.event.value?.peekContent()
    assertFalse(emitted is ScheduleHomeViewModel.ViewModelEvent.OpenSmartListEdit)
  }

  @Test
  fun `onAddSmartListClick sends a smart list feature gate event at the free limit`() {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.LimitReached

    viewModel.onAddSmartListClick()

    verify(exactly = 1) { analyticsEventSender.send(FeatureGateTappedEvent(Feature.SMART_LIST)) }
  }

  @Test
  fun `onEditSmartListClick posts OpenSmartListEdit with the smart list id`() {
    viewModel.onEditSmartListClick("work")

    assertEquals(
      ScheduleHomeViewModel.ViewModelEvent.OpenSmartListEdit("work"),
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `smart list chips are sorted pinned first then by sort order and carry their counts`() =
    runTest {
      every { smartListRepository.observeAll() } returns
        MutableStateFlow(
          listOf(
            smartList("a", "Alpha", sortOrder = 2),
            smartList("b", "Beta", pinned = true, sortOrder = 5),
            smartList("c", "Gamma", sortOrder = 1),
          )
        )
      val sortedArg = slot<List<SmartList>>()
      coEvery { getSmartListRemindersUseCase.counts(capture(sortedArg), any()) } returns
        mapOf("a" to 7, "b" to 3)
      viewModel = newViewModel(defaultDispatcher = StandardTestDispatcher(testScheduler))
      val states = mutableListOf<HomeScreenState>()
      val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }
      testScheduler.advanceUntilIdle()
      job.cancel()

      assertEquals(
        listOf(
          SmartListChipItem(id = "b", name = "Beta", count = 3),
          SmartListChipItem(id = "c", name = "Gamma", count = 0),
          SmartListChipItem(id = "a", name = "Alpha", count = 7),
        ),
        states.last().smartListChips,
      )
      assertEquals(listOf("b", "c", "a"), sortedArg.captured.map { it.id })
    }

  @Test
  fun `smart list chip counts wait for 200 ms of quiet after reminder changes`() =
    runTest {
      val reminders = MutableStateFlow<List<ReminderV2>>(emptyList())
      every { reminderV2Repository.observeByRemovedStatus(false) } returns reminders
      every { smartListRepository.observeAll() } returns
        MutableStateFlow(listOf(smartList("a", "Alpha")))
      viewModel = newViewModel(defaultDispatcher = StandardTestDispatcher(testScheduler))
      val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(mutableListOf()) }

      testScheduler.advanceTimeBy(199)
      coVerify(exactly = 0) { getSmartListRemindersUseCase.counts(any(), any()) }
      testScheduler.advanceTimeBy(1)
      testScheduler.runCurrent()
      coVerify(exactly = 1) { getSmartListRemindersUseCase.counts(any(), any()) }

      reminders.value = listOf(reminderV2("r1", null, 1L))
      testScheduler.advanceTimeBy(100)
      reminders.value = listOf(reminderV2("r1", null, 2L))
      testScheduler.advanceTimeBy(199)
      coVerify(exactly = 1) { getSmartListRemindersUseCase.counts(any(), any()) }
      testScheduler.advanceTimeBy(1)
      testScheduler.runCurrent()
      job.cancel()

      coVerify(exactly = 2) { getSmartListRemindersUseCase.counts(any(), any()) }
    }

  @Test
  fun `smart list chip counts are not recomputed when the today schedule emits a new snapshot`() =
    runTest {
      val schedule = MutableStateFlow(TodaySnapshot(emptyList(), NOW))
      every { observeTodayScheduleUseCase() } returns schedule
      every { smartListRepository.observeAll() } returns
        MutableStateFlow(listOf(smartList("a", "Alpha")))
      viewModel = newViewModel(defaultDispatcher = StandardTestDispatcher(testScheduler))
      val job = launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(mutableListOf()) }
      testScheduler.advanceUntilIdle()

      schedule.value = TodaySnapshot(listOf(overdueReminder("late")), NOW.plusMinutes(1))
      testScheduler.advanceUntilIdle()
      job.cancel()

      coVerify(exactly = 1) { getSmartListRemindersUseCase.counts(any(), any()) }
    }

  private fun newViewModel(defaultDispatcher: CoroutineDispatcher): ScheduleHomeViewModel {
    val dispatcherProvider = mockk<DispatcherProvider> {
      every { default() } returns defaultDispatcher
      every { io() } returns Dispatchers.Unconfined
      every { main() } returns Dispatchers.Unconfined
    }
    return ScheduleHomeViewModel(
      dispatcherProvider = dispatcherProvider,
      observeTodayScheduleUseCase = observeTodayScheduleUseCase,
      todayItemHomeEventMapper = todayItemHomeEventMapper,
      getTimeSectionsUseCase = getTimeSectionsUseCase,
      getGreetingTextUseCase = getGreetingTextUseCase,
      googleTasksAuthManager = googleTasksAuthManager,
      getNavigationItemsUseCase = getNavigationItemsUseCase,
      homePreferences = homePreferences,
      featureFlags = featureFlags,
      whatsNewManager = whatsNewManager,
      analyticsEventSender = analyticsEventSender,
      legalDocumentRepository = legalDocumentRepository,
      buildInfo = buildInfo,
      textProvider = textProvider,
      hasAnyUserContentUseCase = hasAnyUserContentUseCase,
      proTrialController = proTrialController,
      rescheduleRemindersUseCase = rescheduleRemindersUseCase,
      restoreReminderStatesUseCase = restoreReminderStatesUseCase,
      reminderV2Repository = reminderV2Repository,
      completeReminderUseCase = completeReminderUseCase,
      moveReminderToArchiveUseCase = moveReminderToArchiveUseCase,
      deleteReminderUseCase = deleteReminderUseCase,
      groupV2Repository = groupV2Repository,
      tagRepository = tagRepository,
      themeProvider = themeProvider,
      tagChipStateAdapter = tagChipStateAdapter,
      saveReminderUseCase = saveReminderUseCase,
      toggleTagAssignmentUseCase = toggleTagAssignmentUseCase,
      smartListRepository = smartListRepository,
      getSmartListRemindersUseCase = getSmartListRemindersUseCase,
      dateTimeManager = dateTimeManager,
      canCreateSmartListUseCase = canCreateSmartListUseCase,
    )
  }

  private fun stubSmartListMembers(smartListId: String, vararg reminderIds: String) {
    coEvery { getSmartListRemindersUseCase(smartListId, any()) } returns
      SmartListReminders(
        reminders = reminderIds.map { reminderV2(it, groupId = null, version = 1L) },
        count = reminderIds.size,
      )
  }

  private fun smartList(id: String, name: String, pinned: Boolean = false, sortOrder: Int = 0) =
    SmartList(id = id, name = name, pinned = pinned, sortOrder = sortOrder)

  private fun stubMixedSchedule(items: List<TodayItem>) {
    every { observeTodayScheduleUseCase() } returns flowOf(TodaySnapshot(items, NOW))
    coEvery { todayItemHomeEventMapper(any(), any()) } answers {
      firstArg<List<TodayItem>>().map { typedHomeEvent(it.id, it.eventType()) }
    }
    every { getTimeSectionsUseCase(any()) } answers {
      firstArg<List<HomeEvent>>().map { TimeSection(time = "t", event = it) }
    }
  }

  private fun TodayItem.eventType(): HomeEvent.EventType =
    when (this) {
      is TodayItem.Reminder -> HomeEvent.EventType.Reminder
      is TodayItem.Birthday -> HomeEvent.EventType.Birthday
      is TodayItem.CalendarEvent -> HomeEvent.EventType.CalendarEvent
      is TodayItem.Task -> HomeEvent.EventType.Task
    }

  private fun typedHomeEvent(id: String, type: HomeEvent.EventType) =
    HomeEvent(
      id = id,
      text = null,
      description = null,
      groupName = null,
      remaining = null,
      color = androidx.compose.ui.graphics.Color.Black,
      action = null,
      date = NOW.toLocalDate(),
      time = NOW.toLocalTime(),
      type = type,
    )

  private fun calendarItem(id: String, bucket: TodayBucket): TodayItem =
    mockk<TodayItem.CalendarEvent>(relaxed = true) {
      every { this@mockk.id } returns id
      every { this@mockk.bucket } returns bucket
      every { dateTime } returns NOW.toLocalDate().atStartOfDay()
    }

  private fun taskItem(id: String, bucket: TodayBucket): TodayItem =
    mockk<TodayItem.Task>(relaxed = true) {
      every { this@mockk.id } returns id
      every { this@mockk.bucket } returns bucket
      every { dateTime } returns NOW.toLocalDate().atStartOfDay()
    }

  companion object {
    private val NOW = LocalDateTime.of(2026, 7, 15, 12, 0)
  }
}
