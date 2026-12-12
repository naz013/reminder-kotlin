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

/** Covers `repeatFromCompletion` inside the recurrence payload of [ReminderV2Json] through [DataConverterImpl]. */
class ReminderV2RepeatFromCompletionJsonTest {

  private val gson = Gson()

  @Test
  fun `round trips repeatFromCompletion on a daily rule through the backup JSON`() {
    val reminder = reminder(RecurrenceRule.Daily(repeatInterval = 3 * DAY, repeatFromCompletion = true))

    val result = roundTrip(reminder)

    assertEquals(RecurrenceRule.Daily(repeatInterval = 3 * DAY, repeatFromCompletion = true), result.recurrence)
  }

  @Test
  fun `round trips repeatFromCompletion on a weekly rule through the backup JSON`() {
    val weekly = RecurrenceRule.Weekly(
      weekdays = listOf(0, 1, 0, 0, 1, 0, 0),
      repeatInterval = 2,
      repeatFromCompletion = true,
    )

    val result = roundTrip(reminder(weekly))

    assertEquals(weekly, result.recurrence)
  }

  @Test
  fun `round trips repeatFromCompletion on a yearly rule through the backup JSON`() {
    val yearly = RecurrenceRule.Yearly(dayOfMonth = 5, monthOfYear = 8, repeatFromCompletion = true)

    val result = roundTrip(reminder(yearly))

    assertEquals(yearly, result.recurrence)
  }

  @Test
  fun `writes repeatFromCompletion under its wire field name inside the recurrence payload`() {
    val json = reminder(RecurrenceRule.Monthly(dayOfMonth = 5, repeatFromCompletion = true)).toJsonViaConverter()

    val payload = gson.fromJson(json.recurrencePayload, JsonObject::class.java)

    assertTrue(payload.get("repeatFromCompletion").asBoolean)
  }

  @Test
  fun `reads an old backup payload without repeatFromCompletion as false`() {
    val wire = gson.toJsonTree(reminder(RecurrenceRule.Monthly(dayOfMonth = 5, repeatFromCompletion = true)).toJsonViaConverter())
      .asJsonObject
    val legacyPayload = gson.fromJson(wire.get("recurrencePayload").asString, JsonObject::class.java)
      .apply { remove("repeatFromCompletion") }
    wire.addProperty("recurrencePayload", gson.toJson(legacyPayload))

    val result = gson.fromJson(wire, ReminderV2Json::class.java).toDomainViaConverter()

    assertFalse((result.recurrence as RecurrenceRule.Monthly).repeatFromCompletion)
  }

  @Test
  fun `keeps a scheduled-date rule as not repeating from completion after a round trip`() {
    val result = roundTrip(reminder(RecurrenceRule.Daily(repeatInterval = DAY)))

    assertFalse(result.recurrence.let { it is RecurrenceRule.Daily && it.repeatFromCompletion })
  }

  @Test
  fun `reads a backed up daily interval stored as a day count as that many days`() {
    val result = roundTrip(reminder(RecurrenceRule.Daily(repeatInterval = 3)))

    assertEquals(RecurrenceRule.Daily(repeatInterval = 3 * DAY), result.recurrence)
  }

  private fun roundTrip(reminder: ReminderV2): ReminderV2 {
    val json = gson.toJson(reminder.toJsonViaConverter())
    return gson.fromJson(json, ReminderV2Json::class.java).toDomainViaConverter()
  }

  private fun reminder(recurrence: RecurrenceRule) = ReminderV2(
    uuId = "repeat-from-completion-id",
    summary = "Water plants",
    recurrence = recurrence,
    schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
    action = ReminderAction.None,
  )

  private fun ReminderV2.toJsonViaConverter(): ReminderV2Json {
    val method = Class.forName("com.github.naz013.files.DataConverterImplKt")
      .getDeclaredMethod("toJson", ReminderV2::class.java)
    method.isAccessible = true
    return method.invoke(null, this) as ReminderV2Json
  }

  private fun ReminderV2Json.toDomainViaConverter(): ReminderV2 = toDomain() as ReminderV2

  private companion object {
    const val DAY = 24 * 60 * 60 * 1000L
  }
}
