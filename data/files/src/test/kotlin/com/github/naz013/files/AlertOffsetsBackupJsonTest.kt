package com.github.naz013.files

import com.github.naz013.domain.reminder.v2.GroupV2
import com.github.naz013.domain.reminder.v2.NotificationSettingsOverride
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderAction
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.files.model.GroupV2Json
import com.github.naz013.files.model.ReminderV2Json
import com.google.gson.Gson
import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.threeten.bp.LocalDateTime

/** Covers the `remindBeforeList` wire field on the notification override through [DataConverterImpl]. */
class AlertOffsetsBackupJsonTest {

  private val gson = Gson()

  @Test
  fun `round trips a reminder alert list through the backup JSON`() {
    val reminder = reminder(NotificationSettingsOverride(remindBefore = 900L, remindBeforeList = listOf(300L, 900L)))

    val json = gson.toJson(reminder.toReminderJson())
    val result = gson.fromJson(json, ReminderV2Json::class.java).toDomainViaConverter()

    assertEquals(listOf(300L, 900L), result.notification.remindBeforeList)
    assertEquals(900L, result.notification.remindBefore)
  }

  @Test
  fun `round trips a group alert list through the backup JSON`() {
    val group = group(NotificationSettingsOverride(remindBefore = 900L, remindBeforeList = listOf(300L, 900L)))

    val json = gson.toJson(group.toGroupJson())
    val result = gson.fromJson(json, GroupV2Json::class.java).toDomainViaConverter()

    assertEquals(listOf(300L, 900L), result.notification.remindBeforeList)
    assertEquals(900L, result.notification.remindBefore)
  }

  @Test
  fun `writes the alert list under its wire field name`() {
    val json = gson.toJson(
      reminder(NotificationSettingsOverride(remindBefore = 900L, remindBeforeList = listOf(300L, 900L))).toReminderJson()
    )

    val notification = gson.fromJson(json, JsonObject::class.java).getAsJsonObject("notification")

    assertEquals(2, notification.getAsJsonArray("remindBeforeList").size())
  }

  @Test
  fun `reads an old reminder backup without the alert list using the legacy remindBefore`() {
    val legacyJson = gson.toJsonTree(
      reminder(NotificationSettingsOverride(remindBefore = 300L)).toReminderJson()
    ).asJsonObject
    legacyJson.getAsJsonObject("notification").remove("remindBeforeList")

    val result = gson.fromJson(legacyJson, ReminderV2Json::class.java).toDomainViaConverter()

    assertNull(result.notification.remindBeforeList)
    assertEquals(300L, result.notification.remindBefore)
  }

  @Test
  fun `reads an old group backup without the alert list using the legacy remindBefore`() {
    val legacyJson = gson.toJsonTree(
      group(NotificationSettingsOverride(remindBefore = 600L)).toGroupJson()
    ).asJsonObject
    legacyJson.getAsJsonObject("notification").remove("remindBeforeList")

    val result = gson.fromJson(legacyJson, GroupV2Json::class.java).toDomainViaConverter()

    assertNull(result.notification.remindBeforeList)
    assertEquals(600L, result.notification.remindBefore)
  }

  private fun reminder(notification: NotificationSettingsOverride) = ReminderV2(
    uuId = "backup-reminder",
    summary = "Dentist",
    recurrence = RecurrenceRule.Once,
    schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
    notification = notification,
    action = ReminderAction.None
  )

  private fun group(notification: NotificationSettingsOverride) = GroupV2(
    uuId = "backup-group",
    title = "Health",
    color = 2,
    notification = notification,
    createdAt = LocalDateTime.of(2026, 2, 14, 12, 30),
    version = 1L
  )

  private fun ReminderV2.toReminderJson(): ReminderV2Json = invokeConverter("toJson", ReminderV2::class.java, this)

  private fun GroupV2.toGroupJson(): GroupV2Json = invokeConverter("toJson", GroupV2::class.java, this)

  private fun ReminderV2Json.toDomainViaConverter(): ReminderV2 = toDomain() as ReminderV2

  private fun GroupV2Json.toDomainViaConverter(): GroupV2 = toDomain() as GroupV2

  private fun <T> invokeConverter(name: String, paramType: Class<*>, receiver: Any): T {
    val method = Class.forName("com.github.naz013.files.DataConverterImplKt")
      .getDeclaredMethod(name, paramType)
    method.isAccessible = true
    @Suppress("UNCHECKED_CAST")
    return method.invoke(null, receiver) as T
  }
}
