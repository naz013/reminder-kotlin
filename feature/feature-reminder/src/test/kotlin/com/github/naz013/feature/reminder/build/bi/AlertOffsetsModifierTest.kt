package com.github.naz013.feature.reminder.build.bi

import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.reminder.v2.NotificationSettingsOverride
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.reminder.v2.alertOffsets
import com.github.naz013.ui.notification.settings.Formatter
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.threeten.bp.LocalDateTime

class AlertOffsetsModifierTest {
  private val formatter = mockk<Formatter<List<Long>>>(relaxed = true)
  private val tenMinutes = 10 * DateTimeManager.MINUTE
  private val thirtyMinutes = 30 * DateTimeManager.MINUTE
  private val oneHour = DateTimeManager.HOUR

  @Test
  fun `free users can pick at most two pre-event alerts`() {
    assertEquals(2, AlertOffsetsModifier.maxAlerts(isPro = false))
  }

  @Test
  fun `pro users can pick at most five pre-event alerts`() {
    assertEquals(5, AlertOffsetsModifier.maxAlerts(isPro = true))
  }

  @Test
  fun `adding an alert under the limit stores it`() {
    val modifier = modifier(maxAlerts = 2)

    val added = modifier.add(tenMinutes)

    assertTrue(added)
    assertEquals(listOf(tenMinutes), modifier.getValue())
  }

  @Test
  fun `adding an alert at the limit is rejected and leaves the selection unchanged`() {
    val modifier = modifier(maxAlerts = 2)
    modifier.update(listOf(tenMinutes, thirtyMinutes))

    val added = modifier.add(oneHour)

    assertFalse(added)
    assertEquals(listOf(tenMinutes, thirtyMinutes), modifier.getValue())
  }

  @Test
  fun `adding an alert that is already selected is ignored`() {
    val modifier = modifier(maxAlerts = 5)
    modifier.update(listOf(tenMinutes))

    val added = modifier.add(tenMinutes)

    assertFalse(added)
    assertEquals(listOf(tenMinutes), modifier.getValue())
  }

  @Test
  fun `toggling an unselected alert selects it`() {
    val modifier = modifier(maxAlerts = 5)

    modifier.toggle(AlertOffsetsModifier.AT_TIME)

    assertEquals(listOf(AlertOffsetsModifier.AT_TIME), modifier.getValue())
  }

  @Test
  fun `toggling a selected alert deselects it`() {
    val modifier = modifier(maxAlerts = 5)
    modifier.update(listOf(tenMinutes, thirtyMinutes))

    modifier.toggle(tenMinutes)

    assertEquals(listOf(thirtyMinutes), modifier.getValue())
  }

  @Test
  fun `toggling an unselected alert at the limit does not select it`() {
    val modifier = modifier(maxAlerts = 2)
    modifier.update(listOf(tenMinutes, thirtyMinutes))

    modifier.toggle(oneHour)

    assertEquals(listOf(tenMinutes, thirtyMinutes), modifier.getValue())
  }

  @Test
  fun `update sorts alerts and removes duplicates and negative offsets`() {
    val modifier = modifier(maxAlerts = 5)

    modifier.update(listOf(thirtyMinutes, tenMinutes, thirtyMinutes, -1L))

    assertEquals(listOf(tenMinutes, thirtyMinutes), modifier.getValue())
  }

  @Test
  fun `update with an empty list clears the selection`() {
    val modifier = modifier(maxAlerts = 5)
    modifier.update(listOf(tenMinutes))

    modifier.update(emptyList())

    assertEquals(null, modifier.getValue())
  }

  @Test
  fun `putInto writes every selected alert to the reminder`() {
    val modifier = modifier(maxAlerts = 5)
    modifier.update(listOf(AlertOffsetsModifier.AT_TIME, tenMinutes))

    val reminder = modifier.putInto(reminder())

    assertEquals(listOf(AlertOffsetsModifier.AT_TIME, tenMinutes), reminder.notification.alertOffsets())
  }

  @Test
  fun `putInto keeps an existing value above the free limit`() {
    val modifier = modifier(maxAlerts = 2)
    val overCap = listOf(tenMinutes, thirtyMinutes, oneHour)
    modifier.update(overCap)

    val reminder = modifier.putInto(reminder())

    assertEquals(overCap, reminder.notification.alertOffsets())
  }

  @Test
  fun `an alert above the limit can be removed by toggling it off`() {
    val modifier = modifier(maxAlerts = 2)
    modifier.update(listOf(tenMinutes, thirtyMinutes, oneHour))

    modifier.toggle(oneHour)

    assertEquals(listOf(tenMinutes, thirtyMinutes), modifier.getValue())
  }

  @Test
  fun `an existing value above the limit blocks further additions until it drops below the limit`() {
    val modifier = modifier(maxAlerts = 2)
    modifier.update(listOf(tenMinutes, thirtyMinutes, oneHour))

    assertFalse(modifier.add(DateTimeManager.DAY))
    modifier.toggle(oneHour)
    modifier.toggle(thirtyMinutes)

    assertTrue(modifier.add(DateTimeManager.DAY))
  }

  @Test
  fun `trimToLimit keeps the earliest sorted alerts up to the limit`() {
    val modifier = modifier(maxAlerts = 2)
    modifier.update(listOf(oneHour, tenMinutes, thirtyMinutes))

    modifier.trimToLimit()

    assertEquals(listOf(tenMinutes, thirtyMinutes), modifier.getValue())
  }

  @Test
  fun `uiState flags the implied event time when several alerts are selected without it`() {
    val modifier = modifier(maxAlerts = 5)
    modifier.update(listOf(tenMinutes, thirtyMinutes))

    val state = modifier.uiState()

    assertTrue(state.isEventTimeImplied)
  }

  @Test
  fun `uiState does not flag the implied event time when at time is selected`() {
    val modifier = modifier(maxAlerts = 5)
    modifier.update(listOf(AlertOffsetsModifier.AT_TIME, tenMinutes))

    val state = modifier.uiState()

    assertFalse(state.isEventTimeImplied)
  }

  @Test
  fun `uiState reports no room to add once the limit is reached`() {
    val modifier = modifier(maxAlerts = 2)
    modifier.update(listOf(tenMinutes, thirtyMinutes))

    val state = modifier.uiState()

    assertFalse(state.canAdd)
    assertEquals(2, state.selectedCount)
  }

  @Test
  fun `uiState keeps a custom selected alert as a chip even when it is not a quick offset`() {
    val custom = 7 * DateTimeManager.MINUTE
    val modifier = modifier(maxAlerts = 5)
    modifier.update(listOf(custom))

    val state = modifier.uiState()

    val chip = state.chips.first { it.offset == custom }
    assertTrue(chip.isSelected)
    assertTrue(chip.isEnabled)
  }

  @Test
  fun `uiState disables unselected chips once the limit is reached`() {
    val modifier = modifier(maxAlerts = 2)
    modifier.update(listOf(tenMinutes, thirtyMinutes))

    val state = modifier.uiState()

    assertTrue(state.chips.filter { !it.isSelected }.none { it.isEnabled })
  }

  private fun modifier(maxAlerts: Int) = AlertOffsetsModifier(formatter, maxAlerts)

  private fun reminder() =
    ReminderV2(
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 1, 5, 9, 0)),
      notification = NotificationSettingsOverride(),
    )
}
