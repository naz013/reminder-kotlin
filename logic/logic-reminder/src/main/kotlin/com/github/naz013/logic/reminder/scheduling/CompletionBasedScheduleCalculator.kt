package com.github.naz013.logic.reminder.scheduling

import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.datecalc.WeekDaysProtocol
import com.github.naz013.datecalc.plusMillis
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.logic.reminder.reminderLocalToUtc
import com.github.naz013.logic.reminder.reminderNow
import com.github.naz013.logic.reminder.reminderUtcToLocal
import org.threeten.bp.LocalDate
import org.threeten.bp.LocalDateTime
import org.threeten.bp.LocalTime

/**
 * Next occurrence for rules with `repeatFromCompletion`: the interval is counted from now. Calendar-unit
 * intervals keep the scheduled time of day, sub-day intervals are plain elapsed time.
 * Repeat limits are the caller's concern.
 */
class CompletionBasedScheduleCalculator(
  private val dateTimeManager: DateTimeManager,
) {
  /** Returns the UTC event time, or null if the rule has no usable interval. */
  operator fun invoke(reminder: ReminderV2): LocalDateTime? {
    val now = dateTimeManager.reminderNow(reminder)
    val today = now.toLocalDate()
    val time = scheduledTime(reminder) ?: now.toLocalTime()
    val nextDate = when (val rule = reminder.recurrence) {
      is RecurrenceRule.Daily -> {
        if (rule.repeatInterval <= 0L) return null
        if (rule.repeatInterval % DAY_MILLIS != 0L) {
          return dateTimeManager.getCurrentUtcDateTime().plusMillis(rule.repeatInterval)
        }
        today.plusDays(rule.repeatInterval / DAY_MILLIS)
      }

      is RecurrenceRule.Weekly -> nextWeekly(today, rule)
      is RecurrenceRule.Monthly -> today.plusMonths(rule.repeatInterval.coerceAtLeast(1L))
      is RecurrenceRule.Yearly -> today.plusYears(rule.repeatInterval.coerceAtLeast(1L))
      else -> return null
    }
    return dateTimeManager.reminderLocalToUtc(reminder, LocalDateTime.of(nextDate, time))
  }

  /** With several weekdays selected, lands on the first of them after the skipped weeks. */
  private fun nextWeekly(today: LocalDate, rule: RecurrenceRule.Weekly): LocalDate {
    val interval = rule.repeatInterval.coerceAtLeast(1L)
    val selected = WeekDaysProtocol.getSelectedDaysOfWeek(rule.weekdays)
    if (selected.size < 2) return today.plusWeeks(interval)
    var date = today.plusWeeks(interval - 1).plusDays(1)
    while (date.dayOfWeek !in selected) {
      date = date.plusDays(1)
    }
    return date
  }

  private fun scheduledTime(reminder: ReminderV2): LocalTime? =
    reminder.schedule.eventDateTime?.let { dateTimeManager.reminderUtcToLocal(reminder, it).toLocalTime() }

  private companion object {
    const val DAY_MILLIS = 24 * 60 * 60 * 1000L
  }
}
