package com.github.naz013.domain.reminder

import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.google.gson.Gson
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecurrenceRuleGsonTest {

  private val gson = Gson()

  @Test
  fun `payloads written before repeatFromCompletion read it as false`() {
    // Daily and Yearly cover both Gson construction paths: with and without a no-arg constructor.
    val daily = gson.fromJson("""{"repeatInterval":86400000,"repeatLimit":-1}""", RecurrenceRule.Daily::class.java)
    val weekly = gson.fromJson("""{"weekdays":[0,1,0,0,0,0,0]}""", RecurrenceRule.Weekly::class.java)
    val monthly = gson.fromJson("""{"dayOfMonth":5}""", RecurrenceRule.Monthly::class.java)
    val yearly = gson.fromJson("""{"dayOfMonth":5,"monthOfYear":1}""", RecurrenceRule.Yearly::class.java)

    assertFalse(daily.repeatFromCompletion)
    assertFalse(weekly.repeatFromCompletion)
    assertFalse(monthly.repeatFromCompletion)
    assertFalse(yearly.repeatFromCompletion)
  }

  @Test
  fun `repeatFromCompletion survives a round trip`() {
    val rule = RecurrenceRule.Monthly(dayOfMonth = 5, repeatFromCompletion = true)

    val restored = gson.fromJson(gson.toJson(rule), RecurrenceRule.Monthly::class.java)

    assertTrue(restored.repeatFromCompletion)
  }
}
