package com.github.naz013.domain.reminder

import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.repeatsFromCompletion
import com.github.naz013.domain.reminder.v2.withRepairedDailyInterval
import com.github.naz013.domain.reminder.v2.withRepeatFromCompletion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecurrenceRuleRepeatFromCompletionTest {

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
  fun `a daily interval stored as a day count is read as that many days`() {
    val repaired = RecurrenceRule.Daily(repeatInterval = 3).withRepairedDailyInterval()

    assertEquals(RecurrenceRule.Daily(repeatInterval = 3 * 86_400_000L), repaired)
  }

  @Test
  fun `a daily interval of 999 is read as 999 days`() {
    val repaired = RecurrenceRule.Daily(repeatInterval = 999).withRepairedDailyInterval()

    assertEquals(RecurrenceRule.Daily(repeatInterval = 999 * 86_400_000L), repaired)
  }

  @Test
  fun `a daily interval of zero is left as it is`() {
    val rule = RecurrenceRule.Daily(repeatInterval = 0)

    assertEquals(rule, rule.withRepairedDailyInterval())
  }

  @Test
  fun `a daily interval of a second or more is left as it is`() {
    val rule = RecurrenceRule.Daily(repeatInterval = 1000)

    assertEquals(rule, rule.withRepairedDailyInterval())
  }

  @Test
  fun `withRepeatFromCompletion false clears a previously set flag`() {
    val rule = RecurrenceRule.Monthly(dayOfMonth = 5, repeatFromCompletion = true).withRepeatFromCompletion(false)

    assertFalse(rule.repeatsFromCompletion())
  }
}
