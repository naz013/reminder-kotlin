package com.github.naz013.domain.reminder

import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.repeatsFromCompletion
import com.github.naz013.domain.reminder.v2.supportsRepeatFromCompletion
import com.github.naz013.domain.reminder.v2.withRepeatFromCompletion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecurrenceRuleRepeatFromCompletionTest {

  @Test
  fun `calendar and interval rules support repeat from completion`() {
    assertTrue(RecurrenceRule.Daily().supportsRepeatFromCompletion())
    assertTrue(RecurrenceRule.Weekly(listOf(0, 1, 0, 0, 0, 0, 0)).supportsRepeatFromCompletion())
    assertTrue(RecurrenceRule.Monthly(dayOfMonth = 5).supportsRepeatFromCompletion())
    assertTrue(RecurrenceRule.Yearly(dayOfMonth = 5, monthOfYear = 1).supportsRepeatFromCompletion())
  }

  @Test
  fun `one-time, countdown and location rules do not support repeat from completion`() {
    assertFalse(RecurrenceRule.Once.supportsRepeatFromCompletion())
    assertFalse(RecurrenceRule.Countdown(after = 60_000L).supportsRepeatFromCompletion())
    assertFalse(RecurrenceRule.LocationEnter.supportsRepeatFromCompletion())
    assertFalse(RecurrenceRule.LocationExit.supportsRepeatFromCompletion())
  }

  @Test
  fun `withRepeatFromCompletion sets the flag on a supported rule`() {
    val rule = RecurrenceRule.Daily().withRepeatFromCompletion(true)

    assertTrue(rule.repeatsFromCompletion())
    assertEquals(RecurrenceRule.Daily(repeatFromCompletion = true), rule)
  }

  @Test
  fun `withRepeatFromCompletion leaves an unsupported rule unchanged`() {
    assertEquals(RecurrenceRule.Once, RecurrenceRule.Once.withRepeatFromCompletion(true))
    assertFalse(RecurrenceRule.Once.withRepeatFromCompletion(true).repeatsFromCompletion())
  }

  @Test
  fun `withRepeatFromCompletion false clears a previously set flag`() {
    val rule = RecurrenceRule.Monthly(dayOfMonth = 5, repeatFromCompletion = true).withRepeatFromCompletion(false)

    assertFalse(rule.repeatsFromCompletion())
  }
}
