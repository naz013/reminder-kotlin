package com.github.naz013.logic.reminder.usecase

import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.datecalc.plusMillis
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.reminder.v2.repeatsFromCompletion
import com.github.naz013.logging.Logger
import com.github.naz013.logic.reminder.behavior.BehaviorStrategyResolverV2
import com.github.naz013.logic.reminder.behavior.LocationBasedStrategyV2
import com.github.naz013.logic.reminder.behavior.ReminderBehaviorStrategyV2
import com.github.naz013.logic.reminder.reminderLocalToUtc
import com.github.naz013.logic.reminder.reminderNow
import com.github.naz013.logic.reminder.reminderUtcToLocal
import com.github.naz013.logic.reminder.scheduling.CompletionBasedScheduleCalculator
import org.threeten.bp.LocalDateTime

/**
 * Use case to skip a reminder to its next occurrence.
 */
class SkipReminderUseCase(
  private val strategyResolver: BehaviorStrategyResolverV2,
  private val activateReminderUseCase: ActivateReminderUseCase,
  private val dateTimeManager: DateTimeManager,
  private val completionBasedScheduleCalculator: CompletionBasedScheduleCalculator,
) {
  suspend operator fun invoke(reminder: ReminderV2): ReminderV2 {
    val strategy = strategyResolver.resolve(reminder)
    if (strategy is LocationBasedStrategyV2) {
      Logger.w(TAG, "Cannot skip location-based reminder ${reminder.uuId}.")
      return reminder
    }
    return if (strategy.canSkip(reminder)) {
      val nextEventDateTime = nextEventDateTime(reminder, strategy)
      if (nextEventDateTime == null) {
        Logger.i(TAG, "No next occurrence found, deactivating reminder id=${reminder.uuId}")
        return reminder
      }
      Logger.i(TAG, "Skipping reminder id=${reminder.uuId} to UTC $nextEventDateTime")
      val reminder =
        reminder.copy(
          schedule = reminder.schedule.copy(
            eventDateTime = nextEventDateTime,
          ),
          eventCount = reminder.eventCount + 1,
        )
      activateReminderUseCase(reminder)
    } else {
      Logger.w(TAG, "Cannot skip reminder id=${reminder.uuId}.")
      reminder
    }
  }

  private fun nextEventDateTime(
    reminder: ReminderV2,
    strategy: ReminderBehaviorStrategyV2,
  ): LocalDateTime? {
    if (reminder.recurrence.repeatsFromCompletion()) {
      return completionBasedScheduleCalculator.afterCurrentEvent(reminder)
    }
    val fromDateTime =
      reminder.schedule.eventDateTime?.let { dateTimeManager.reminderUtcToLocal(reminder, it) }?.plusMillis(1000L)
        ?: dateTimeManager.reminderNow(reminder)
    return strategy.calculateNextOccurrence(reminder, fromDateTime)
      ?.let { dateTimeManager.reminderLocalToUtc(reminder, it) }
  }

  companion object {
    private const val TAG = "SkipReminderUseCase"
  }
}
