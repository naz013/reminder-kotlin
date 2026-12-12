package com.github.naz013.logic.reminder.scheduling

import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.datecalc.NowDateTimeProvider
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import io.mockk.every
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.threeten.bp.Instant
import org.threeten.bp.LocalDateTime
import java.util.TimeZone

/**
 * Device zone is America/New_York. "Now" defaults to Monday 2025-01-06 05:00 New York (10:00Z), and
 * a reminder scheduled for 09:00 New York is stored as 14:00Z.
 */
class CompletionBasedScheduleCalculatorTest {
  private val originalZone: TimeZone = TimeZone.getDefault()
  private val nowProvider = mockk<NowDateTimeProvider>()
  private lateinit var calculator: CompletionBasedScheduleCalculator

  private val scheduledUtc = LocalDateTime.of(2025, 1, 6, 14, 0)

  @Before
  fun setUp() {
    TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
    setNow(LocalDateTime.of(2025, 1, 6, 5, 0), Instant.parse("2025-01-06T10:00:00Z"))
    calculator = CompletionBasedScheduleCalculator(DateTimeManager(nowProvider, mockk(relaxed = true)))
  }

  @After
  fun tearDown() {
    TimeZone.setDefault(originalZone)
  }

  private fun setNow(localNow: LocalDateTime, instant: Instant) {
    every { nowProvider.nowDateTime() } returns localNow
    every { nowProvider.nowInstant() } returns instant
  }

  private fun reminder(
    recurrence: RecurrenceRule,
    eventUtc: LocalDateTime? = scheduledUtc,
    zoneId: String? = null,
  ) = ReminderV2(
    recurrence = recurrence,
    timeZoneId = zoneId,
    schedule = ReminderSchedule(startDateTime = scheduledUtc, eventDateTime = eventUtc),
  )

  @Test
  fun `daily reminder completed on time schedules the next day at the same time`() {
    val result = calculator(reminder(RecurrenceRule.Daily(repeatInterval = DAY, repeatFromCompletion = true)))

    assertEquals(LocalDateTime.of(2025, 1, 7, 14, 0), result)
  }

  @Test
  fun `early completion counts the interval from the completion day not the scheduled day`() {
    val earlyScheduled = LocalDateTime.of(2025, 1, 10, 14, 0)
    val rule = RecurrenceRule.Daily(repeatInterval = 3 * DAY, repeatFromCompletion = true)

    val result = calculator(reminder(rule, eventUtc = earlyScheduled))

    assertEquals(LocalDateTime.of(2025, 1, 9, 14, 0), result)
  }

  @Test
  fun `overdue completion counts the interval from the completion day not the scheduled day`() {
    val overdueScheduled = LocalDateTime.of(2025, 1, 1, 14, 0)
    val rule = RecurrenceRule.Daily(repeatInterval = 3 * DAY, repeatFromCompletion = true)

    val result = calculator(reminder(rule, eventUtc = overdueScheduled))

    assertEquals(LocalDateTime.of(2025, 1, 9, 14, 0), result)
  }

  @Test
  fun `sub-day interval adds elapsed time from the completion instant and ignores the scheduled time`() {
    val rule = RecurrenceRule.Daily(repeatInterval = 2 * HOUR, repeatFromCompletion = true)

    val result = calculator(reminder(rule))

    assertEquals(LocalDateTime.of(2025, 1, 6, 12, 0), result)
  }

  @Test
  fun `weekly reminder with one weekday skips the requested number of weeks`() {
    val monday = listOf(0, 1, 0, 0, 0, 0, 0)
    val rule = RecurrenceRule.Weekly(weekdays = monday, repeatInterval = 2, repeatFromCompletion = true)

    val result = calculator(reminder(rule))

    assertEquals(LocalDateTime.of(2025, 1, 20, 14, 0), result)
  }

  @Test
  fun `weekly reminder completed off its weekday moves to that weekday after the interval`() {
    setNow(LocalDateTime.of(2025, 1, 8, 5, 0), Instant.parse("2025-01-08T10:00:00Z"))
    val monday = listOf(0, 1, 0, 0, 0, 0, 0)
    val rule = RecurrenceRule.Weekly(weekdays = monday, repeatInterval = 1, repeatFromCompletion = true)

    val result = calculator(reminder(rule))

    // Wednesday Jan 8 + 1 week is Jan 15; the Monday on or after it is Jan 20.
    assertEquals(LocalDateTime.of(2025, 1, 20, 14, 0), result)
  }

  @Test
  fun `skipping a future event moves one interval from that event`() {
    val rule = RecurrenceRule.Daily(repeatInterval = 3 * DAY, repeatFromCompletion = true)

    val result = calculator.afterCurrentEvent(reminder(rule))

    assertEquals(LocalDateTime.of(2025, 1, 9, 14, 0), result)
  }

  @Test
  fun `skipping an overdue event keeps stepping from it until it is in the future`() {
    val rule = RecurrenceRule.Daily(repeatInterval = 3 * DAY, repeatFromCompletion = true)

    val result = calculator.afterCurrentEvent(reminder(rule, eventUtc = LocalDateTime.of(2025, 1, 1, 14, 0)))

    assertEquals(LocalDateTime.of(2025, 1, 7, 14, 0), result)
  }

  @Test
  fun `skipping an overdue sub-day interval stays on the event's grid`() {
    val rule = RecurrenceRule.Daily(repeatInterval = 3 * HOUR, repeatFromCompletion = true)

    val result = calculator.afterCurrentEvent(reminder(rule, eventUtc = LocalDateTime.of(2025, 1, 6, 2, 0)))

    assertEquals(LocalDateTime.of(2025, 1, 6, 11, 0), result)
  }

  @Test
  fun `weekly reminder with several weekdays lands on the next selected day after the skipped week`() {
    val monAndThu = listOf(0, 1, 0, 0, 1, 0, 0)
    val rule = RecurrenceRule.Weekly(weekdays = monAndThu, repeatInterval = 2, repeatFromCompletion = true)

    val result = calculator(reminder(rule))

    assertEquals(LocalDateTime.of(2025, 1, 16, 14, 0), result)
  }

  @Test
  fun `weekly reminder with several weekdays completed on one of them lands on the other in the same week`() {
    val monAndThu = listOf(0, 1, 0, 0, 1, 0, 0)
    val rule = RecurrenceRule.Weekly(weekdays = monAndThu, repeatInterval = 1, repeatFromCompletion = true)

    val result = calculator(reminder(rule))

    assertEquals(LocalDateTime.of(2025, 1, 9, 14, 0), result)
  }

  @Test
  fun `monthly reminder completed on the 31st clamps to the last day of a shorter month`() {
    setNow(LocalDateTime.of(2025, 1, 31, 5, 0), Instant.parse("2025-01-31T10:00:00Z"))
    val rule = RecurrenceRule.Monthly(dayOfMonth = 31, repeatInterval = 1, repeatFromCompletion = true)

    val result = calculator(reminder(rule, eventUtc = LocalDateTime.of(2025, 1, 31, 14, 0)))

    assertEquals(LocalDateTime.of(2025, 2, 28, 14, 0), result)
  }

  @Test
  fun `yearly reminder keeps the scheduled time of day one year after completion`() {
    val rule = RecurrenceRule.Yearly(
      dayOfMonth = 6,
      monthOfYear = 1,
      repeatInterval = 1,
      repeatFromCompletion = true,
    )

    val result = calculator(reminder(rule))

    assertEquals(LocalDateTime.of(2026, 1, 6, 14, 0), result)
  }

  @Test
  fun `daily reminder in a fixed zone keeps its local time across the spring DST change`() {
    setNow(LocalDateTime.of(2025, 3, 29, 5, 0), Instant.parse("2025-03-29T09:00:00Z"))
    // 09:00 Berlin on 2025-03-29 (CET) is 08:00Z.
    val berlinEvent = LocalDateTime.of(2025, 3, 29, 8, 0)
    val rule = RecurrenceRule.Daily(repeatInterval = DAY, repeatFromCompletion = true)

    val result = calculator(reminder(rule, eventUtc = berlinEvent, zoneId = "Europe/Berlin"))

    // 09:00 Berlin on 2025-03-30 is CEST (UTC+2), so 07:00Z - not 08:00Z.
    assertEquals(LocalDateTime.of(2025, 3, 30, 7, 0), result)
  }

  @Test
  fun `returns null when a repeat-from-completion daily rule has no positive interval`() {
    val rule = RecurrenceRule.Daily(repeatInterval = 0, repeatFromCompletion = true)

    assertNull(calculator(reminder(rule)))
  }

  @Test
  fun `returns null for a one-time rule that has no completion-based interval`() {
    assertNull(calculator(reminder(RecurrenceRule.Once)))
  }

  private companion object {
    const val DAY = 24 * 60 * 60 * 1000L
    const val HOUR = 60 * 60 * 1000L
  }
}
