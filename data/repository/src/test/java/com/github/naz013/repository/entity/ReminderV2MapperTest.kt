package com.github.naz013.repository.entity

import com.github.naz013.domain.reminder.v2.CalendarExportSettings
import com.github.naz013.domain.reminder.v2.LocationSettings
import com.github.naz013.domain.reminder.v2.LockScreenVisibility
import com.github.naz013.domain.reminder.v2.NotificationSettingsOverride
import com.github.naz013.domain.reminder.v2.ReminderAction
import com.github.naz013.domain.reminder.v2.ReminderNotificationCategory
import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.SyncMetadata
import com.github.naz013.domain.reminder.v2.TaskExportSettings
import com.github.naz013.domain.sync.SyncState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.threeten.bp.LocalDateTime

class ReminderV2MapperTest {

  @Test
  fun `toEntity then toDomain round trips a plain one-time reminder`() {
    val reminder = ReminderV2(
      uuId = "id-1",
      summary = "Buy milk",
      groupId = null,
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
  }

  @Test
  fun `toEntity then toDomain round trips a fixed time zone`() {
    val reminder = ReminderV2(
      uuId = "id-zoned",
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None,
      timeZoneId = "Europe/Berlin"
    )

    val entity = reminder.toEntity()
    val roundTripped = entity.toDomain()

    assertEquals("Europe/Berlin", entity.timeZoneId)
    assertEquals(reminder, roundTripped)
  }

  @Test
  fun `toEntity then toDomain keeps a floating reminder floating`() {
    val reminder = ReminderV2(
      uuId = "id-floating",
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertNull(roundTripped.timeZoneId)
  }

  @Test
  fun `toEntity then toDomain round trips a pinned reminder`() {
    val reminder = ReminderV2(
      uuId = "id-pinned",
      summary = "Pinned reminder",
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None,
      isPinned = true
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
    assertEquals(true, roundTripped.isPinned)
  }

  @Test
  fun `toEntity then toDomain round trips an offline-only reminder`() {
    val reminder = ReminderV2(
      uuId = "id-offline-only",
      summary = "Offline only reminder",
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None,
      offlineOnly = true
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
    assertEquals(true, roundTripped.offlineOnly)
  }

  @Test
  fun `toEntity then toDomain round trips a critical reminder`() {
    val reminder = ReminderV2(
      uuId = "id-critical",
      summary = "Take medication",
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None,
      isCritical = true
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
    assertEquals(true, roundTripped.isCritical)
  }

  @Test
  fun `toEntity then toDomain round trips a monthly recurrence with a call action`() {
    val reminder = ReminderV2(
      uuId = "id-2",
      summary = "Pay rent",
      groupId = "group-1",
      recurrence = RecurrenceRule.Monthly(dayOfMonth = 5, repeatInterval = 1L, repeatLimit = -1),
      schedule = ReminderSchedule(
        startDateTime = LocalDateTime.of(2026, 8, 5, 10, 0),
        eventDateTime = LocalDateTime.of(2026, 8, 5, 10, 0)
      ),
      notification = NotificationSettingsOverride(priority = ReminderPriority.HIGH, vibrate = true),
      calendarExport = CalendarExportSettings(calendarId = 42L, duration = 3600L, allDay = false),
      taskExport = TaskExportSettings(taskListId = "list-1"),
      action = ReminderAction.Call(target = "+123456789"),
      sync = SyncMetadata(version = 3L, syncState = SyncState.Synced)
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
  }

  @Test
  fun `toEntity then toDomain round trips a daily recurrence with an until date`() {
    val reminder = ReminderV2(
      uuId = "id-4",
      summary = "Take vitamins",
      recurrence = RecurrenceRule.Daily(
        repeatInterval = 2 * 86_400_000L,
        until = LocalDateTime.of(2026, 12, 31, 0, 0)
      ),
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 8, 0)),
      action = ReminderAction.None
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
  }

  @Test
  fun `toDomain reads a stored daily interval of a few milliseconds as that many days`() {
    val reminder = ReminderV2(
      uuId = "id-legacy",
      recurrence = RecurrenceRule.Daily(repeatInterval = 3L),
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 8, 0))
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(RecurrenceRule.Daily(repeatInterval = 3 * 86_400_000L), roundTripped.recurrence)
  }

  @Test
  fun `toEntity then toDomain round trips a relative monthly recurrence`() {
    val reminder = ReminderV2(
      uuId = "id-5",
      summary = "Team meeting",
      recurrence = RecurrenceRule.RelativeMonthly(weekday = 2, ordinal = 2),
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 14, 10, 0)),
      action = ReminderAction.None
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
  }

  @Test
  fun `toEntity then toDomain round trips an alarm-style reminder with custom sound and vibration`() {
    val reminder = ReminderV2(
      uuId = "id-6",
      summary = "Take medication",
      recurrence = RecurrenceRule.Daily(repeatInterval = 86_400_000L),
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 8, 0)),
      notification = NotificationSettingsOverride(
        vibrate = true,
        vibrationPattern = listOf(0L, 200L, 100L, 200L),
        soundUri = "content://media/external/audio/media/42",
        category = ReminderNotificationCategory.ALARM,
        bypassDoNotDisturb = true,
        wakeScreen = true,
        lockScreenVisibility = LockScreenVisibility.PUBLIC
      ),
      action = ReminderAction.None
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
  }

  @Test
  fun `toEntity then toDomain round trips a location reminder without export settings`() {
    val reminder = ReminderV2(
      uuId = "id-3",
      summary = "Pick up parcel",
      recurrence = RecurrenceRule.LocationEnter,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 0, 0)),
      location = LocationSettings(isNotificationShown = true, isLocked = true),
      action = ReminderAction.None
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
    assertEquals(null, roundTripped.calendarExport)
    assertEquals(null, roundTripped.taskExport)
  }

  @Test
  fun `toEntity then toDomain round trips snoozeCount and lastShownAt`() {
    val reminder = ReminderV2(
      uuId = "id-7",
      summary = "Renew passport",
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None,
      snoozeCount = 3,
      lastShownAt = LocalDateTime.of(2026, 7, 22, 9, 5)
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
  }

  @Test
  fun `toEntity then toDomain round trips a null lastShownAt`() {
    val reminder = ReminderV2(
      uuId = "id-8",
      summary = "No notification shown yet",
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
    assertEquals(0L, roundTripped.snoozeCount)
    assertEquals(null, roundTripped.lastShownAt)
  }

  @Test
  fun `toEntity then toDomain round trips a weekly recurrence`() {
    val reminder = ReminderV2(
      uuId = "id-9",
      summary = "Standup",
      recurrence = RecurrenceRule.Weekly(weekdays = listOf(1, 3, 5)),
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 20, 9, 0)),
      action = ReminderAction.None
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
  }

  @Test
  fun `toDomain falls back to Once when a WEEKLY payload has no weekdays field`() {
    // Simulates a row written before app-proguard-rules kept RecurrenceRule's real field
    // names, so the persisted JSON keys ("a", "b", "c") no longer match "weekdays" etc.
    val entity = legacyEntity(recurrenceType = "WEEKLY", recurrencePayload = """{"a":[1,3,5],"b":1,"c":-1}""")

    val domain = entity.toDomain()

    assertEquals(RecurrenceRule.Once, domain.recurrence)
  }

  @Test
  fun `toDomain falls back to Once when the recurrence payload is malformed JSON`() {
    val entity = legacyEntity(recurrenceType = "MONTHLY", recurrencePayload = "not-json")

    val domain = entity.toDomain()

    assertEquals(RecurrenceRule.Once, domain.recurrence)
  }

  @Test
  fun `toEntity then toDomain round trips a reminder with an icon and tag color index`() {
    val reminder = ReminderV2(
      uuId = "id-tagged",
      summary = "Water plants",
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None,
      iconIndex = 3,
      colorIndex = 0
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
    assertEquals(3, roundTripped.iconIndex)
    assertEquals(0, roundTripped.colorIndex)
  }

  @Test
  fun `toEntity then toDomain keeps icon and tag color null when neither is set`() {
    val reminder = ReminderV2(
      uuId = "id-untagged",
      summary = "No tag",
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertNull(roundTripped.iconIndex)
    assertNull(roundTripped.colorIndex)
  }

  @Test
  fun `toEntity then toDomain round trips the start after reminder link`() {
    val reminder = ReminderV2(
      uuId = "id-waiting",
      summary = "Second step",
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None,
      isActive = false,
      startAfterReminderId = "id-first"
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
    assertEquals("id-first", roundTripped.startAfterReminderId)
  }

  @Test
  fun `toEntity then toDomain keeps start after reminder link null when not chained`() {
    val reminder = ReminderV2(
      uuId = "id-plain",
      summary = "Plain",
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None
    )

    assertNull(reminder.toEntity().toDomain().startAfterReminderId)
  }

  @Test
  fun `toEntity then toDomain round trips liveUpdateEnabled true`() {
    val reminder = ReminderV2(
      uuId = "id-live-update",
      summary = "Countdown",
      recurrence = RecurrenceRule.Countdown(after = 600_000L),
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None,
      liveUpdateEnabled = true
    )

    val entity = reminder.toEntity()
    val roundTripped = entity.toDomain()

    assertEquals(true, entity.liveUpdateEnabled)
    assertEquals(reminder, roundTripped)
    assertEquals(true, roundTripped.liveUpdateEnabled)
  }

  @Test
  fun `toEntity then toDomain defaults liveUpdateEnabled to false`() {
    val reminder = ReminderV2(
      uuId = "id-live-update-default",
      summary = "Plain",
      recurrence = RecurrenceRule.Countdown(after = 600_000L),
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
      action = ReminderAction.None
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(false, roundTripped.liveUpdateEnabled)
  }

  private fun legacyEntity(recurrenceType: String, recurrencePayload: String) = ReminderV2Entity(
    uuId = "id-legacy",
    recurrenceType = recurrenceType,
    recurrencePayload = recurrencePayload,
    schedule = ReminderScheduleColumns(startDateTime = 0L),
    notification = NotificationSettingsOverrideColumns(),
    calendarExport = null,
    taskExport = null,
    location = null,
    actionType = "NONE",
    syncState = SyncState.Synced.name
  )
}
