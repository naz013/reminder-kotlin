package com.github.naz013.insights.aggregator

import com.github.naz013.domain.pomodoro.PomodoroSessionRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.threeten.bp.LocalDateTime

class PomodoroAttributionCalculatorTest {

  private fun session(
    linkedReminderId: String?,
    actualFocusSeconds: Int,
    wasCompleted: Boolean = true,
  ) = PomodoroSessionRecord(
    linkedReminderId = linkedReminderId,
    startedAt = LocalDateTime.of(2026, 8, 2, 9, 0),
    plannedFocusSeconds = 1500,
    actualFocusSeconds = actualFocusSeconds,
    wasCompleted = wasCompleted,
  )

  @Test
  fun `sums focus seconds per linked reminder across sessions`() {
    val records = listOf(
      session("r1", 1500),
      session("r1", 900),
      session("r2", 600),
    )

    val result = PomodoroAttributionCalculator.calculate(records, mapOf("r1" to "g1", "r2" to "g1"))

    assertEquals(
      listOf(
        PomodoroAttributionCalculator.Attribution("r1", 2400),
        PomodoroAttributionCalculator.Attribution("r2", 600),
      ),
      result.reminders,
    )
  }

  @Test
  fun `counts interrupted sessions toward their reminder's focus time`() {
    val records = listOf(session("r1", 300, wasCompleted = false))

    val result = PomodoroAttributionCalculator.calculate(records, mapOf("r1" to null))

    assertEquals(listOf(PomodoroAttributionCalculator.Attribution("r1", 300)), result.reminders)
  }

  @Test
  fun `ignores sessions that have no linked reminder`() {
    val records = listOf(session(null, 1500), session("r1", 600))

    val result = PomodoroAttributionCalculator.calculate(records, mapOf("r1" to null))

    assertEquals(listOf(PomodoroAttributionCalculator.Attribution("r1", 600)), result.reminders)
  }

  @Test
  fun `ignores sessions linked to reminders that no longer exist`() {
    val records = listOf(session("deleted", 1500))

    val result = PomodoroAttributionCalculator.calculate(records, mapOf("r1" to "g1"))

    assertTrue(result.reminders.isEmpty())
    assertTrue(result.groups.isEmpty())
  }

  @Test
  fun `sorts reminders by focus time, most focused first`() {
    val records = listOf(session("r1", 300), session("r2", 1200), session("r3", 600))

    val result = PomodoroAttributionCalculator.calculate(
      records,
      mapOf("r1" to null, "r2" to null, "r3" to null),
    )

    assertEquals(listOf("r2", "r3", "r1"), result.reminders.map { it.id })
  }

  @Test
  fun `sums focus seconds of reminders that share a group`() {
    val records = listOf(
      session("r1", 1500),
      session("r2", 900),
      session("r3", 600),
    )

    val result = PomodoroAttributionCalculator.calculate(
      records,
      mapOf("r1" to "g1", "r2" to "g1", "r3" to "g2"),
    )

    assertEquals(
      listOf(
        PomodoroAttributionCalculator.Attribution("g1", 2400),
        PomodoroAttributionCalculator.Attribution("g2", 600),
      ),
      result.groups,
    )
  }

  @Test
  fun `does not attribute groups to reminders without a group`() {
    val records = listOf(session("r1", 1500))

    val result = PomodoroAttributionCalculator.calculate(records, mapOf("r1" to null))

    assertEquals(listOf(PomodoroAttributionCalculator.Attribution("r1", 1500)), result.reminders)
    assertTrue(result.groups.isEmpty())
  }

  @Test
  fun `drops zero-second attributions`() {
    val records = listOf(session("r1", 0), session("r2", 60))

    val result = PomodoroAttributionCalculator.calculate(records, mapOf("r1" to "g1", "r2" to "g2"))

    assertEquals(listOf("r2"), result.reminders.map { it.id })
    assertEquals(listOf("g2"), result.groups.map { it.id })
  }

  @Test
  fun `returns empty attribution when there are no sessions`() {
    val result = PomodoroAttributionCalculator.calculate(emptyList(), emptyMap())

    assertTrue(result.reminders.isEmpty())
    assertTrue(result.groups.isEmpty())
  }
}
