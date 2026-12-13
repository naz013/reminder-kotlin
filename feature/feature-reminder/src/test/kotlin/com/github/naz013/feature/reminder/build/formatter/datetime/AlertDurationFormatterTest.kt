package com.github.naz013.feature.reminder.build.formatter.datetime

import com.github.naz013.datecalc.DateTimeManager
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class AlertDurationFormatterTest {
  private val formatter = AlertDurationFormatter(
    renderUnit = { _, count, unit -> "$count ${unit.name.lowercase()}" },
    locale = { Locale.US },
  )

  @Test
  fun `keeps the minutes left over after the hours`() {
    assertEquals("7 hour 30 minute", formatter.format(450 * DateTimeManager.MINUTE))
  }

  @Test
  fun `tells one hour and one and a half hours apart`() {
    assertEquals("1 hour", formatter.format(DateTimeManager.HOUR))
    assertEquals("1 hour 30 minute", formatter.format(90 * DateTimeManager.MINUTE))
  }

  @Test
  fun `lists every non zero unit from weeks down to seconds`() {
    val offset = DateTimeManager.WEEK + DateTimeManager.DAY + DateTimeManager.HOUR +
      DateTimeManager.MINUTE + DateTimeManager.SECOND

    assertEquals("1 week 1 day 1 hour 1 minute 1 second", formatter.format(offset))
  }

  @Test
  fun `shows zero seconds for an empty duration`() {
    assertEquals("0 second", formatter.format(0L))
  }
}
