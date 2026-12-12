package com.github.naz013.logic.reminder.occurrence

import com.github.naz013.datecalc.RecurrenceCalculator
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.reminder.v2.repeatsFromCompletion
import com.github.naz013.domain.reminder.v2.repeatLimitOrDefault
import com.github.naz013.logging.Logger
import com.github.naz013.logic.reminder.scheduling.oneIntervalAfter
import org.threeten.bp.LocalDateTime

class WeekdayRepeatOccurrenceCalculatorV2(
  private val recurrenceCalculator: RecurrenceCalculator,
) : ReminderOccurrenceCalculatorV2 {
  override suspend fun calculateOccurrences(
    reminder: ReminderV2,
    fromDateTime: LocalDateTime,
    numberOfOccurrences: Int,
  ): List<LocalDateTime> {
    if (numberOfOccurrences <= 0) {
      Logger.w(TAG, "calculateOccurrences: numberOfOccurrences must be positive")
      return emptyList()
    }

    val weekly = reminder.recurrence as? RecurrenceRule.Weekly
    val weekdays = weekly?.weekdays ?: emptyList()
    if (weekdays.isEmpty()) {
      Logger.w(TAG, "calculateOccurrences: weekdays list is empty")
      return emptyList()
    }

    val remainingLimit =
      if (reminder.isLimited()) {
        maxOf(reminder.recurrence.repeatLimitOrDefault() - reminder.eventCount.toInt(), 0)
      } else {
        Int.MAX_VALUE
      }

    val maxOccurrences = minOf(numberOfOccurrences, remainingLimit)

    if (maxOccurrences <= 0) {
      Logger.d(TAG, "calculateOccurrences: limit already exceeded")
      return emptyList()
    }

    val occurrences = mutableListOf<LocalDateTime>()
    var startDateTime = fromDateTime

    val fromCompletion = reminder.recurrence.repeatsFromCompletion()
    repeat(maxOccurrences) {
      val nextOccurrence =
        if (fromCompletion) {
          reminder.recurrence.oneIntervalAfter(startDateTime) ?: return occurrences
        } else {
          recurrenceCalculator.getNextDayOfWeekDateTime(
            eventDateTime = startDateTime,
            weekdays = weekdays,
            interval = weekly?.repeatInterval ?: 1L,
          )
        }

      occurrences.add(nextOccurrence)
      startDateTime = nextOccurrence
    }

    Logger.d(TAG, "calculateOccurrences: generated ${occurrences.size} occurrences")
    return occurrences
  }

  companion object {
    private const val TAG = "WeekdayRepeatOccurrCalcV2"
  }
}
