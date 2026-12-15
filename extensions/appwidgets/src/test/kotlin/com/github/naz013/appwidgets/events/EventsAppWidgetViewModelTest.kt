package com.github.naz013.appwidgets.events

import com.github.naz013.appwidgets.AppWidgetPreferences
import com.github.naz013.appwidgets.birthdays.UiBirthdayWidgetList
import com.github.naz013.appwidgets.birthdays.UiBirthdayWidgetListAdapter
import com.github.naz013.appwidgets.events.data.UiReminderWidgetList
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.Birthday
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.logic.reminder.smartlist.GetSmartListRemindersUseCase
import com.github.naz013.logic.reminder.smartlist.SmartListReminders
import com.github.naz013.repository.BirthdayRepository
import com.github.naz013.repository.ReminderV2Repository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDateTime

class EventsAppWidgetViewModelTest {

  private val now = LocalDateTime.of(2026, 12, 15, 9, 0)
  private val prefsProvider = mockk<EventsWidgetPrefsProvider>(relaxed = true)
  private val dateTimeManager = mockk<DateTimeManager>()
  private val reminderV2Repository = mockk<ReminderV2Repository>()
  private val birthdayRepository = mockk<BirthdayRepository>()
  private val reminderAdapter = mockk<UiReminderWidgetListAdapter>()
  private val birthdayAdapter = mockk<UiBirthdayWidgetListAdapter>()
  private val appWidgetPreferences = mockk<AppWidgetPreferences>(relaxed = true)
  private val getSmartListRemindersUseCase = mockk<GetSmartListRemindersUseCase>()

  private val viewModel = EventsAppWidgetViewModel(
    prefsProvider = prefsProvider,
    dateTimeManager = dateTimeManager,
    reminderV2Repository = reminderV2Repository,
    birthdayRepository = birthdayRepository,
    uiReminderWidgetListAdapter = reminderAdapter,
    uiBirthdayWidgetListAdapter = birthdayAdapter,
    appWidgetPreferences = appWidgetPreferences,
    getSmartListRemindersUseCase = getSmartListRemindersUseCase
  )

  @Before
  fun setUp() {
    every { prefsProvider.widgetId } returns 7
    every { prefsProvider.getBackground() } returns 0
    every { prefsProvider.getTextSize() } returns 14f
    every { prefsProvider.getSmartListId() } returns null
    every { dateTimeManager.getCurrentDateTime() } returns now
    every { appWidgetPreferences.isBirthdayInWidgetEnabled } returns false
    coEvery { reminderV2Repository.getAll(active = true, removed = false) } returns emptyList()
    coEvery { birthdayRepository.getByDayMonth(any(), any()) } returns emptyList()
  }

  private fun reminder(id: String) = ReminderV2(
    uuId = id,
    summary = "Reminder $id",
    schedule = ReminderSchedule(startDateTime = now)
  )

  private fun stubReminderRow(id: String, millis: Long) {
    every { reminderAdapter.createV2(match { it.uuId == id }) } returns UiReminderWidgetList(
      uuId = id,
      text = "Reminder $id",
      millis = millis
    )
  }

  @Test
  fun `selected smart list shows its reminders in the order the use case returns them`() = runTest {
    every { prefsProvider.getSmartListId() } returns "list-1"
    coEvery { getSmartListRemindersUseCase("list-1", now) } returns SmartListReminders(
      reminders = listOf(reminder("later"), reminder("sooner")),
      count = 2
    )
    stubReminderRow("later", millis = 9_000L)
    stubReminderRow("sooner", millis = 1_000L)

    val items = viewModel.getState().items

    assertEquals(listOf("later", "sooner"), items.map { it.uuId })
  }

  @Test
  fun `selected smart list leaves out birthdays even when birthdays are enabled`() = runTest {
    every { appWidgetPreferences.isBirthdayInWidgetEnabled } returns true
    every { prefsProvider.getSmartListId() } returns "list-1"
    coEvery { getSmartListRemindersUseCase("list-1", now) } returns SmartListReminders(
      reminders = listOf(reminder("a")),
      count = 1
    )
    stubReminderRow("a", millis = 1_000L)

    val items = viewModel.getState().items

    assertEquals(listOf("a"), items.map { it.uuId })
    coVerify(exactly = 0) { birthdayRepository.getByDayMonth(any(), any()) }
    coVerify(exactly = 0) { reminderV2Repository.getAll(active = true, removed = false) }
  }

  @Test
  fun `missing smart list falls back to the default list including birthdays`() = runTest {
    every { appWidgetPreferences.isBirthdayInWidgetEnabled } returns true
    every { prefsProvider.getSmartListId() } returns "deleted-list"
    coEvery { getSmartListRemindersUseCase("deleted-list", now) } returns null
    coEvery { reminderV2Repository.getAll(active = true, removed = false) } returns
      listOf(reminder("a"))
    coEvery { birthdayRepository.getByDayMonth(15, 11) } returns listOf(Birthday(name = "Bob", syncState = SyncState.Synced))
    stubReminderRow("a", millis = 5_000L)
    every { birthdayAdapter.convert(any()) } returns UiBirthdayWidgetList(
      uuId = "bob",
      name = "Bob",
      millis = 1_000L
    )

    val items = viewModel.getState().items

    assertEquals(listOf("bob", "a"), items.map { it.uuId })
    coVerify(exactly = 1) { birthdayRepository.getByDayMonth(15, 11) }
  }

  @Test
  fun `no smart list selected uses the default list sorted by date and skips the smart list use case`() = runTest {
    coEvery { reminderV2Repository.getAll(active = true, removed = false) } returns
      listOf(reminder("a"), reminder("b"))
    stubReminderRow("a", millis = 2_000L)
    stubReminderRow("b", millis = 1_000L)

    val items = viewModel.getState().items

    assertEquals(listOf("b", "a"), items.map { it.uuId })
    coVerify(exactly = 0) { getSmartListRemindersUseCase(any<String>(), any<LocalDateTime>()) }
  }
}
