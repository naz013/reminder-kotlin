package com.github.naz013.repository.entity

import com.github.naz013.domain.reminder.v2.GroupV2
import com.github.naz013.domain.reminder.v2.NotificationSettingsOverride
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderAction
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.threeten.bp.LocalDateTime

class AlertOffsetsMapperTest {

  @Test
  fun `reminder round trips a multi-alert override through the Room mapper`() {
    val reminder = reminderWith(
      NotificationSettingsOverride(remindBefore = 900L, remindBeforeList = listOf(300L, 900L))
    )

    val roundTripped = reminder.toEntity().toDomain()

    assertEquals(reminder, roundTripped)
  }

  @Test
  fun `group round trips a multi-alert override through the Room mapper`() {
    val group = groupWith(
      NotificationSettingsOverride(remindBefore = 900L, remindBeforeList = listOf(300L, 900L))
    )

    val roundTripped = group.toEntity().toDomain()

    assertEquals(group, roundTripped)
  }

  @Test
  fun `group round trips an explicit no-alert override through the Room mapper`() {
    val group = groupWith(NotificationSettingsOverride(remindBefore = 0L))

    val roundTripped = group.toEntity().toDomain()

    assertEquals(group, roundTripped)
    assertEquals(0L, roundTripped.notification.remindBefore)
    assertNull(roundTripped.notification.remindBeforeList)
  }

  @Test
  fun `column mapper keeps the legacy single remindBefore with no list`() {
    val override = NotificationSettingsOverride(remindBefore = 300L)

    val roundTripped = override.toColumns().toDomain()

    assertEquals(override, roundTripped)
    assertNull(roundTripped.remindBeforeList)
  }

  private fun reminderWith(notification: NotificationSettingsOverride) = ReminderV2(
    uuId = "alert-reminder",
    summary = "Dentist",
    recurrence = RecurrenceRule.Once,
    schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
    notification = notification,
    action = ReminderAction.None
  )

  private fun groupWith(notification: NotificationSettingsOverride) = GroupV2(
    uuId = "alert-group",
    title = "Health",
    color = 2,
    isDefault = false,
    notification = notification,
    createdAt = LocalDateTime.of(2026, 2, 14, 12, 30),
    version = 1L
  )
}
