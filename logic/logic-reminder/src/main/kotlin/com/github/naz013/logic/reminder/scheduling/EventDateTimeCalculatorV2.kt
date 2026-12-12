package com.github.naz013.logic.reminder.scheduling

import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.datecalc.minusMillis
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.reminder.v2.alertOffsets
import com.github.naz013.logging.Logger
import com.github.naz013.logic.reminder.behavior.BehaviorStrategyResolverV2
import com.github.naz013.logic.reminder.behavior.TimerRepeatStrategyV2
import com.github.naz013.logic.reminder.reminderNow
import com.github.naz013.logic.reminder.reminderToMillis
import com.github.naz013.logic.reminder.reminderUtcToLocal

/**
 * `ReminderV2`-typed mirror of the legacy V1 `EventDateTimeCalculator`.
 * Not yet wired to any production call site (Phase C sub-phase C1) - see the migration plan.
 *
 * Simpler than the V1 version: [ReminderV2.schedule]'s `eventDateTime` is already a typed,
 * always-valid `LocalDateTime` (UTC-zoned), so there is no GMT-string parse-failure path.
 */
class EventDateTimeCalculatorV2(
  private val strategyResolver: BehaviorStrategyResolverV2,
  private val dateTimeManager: DateTimeManager,
) {
  /** Millis of the earliest alert that is not in the past, or null when there is nothing left to schedule. */
  fun calculateEventDateTime(reminder: ReminderV2): Long? {
    val alertTimes = alertTimes(reminder) ?: return null
    val earliestAllowed = nowMillis(reminder) - PAST_TOLERANCE_MILLIS
    return alertTimes.firstOrNull { it >= earliestAllowed } ?: run {
      Logger.w(TAG, "Calculated event time is in the past for reminder id=${reminder.uuId}")
      null
    }
  }

  /**
   * Millis of the alert that follows one which has just fired. Unlike [calculateEventDateTime] it has no past
   * tolerance, so the fired alert can never be picked again. Null unless the reminder has several alerts.
   */
  fun calculateNextAlertDateTime(reminder: ReminderV2): Long? {
    if (reminder.notification.alertOffsets().orEmpty().size < 2) return null
    val now = nowMillis(reminder)
    return alertTimes(reminder)?.firstOrNull { it > now }
  }

  /**
   * Fire times in ascending order. A single offset replaces the alert at the event time,
   * several offsets are followed by it.
   */
  private fun alertTimes(reminder: ReminderV2): List<Long>? {
    val eventDateTime = reminder.schedule.eventDateTime ?: run {
      Logger.w(TAG, "No event time set for reminder id=${reminder.uuId}")
      return null
    }
    val due = dateTimeManager.reminderUtcToLocal(reminder, eventDateTime)
    val offsets = reminder.notification.alertOffsets().orEmpty()
    val alertOffsets =
      when (offsets.size) {
        0 -> listOf(0L)
        1 -> offsets
        else -> (offsets.asReversed() + 0L).distinct()
      }
    val keepSeconds = strategyResolver.resolve(reminder) is TimerRepeatStrategyV2
    return alertOffsets.map { offset ->
      var time = due.minusMillis(offset)
      if (!keepSeconds) {
        time = time.withSecond(0)
      }
      Logger.i(TAG, "Calculated alert time: ${dateTimeManager.logDateTime(time)}")
      dateTimeManager.reminderToMillis(reminder, time)
    }
  }

  private fun nowMillis(reminder: ReminderV2): Long =
    dateTimeManager.reminderToMillis(reminder, dateTimeManager.reminderNow(reminder))

  companion object {
    private const val TAG = "EventDateTimeCalculatorV2"
    private const val PAST_TOLERANCE_MILLIS = 60_000L
  }
}
