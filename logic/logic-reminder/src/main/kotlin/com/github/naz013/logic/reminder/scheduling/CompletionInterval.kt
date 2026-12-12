package com.github.naz013.logic.reminder.scheduling

import com.github.naz013.datecalc.WeekDaysProtocol
import com.github.naz013.datecalc.plusMillis
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import org.threeten.bp.LocalDate
import org.threeten.bp.LocalDateTime

/** One interval of a completion-based rule after [from], or null if the rule has no usable interval. */
internal fun RecurrenceRule.oneIntervalAfter(from: LocalDateTime): LocalDateTime? =
  when (this) {
    is RecurrenceRule.Daily -> repeatInterval.takeIf { it >= MIN_INTERVAL_MILLIS }?.let { from.plusMillis(it) }
    is RecurrenceRule.Weekly -> nextWeeklyDate(from.toLocalDate()).atTime(from.toLocalTime())
    is RecurrenceRule.Monthly -> from.plusMonths(repeatInterval.coerceAtLeast(1L))
    is RecurrenceRule.Yearly -> from.plusYears(repeatInterval.coerceAtLeast(1L))
    else -> null
  }

/** A single weekday is the first one on or after `from + interval weeks`; with several, the first
 * selected day once the skipped weeks have passed. */
private fun RecurrenceRule.Weekly.nextWeeklyDate(from: LocalDate): LocalDate {
  val interval = repeatInterval.coerceAtLeast(1L)
  val selected = WeekDaysProtocol.getSelectedDaysOfWeek(weekdays)
  if (selected.isEmpty()) return from.plusWeeks(interval)
  var date = if (selected.size == 1) from.plusWeeks(interval) else from.plusWeeks(interval - 1).plusDays(1)
  while (date.dayOfWeek !in selected) {
    date = date.plusDays(1)
  }
  return date
}

private const val MIN_INTERVAL_MILLIS = 1000L
