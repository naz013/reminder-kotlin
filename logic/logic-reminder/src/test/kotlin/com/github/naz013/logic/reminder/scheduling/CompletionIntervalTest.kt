package com.github.naz013.logic.reminder.scheduling

import com.github.naz013.domain.reminder.v2.RecurrenceRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.threeten.bp.LocalDateTime

class CompletionIntervalTest {

  private val monday = LocalDateTime.of(2025, 1, 6, 10, 0)

  @Test
  fun `daily interval below one second has no usable interval`() {
    assertNull(RecurrenceRule.Daily(repeatInterval = 999L, repeatFromCompletion = true).oneIntervalAfter(monday))
    assertNull(RecurrenceRule.Daily(repeatInterval = 0L, repeatFromCompletion = true).oneIntervalAfter(monday))
  }

  @Test
  fun `daily interval of one second adds exactly one second`() {
    val result = RecurrenceRule.Daily(repeatInterval = 1000L).oneIntervalAfter(monday)

    assertEquals(LocalDateTime.of(2025, 1, 6, 10, 0, 1), result)
  }

  @Test
  fun `single weekday moves to that weekday after the interval in weeks`() {
    val rule = RecurrenceRule.Weekly(weekdays = listOf(0, 1, 0, 0, 0, 0, 0), repeatInterval = 2)

    assertEquals(LocalDateTime.of(2025, 1, 20, 10, 0), rule.oneIntervalAfter(monday))
  }

  @Test
  fun `several weekdays land on the first selected day after the skipped weeks`() {
    val rule = RecurrenceRule.Weekly(weekdays = listOf(0, 1, 0, 0, 1, 0, 0), repeatInterval = 2)

    assertEquals(LocalDateTime.of(2025, 1, 16, 10, 0), rule.oneIntervalAfter(monday))
  }

  @Test
  fun `monthly interval adds whole months`() {
    val rule = RecurrenceRule.Monthly(dayOfMonth = 6, repeatInterval = 3)

    assertEquals(LocalDateTime.of(2025, 4, 6, 10, 0), rule.oneIntervalAfter(monday))
  }

  @Test
  fun `yearly interval adds whole years`() {
    val rule = RecurrenceRule.Yearly(dayOfMonth = 6, monthOfYear = 1, repeatInterval = 2)

    assertEquals(LocalDateTime.of(2027, 1, 6, 10, 0), rule.oneIntervalAfter(monday))
  }

  @Test
  fun `one-time rule has no completion interval`() {
    assertNull(RecurrenceRule.Once.oneIntervalAfter(monday))
  }
}
