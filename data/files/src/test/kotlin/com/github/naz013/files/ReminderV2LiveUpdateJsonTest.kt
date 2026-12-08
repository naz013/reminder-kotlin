package com.github.naz013.files

import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderAction
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.files.model.ReminderV2Json
import com.google.gson.Gson
import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.threeten.bp.LocalDateTime

/** Covers the `liveUpdateEnabled` wire field on [ReminderV2Json] through [DataConverterImpl]. */
class ReminderV2LiveUpdateJsonTest {

  private val gson = Gson()

  @Test
  fun `round trips liveUpdateEnabled true through the backup JSON`() {
    val reminder = reminder(liveUpdateEnabled = true)

    val json = gson.toJson(reminder.toJsonViaConverter())
    val result = gson.fromJson(json, ReminderV2Json::class.java).toDomainViaConverter()

    assertTrue(result.liveUpdateEnabled)
  }

  @Test
  fun `writes liveUpdateEnabled under its wire field name`() {
    val json = gson.toJson(reminder(liveUpdateEnabled = true).toJsonViaConverter())

    val wire = gson.fromJson(json, JsonObject::class.java)

    assertTrue(wire.get("liveUpdateEnabled").asBoolean)
  }

  @Test
  fun `round trips liveUpdateEnabled false through the backup JSON`() {
    val reminder = reminder(liveUpdateEnabled = false)

    val json = gson.toJson(reminder.toJsonViaConverter())
    val result = gson.fromJson(json, ReminderV2Json::class.java).toDomainViaConverter()

    assertFalse(result.liveUpdateEnabled)
  }

  @Test
  fun `reads an old backup JSON without liveUpdateEnabled as false`() {
    val legacyJson = gson.toJsonTree(reminder(liveUpdateEnabled = true).toJsonViaConverter())
      .asJsonObject
      .apply { remove("liveUpdateEnabled") }

    val result = gson.fromJson(legacyJson, ReminderV2Json::class.java).toDomainViaConverter()

    assertFalse(result.liveUpdateEnabled)
    assertEquals("countdown-id", result.uuId)
  }

  private fun reminder(liveUpdateEnabled: Boolean) = ReminderV2(
    uuId = "countdown-id",
    summary = "Boil eggs",
    recurrence = RecurrenceRule.Countdown(after = 300_000L),
    schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
    action = ReminderAction.None,
    liveUpdateEnabled = liveUpdateEnabled,
  )

  private fun ReminderV2.toJsonViaConverter(): ReminderV2Json {
    val method = Class.forName("com.github.naz013.files.DataConverterImplKt")
      .getDeclaredMethod("toJson", ReminderV2::class.java)
    method.isAccessible = true
    return method.invoke(null, this) as ReminderV2Json
  }

  private fun ReminderV2Json.toDomainViaConverter(): ReminderV2 = toDomain() as ReminderV2
}
