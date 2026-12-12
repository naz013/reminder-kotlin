package com.github.naz013.logic.reminder.scheduling

import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.datecalc.plusMillis
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.logic.reminder.reminderLocalToUtc
import com.github.naz013.logic.reminder.reminderNow
import com.github.naz013.logic.reminder.reminderUtcToLocal
import org.threeten.bp.Duration
import org.threeten.bp.LocalDateTime

/**
 * Scheduling for rules with `repeatFromCompletion`. Calendar-unit intervals keep the scheduled time of
 * day, sub-day intervals are plain elapsed time. Repeat limits are the caller's concern.
 * All results are UTC, null when the rule has no usable interval.
 */
class CompletionBasedScheduleCalculator(
  private val dateTimeManager: DateTimeManager,
) {
  /** Next occurrence when the reminder is completed: one interval from now. */
  operator fun invoke(reminder: ReminderV2): LocalDateTime? {
    if (reminder.elapsedInterval() != null) {
      return step(reminder, dateTimeManager.getCurrentUtcDateTime())
    }
    val now = dateTimeManager.reminderNow(reminder)
    val time = reminder.schedule.eventDateTime
      ?.let { dateTimeManager.reminderUtcToLocal(reminder, it).toLocalTime() }
      ?: now.toLocalTime()
    return reminder.recurrence.oneIntervalAfter(now.toLocalDate().atTime(time))
      ?.let { dateTimeManager.reminderLocalToUtc(reminder, it) }
  }

  /** Next occurrence when skipping: one interval from the current event, more if that is still past. */
  fun afterCurrentEvent(reminder: ReminderV2): LocalDateTime? {
    val event = reminder.schedule.eventDateTime ?: return invoke(reminder)
    val now = dateTimeManager.getCurrentUtcDateTime()
    reminder.elapsedInterval()?.let { interval ->
      val overdue = Duration.between(event, now).toMillis().coerceAtLeast(0L)
      return event.plusMillis((overdue / interval + 1) * interval)
    }
    var next = step(reminder, event) ?: return null
    while (!next.isAfter(now)) {
      next = step(reminder, next) ?: return null
    }
    return next
  }

  private fun step(
    reminder: ReminderV2,
    fromUtc: LocalDateTime,
  ): LocalDateTime? {
    reminder.elapsedInterval()?.let { return fromUtc.plusMillis(it) }
    return reminder.recurrence.oneIntervalAfter(dateTimeManager.reminderUtcToLocal(reminder, fromUtc))
      ?.let { dateTimeManager.reminderLocalToUtc(reminder, it) }
  }

  /** The interval of a rule that runs on elapsed time instead of the calendar. */
  private fun ReminderV2.elapsedInterval(): Long? =
    (recurrence as? RecurrenceRule.Daily)
      ?.repeatInterval
      ?.takeIf { it >= DateTimeManager.SECOND && it % DateTimeManager.DAY != 0L }
}
