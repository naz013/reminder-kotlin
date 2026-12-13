package com.github.naz013.feature.reminder

import com.github.naz013.common.PackageManagerWrapper
import com.github.naz013.common.TextProvider
import com.github.naz013.common.contacts.ContactsReader
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.reminder.v2.NotificationSettingsOverride
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.feature.reminder.build.formatter.datetime.AlertDurationFormatter
import com.github.naz013.icalendar.ICalendarApi
import com.github.naz013.logic.reminder.ReminderPreferences
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.datetime.ModelDateTimeFormatter
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDateTime
import java.util.Locale

class UiReminderCommonAdapterDueTest {
  private lateinit var textProvider: TextProvider
  private lateinit var adapter: UiReminderCommonAdapter

  private val tenMinutes = 10 * DateTimeManager.MINUTE
  private val oneHour = DateTimeManager.HOUR

  @Before
  fun setUp() {
    textProvider = mockk(relaxed = true)
    every { textProvider.getText(R.string.alert_at_time) } returns "At time"
    adapter = UiReminderCommonAdapter(
      textProvider = textProvider,
      dateTimeManager = mockk(relaxed = true),
      contactsReader = mockk<ContactsReader>(relaxed = true),
      packageManagerWrapper = mockk<PackageManagerWrapper>(relaxed = true),
      iCalendarApi = mockk<ICalendarApi>(relaxed = true),
      reminderPreferences = mockk<ReminderPreferences>(relaxed = true),
      modelDateTimeFormatter = mockk<ModelDateTimeFormatter>(relaxed = true),
      alertDurationFormatter = AlertDurationFormatter(
        renderUnit = { _, count, unit -> "$count ${unit.name.lowercase()}" },
        locale = { Locale.US },
      ),
    )
  }

  @Test
  fun `due preview lists each pre-event alert on its own line`() {
    val reminder = reminder(offsets = listOf(0L, tenMinutes, oneHour))

    val due = adapter.getDueV2(reminder)

    assertEquals("At time\n10 minute\n1 hour", due.before)
  }

  @Test
  fun `due preview shows a single legacy pre-event alert`() {
    val reminder = reminder(offsets = null, legacyRemindBefore = tenMinutes)

    val due = adapter.getDueV2(reminder)

    assertEquals("10 minute", due.before)
  }

  @Test
  fun `due preview shows nothing when the reminder has no pre-event alerts`() {
    val reminder = reminder(offsets = emptyList())

    val due = adapter.getDueV2(reminder)

    assertNull(due.before)
  }

  private fun reminder(offsets: List<Long>?, legacyRemindBefore: Long? = null) =
    ReminderV2(
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(
        startDateTime = LocalDateTime.of(2026, 1, 5, 9, 0),
        eventDateTime = null,
      ),
      notification = NotificationSettingsOverride(
        remindBefore = legacyRemindBefore,
        remindBeforeList = offsets,
      ),
    )
}
