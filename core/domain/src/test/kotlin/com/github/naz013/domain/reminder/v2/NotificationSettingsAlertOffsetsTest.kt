package com.github.naz013.domain.reminder.v2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationSettingsAlertOffsetsTest {

  @Test
  fun `normalize sorts offsets ascending`() {
    val result = normalizeAlertOffsets(listOf(900L, 300L, 600L))

    assertEquals(listOf(300L, 600L, 900L), result)
  }

  @Test
  fun `normalize removes duplicate offsets`() {
    val result = normalizeAlertOffsets(listOf(300L, 900L, 300L, 900L))

    assertEquals(listOf(300L, 900L), result)
  }

  @Test
  fun `normalize keeps zero as the event time alert next to earlier alerts`() {
    val result = normalizeAlertOffsets(listOf(300L, 0L))

    assertEquals(listOf(0L, 300L), result)
  }

  @Test
  fun `normalize returns empty list when only zero is given`() {
    val result = normalizeAlertOffsets(listOf(0L))

    assertEquals(emptyList<Long>(), result)
  }

  @Test
  fun `alert offsets read a legacy single remindBefore as one alert`() {
    val override = NotificationSettingsOverride(remindBefore = 300L)

    assertEquals(listOf(300L), override.alertOffsets())
  }

  @Test
  fun `alert offsets read legacy remindBefore zero as an explicit empty list`() {
    val override = NotificationSettingsOverride(remindBefore = 0L)

    assertEquals(emptyList<Long>(), override.alertOffsets())
  }

  @Test
  fun `alert offsets are null when neither field is set`() {
    val override = NotificationSettingsOverride()

    assertNull(override.alertOffsets())
  }

  @Test
  fun `alert offsets prefer remindBeforeList over remindBefore when both are set`() {
    val override = NotificationSettingsOverride(remindBefore = 3_000L, remindBeforeList = listOf(600L, 300L))

    assertEquals(listOf(300L, 600L), override.alertOffsets())
  }

  @Test
  fun `withAlertOffsets null clears both fields`() {
    val result = NotificationSettingsOverride(remindBefore = 300L, remindBeforeList = listOf(300L))
      .withAlertOffsets(null)

    assertNull(result.remindBefore)
    assertNull(result.remindBeforeList)
  }

  @Test
  fun `withAlertOffsets empty list stores zero remindBefore and no list`() {
    val result = NotificationSettingsOverride().withAlertOffsets(emptyList())

    assertEquals(0L, result.remindBefore)
    assertNull(result.remindBeforeList)
  }

  @Test
  fun `withAlertOffsets sorts input and sets remindBefore to the largest offset`() {
    val result = NotificationSettingsOverride().withAlertOffsets(listOf(900L, 300L, 600L))

    assertEquals(listOf(300L, 600L, 900L), result.remindBeforeList)
    assertEquals(900L, result.remindBefore)
  }

  @Test
  fun `resolve maps a legacy remindBefore to a single alert`() {
    val result = NotificationSettingsOverride(remindBefore = 300L)
      .resolve(group = null, defaults = NotificationSettings())

    assertEquals(listOf(300L), result.remindBeforeList)
    assertEquals(300L, result.remindBefore)
  }

  @Test
  fun `resolve treats legacy remindBefore zero as explicit no alert over the group`() {
    val group = NotificationSettingsOverride(remindBeforeList = listOf(600L))

    val result = NotificationSettingsOverride(remindBefore = 0L)
      .resolve(group = group, defaults = NotificationSettings())

    assertEquals(emptyList<Long>(), result.remindBeforeList)
    assertEquals(0L, result.remindBefore)
  }

  @Test
  fun `resolve inherits the group alert list when the reminder sets none`() {
    val group = NotificationSettingsOverride(remindBeforeList = listOf(300L, 600L))

    val result = NotificationSettingsOverride()
      .resolve(group = group, defaults = NotificationSettings(remindBeforeList = listOf(60L)))

    assertEquals(listOf(300L, 600L), result.remindBeforeList)
    assertEquals(600L, result.remindBefore)
  }

  @Test
  fun `resolve uses an explicit empty reminder list over a group list`() {
    val group = NotificationSettingsOverride(remindBeforeList = listOf(300L, 600L))
    val reminder = NotificationSettingsOverride().withAlertOffsets(emptyList())

    val result = reminder.resolve(group = group, defaults = NotificationSettings(remindBeforeList = listOf(60L)))

    assertEquals(emptyList<Long>(), result.remindBeforeList)
    assertEquals(0L, result.remindBefore)
  }

  @Test
  fun `resolve falls back to the group legacy remindBefore when reminder sets none`() {
    val group = NotificationSettingsOverride(remindBefore = 900L)

    val result = NotificationSettingsOverride()
      .resolve(group = group, defaults = NotificationSettings(remindBeforeList = listOf(60L)))

    assertEquals(listOf(900L), result.remindBeforeList)
    assertEquals(900L, result.remindBefore)
  }

  @Test
  fun `resolve falls back to global defaults when reminder and group set no alerts`() {
    val defaults = NotificationSettings(remindBefore = 600L, remindBeforeList = listOf(300L, 600L))

    val result = NotificationSettingsOverride().resolve(group = NotificationSettingsOverride(), defaults = defaults)

    assertEquals(listOf(300L, 600L), result.remindBeforeList)
    assertEquals(600L, result.remindBefore)
  }

  @Test
  fun `resolve takes the reminder list over the reminder legacy field at the same level`() {
    val reminder = NotificationSettingsOverride(remindBefore = 3_000L, remindBeforeList = listOf(300L, 600L))

    val result = reminder.resolve(group = null, defaults = NotificationSettings())

    assertEquals(listOf(300L, 600L), result.remindBeforeList)
    assertEquals(600L, result.remindBefore)
  }
}
