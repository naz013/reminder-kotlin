package com.github.naz013.logic.reminder.scheduling

import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.datecalc.minusMillis
import com.github.naz013.domain.reminder.v2.NotificationSettingsOverride
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.logic.reminder.behavior.BehaviorStrategyResolverV2
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDateTime

class EventDateTimeCalculatorV2Test {
  private lateinit var dateTimeManager: DateTimeManager
  private lateinit var strategyResolver: BehaviorStrategyResolverV2
  private lateinit var calculator: EventDateTimeCalculatorV2

  private val now: LocalDateTime = LocalDateTime.of(2025, 1, 6, 10, 0)

  @Before
  fun setUp() {
    dateTimeManager = mockk()
    strategyResolver = mockk()
    every { dateTimeManager.utcToLocal(any()) } answers { firstArg() }
    every { dateTimeManager.toMillis(any<LocalDateTime>()) } answers {
      (firstArg<LocalDateTime>()).toEpochSecond(org.threeten.bp.ZoneOffset.UTC) * 1000
    }
    every { dateTimeManager.getCurrentDateTime() } returns now
    every { dateTimeManager.logDateTime(any()) } returns ""
    every { strategyResolver.resolve(any()) } returns mockk(relaxed = true)
    calculator = EventDateTimeCalculatorV2(strategyResolver, dateTimeManager)
  }

  private fun reminderV2(eventDateTime: LocalDateTime?, remindBefore: Long? = null) =
    ReminderV2(
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = now, eventDateTime = eventDateTime),
      notification = NotificationSettingsOverride(remindBefore = remindBefore),
    )

  @Test
  fun `returns null when there is no event time`() {
    val result = calculator.calculateEventDateTime(reminderV2(eventDateTime = null))

    assertNull(result)
  }

  @Test
  fun `returns a positive millis value for a future event time`() {
    val future = now.plusHours(1)

    val result = calculator.calculateEventDateTime(reminderV2(eventDateTime = future))

    assertEquals(dateTimeManager.toMillis(future.withSecond(0)), result)
  }

  @Test
  fun `applies the remindBefore adjustment`() {
    val future = now.plusHours(1)
    val remindBeforeMillis = 10 * 60 * 1000L

    val result = calculator.calculateEventDateTime(reminderV2(eventDateTime = future, remindBefore = remindBeforeMillis))

    val expected = future.minusMillis(remindBeforeMillis).withSecond(0)
    assertEquals(dateTimeManager.toMillis(expected), result)
  }

  @Test
  fun `returns null when the calculated time is genuinely in the past`() {
    val past = now.minusDays(1)

    val result = calculator.calculateEventDateTime(reminderV2(eventDateTime = past))

    assertNull(result)
  }

  @Test
  fun `tolerates a due time earlier in the current minute after seconds are zeroed`() {
    every { dateTimeManager.getCurrentDateTime() } returns now.plusSeconds(45)

    val result = calculator.calculateEventDateTime(reminderV2(eventDateTime = now))

    assertEquals(dateTimeManager.toMillis(now), result)
  }

  private fun reminderWithAlerts(eventDateTime: LocalDateTime?, offsets: List<Long>?) =
    ReminderV2(
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = now, eventDateTime = eventDateTime),
      notification = NotificationSettingsOverride(remindBeforeList = offsets),
    )

  private fun minutes(count: Long) = count * 60_000L

  @Test
  fun `calculateEventDateTime returns the event time when no pre-event alerts are set`() {
    val eventTime = now.plusMinutes(20)

    val result = calculator.calculateEventDateTime(reminderWithAlerts(eventTime, offsets = emptyList()))

    assertEquals(dateTimeManager.toMillis(eventTime), result)
  }

  @Test
  fun `calculateEventDateTime returns the event time when the alert list is missing`() {
    val eventTime = now.plusMinutes(20)

    val result = calculator.calculateEventDateTime(reminderWithAlerts(eventTime, offsets = null))

    assertEquals(dateTimeManager.toMillis(eventTime), result)
  }

  @Test
  fun `calculateEventDateTime returns the single pre-event alert when one offset is set`() {
    val eventTime = now.plusMinutes(20)

    val result = calculator.calculateEventDateTime(reminderWithAlerts(eventTime, offsets = listOf(minutes(10))))

    assertEquals(dateTimeManager.toMillis(now.plusMinutes(10)), result)
  }

  @Test
  fun `calculateEventDateTime returns the earliest alert when several offsets are set`() {
    val eventTime = now.plusMinutes(60)

    val result = calculator.calculateEventDateTime(
      reminderWithAlerts(eventTime, offsets = listOf(minutes(5), minutes(30), minutes(15))),
    )

    assertEquals(dateTimeManager.toMillis(now.plusMinutes(30)), result)
  }

  @Test
  fun `calculateEventDateTime skips past pre-event alerts and returns the first upcoming one`() {
    val eventTime = now.plusMinutes(20)

    val result = calculator.calculateEventDateTime(
      reminderWithAlerts(eventTime, offsets = listOf(minutes(30), minutes(10), minutes(5))),
    )

    assertEquals(dateTimeManager.toMillis(now.plusMinutes(10)), result)
  }

  @Test
  fun `calculateEventDateTime returns the pre-event alert before the at time alert when both are set`() {
    val eventTime = now.plusMinutes(20)

    val result = calculator.calculateEventDateTime(
      reminderWithAlerts(eventTime, offsets = listOf(0L, minutes(10))),
    )

    assertEquals(dateTimeManager.toMillis(now.plusMinutes(10)), result)
  }

  @Test
  fun `calculateEventDateTime falls back to the at time alert once the pre-event alert has passed`() {
    val eventTime = now.plusMinutes(5)

    val result = calculator.calculateEventDateTime(
      reminderWithAlerts(eventTime, offsets = listOf(0L, minutes(10))),
    )

    assertEquals(dateTimeManager.toMillis(eventTime), result)
  }

  @Test
  fun `calculateEventDateTime returns null when the at time alert and pre-event alert are both past`() {
    val eventTime = now.minusMinutes(5)

    val result = calculator.calculateEventDateTime(
      reminderWithAlerts(eventTime, offsets = listOf(0L, minutes(10))),
    )

    assertNull(result)
  }

  @Test
  fun `calculateNextAlertDateTime returns the at time alert after the pre-event alert has fired`() {
    every { dateTimeManager.getCurrentDateTime() } returns now.plusMinutes(10)
    val eventTime = now.plusMinutes(20)

    val result = calculator.calculateNextAlertDateTime(
      reminderWithAlerts(eventTime, offsets = listOf(0L, minutes(10))),
    )

    assertEquals(dateTimeManager.toMillis(eventTime), result)
  }

  @Test
  fun `calculateEventDateTime returns null when every alert of the sequence is in the past`() {
    val eventTime = now.minusMinutes(5)

    val result = calculator.calculateEventDateTime(reminderWithAlerts(eventTime, offsets = listOf(minutes(10))))

    assertNull(result)
  }

  @Test
  fun `calculateNextAlertDateTime returns the following alert after the current one has fired`() {
    every { dateTimeManager.getCurrentDateTime() } returns now.plusMinutes(10)
    val eventTime = now.plusMinutes(20)

    val result = calculator.calculateNextAlertDateTime(
      reminderWithAlerts(eventTime, offsets = listOf(minutes(5), minutes(15))),
    )

    assertEquals(dateTimeManager.toMillis(now.plusMinutes(15)), result)
  }

  @Test
  fun `calculateNextAlertDateTime is strictly after now and never returns the alert that just fired`() {
    every { dateTimeManager.getCurrentDateTime() } returns now.plusMinutes(5)
    val eventTime = now.plusMinutes(20)

    val result = calculator.calculateNextAlertDateTime(
      reminderWithAlerts(eventTime, offsets = listOf(minutes(15), minutes(5))),
    )

    assertEquals(dateTimeManager.toMillis(now.plusMinutes(15)), result)
  }

  @Test
  fun `calculateNextAlertDateTime returns the event time as the last alert of the sequence`() {
    every { dateTimeManager.getCurrentDateTime() } returns now.plusMinutes(15)
    val eventTime = now.plusMinutes(20)

    val result = calculator.calculateNextAlertDateTime(
      reminderWithAlerts(eventTime, offsets = listOf(minutes(5), minutes(15))),
    )

    assertEquals(dateTimeManager.toMillis(eventTime), result)
  }

  @Test
  fun `calculateNextAlertDateTime returns null once the event time has passed`() {
    every { dateTimeManager.getCurrentDateTime() } returns now.plusMinutes(25)
    val eventTime = now.plusMinutes(20)

    val result = calculator.calculateNextAlertDateTime(
      reminderWithAlerts(eventTime, offsets = listOf(minutes(5), minutes(15))),
    )

    assertNull(result)
  }

  @Test
  fun `calculateNextAlertDateTime returns null when the reminder has no pre-event alerts`() {
    val result = calculator.calculateNextAlertDateTime(
      reminderWithAlerts(now.plusMinutes(20), offsets = emptyList()),
    )

    assertNull(result)
  }

  @Test
  fun `calculateNextAlertDateTime returns null when the reminder has only one pre-event alert`() {
    val result = calculator.calculateNextAlertDateTime(
      reminderWithAlerts(now.plusMinutes(20), offsets = listOf(minutes(10))),
    )

    assertNull(result)
  }

  @Test
  fun `calculateNextAlertDateTime returns null when the reminder has no event time`() {
    val result = calculator.calculateNextAlertDateTime(
      reminderWithAlerts(eventDateTime = null, offsets = listOf(minutes(5), minutes(15))),
    )

    assertNull(result)
  }
}
