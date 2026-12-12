package com.github.naz013.logic.reminder.usecase

import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.reminder.v2.repeatsFromCompletion
import com.github.naz013.logging.Logger
import com.github.naz013.logic.reminder.behavior.BehaviorStrategyResolverV2
import com.github.naz013.logic.reminder.behavior.ReminderBehaviorStrategyV2
import com.github.naz013.logic.reminder.reminderLocalToUtc
import com.github.naz013.logic.reminder.reminderNow
import com.github.naz013.logic.reminder.reminderUtcToLocal
import com.github.naz013.logic.reminder.scheduling.CompletionBasedScheduleCalculator
import com.github.naz013.scheduler.JobSchedulerApi
import org.threeten.bp.LocalDateTime

/**
 * Completes the reminder by either scheduling the next occurrence or deactivating it.
 */
class CompleteReminderUseCase(
  private val strategyResolver: BehaviorStrategyResolverV2,
  private val deactivateReminderUseCase: DeactivateReminderUseCase,
  private val dateTimeManager: DateTimeManager,
  private val activateReminderUseCase: ActivateReminderUseCase,
  private val addReminderToHistoryUseCase: AddReminderToHistoryUseCase,
  private val jobScheduler: JobSchedulerApi,
  private val activateChainedRemindersUseCase: ActivateChainedRemindersUseCase,
  private val completionBasedScheduleCalculator: CompletionBasedScheduleCalculator,
) {
  @IgnorableReturnValue
  suspend operator fun invoke(reminder: ReminderV2): ReminderV2 {
    val reminder = reminder.copy(notification = reminder.notification.copy(delayMinutes = 0), lastShownAt = null)
    // Every completion path (Agenda list, multiselect bulk-complete, workflow auto-complete, the
    // notification action) must go through here, so this is the one place that reliably cancels
    // a still-pending repeat/escalation alarm - without it, completing a reminder that's mid-loop
    // leaves it re-alerting after it's already been marked done.
    jobScheduler.cancelReminder(reminder.uniqueId)
    val strategy = strategyResolver.resolve(reminder)
    Logger.v(TAG, "Completing reminder id=${reminder.uuId} with strategy=$strategy")
    addReminderToHistoryUseCase(reminder)
    val completed = if (strategy.canSkip(reminder)) {
      val nextEventDateTime = nextEventDateTime(reminder, strategy)
      if (nextEventDateTime == null) {
        Logger.i(TAG, "No next occurrence found, deactivating reminder id=${reminder.uuId}")
        deactivateReminderUseCase(reminder)
      } else {
        Logger.i(TAG, "Scheduling next occurrence for reminder id=${reminder.uuId} at UTC $nextEventDateTime")
        val reminder =
          reminder.copy(
            schedule = reminder.schedule.copy(
              eventDateTime = nextEventDateTime,
            ),
            eventCount = reminder.eventCount + 1,
          )
        activateReminderUseCase(reminder)
      }
    } else {
      Logger.i(TAG, "Going to deactivate reminder id=${reminder.uuId}")
      deactivateReminderUseCase(reminder)
    }
    activateChainedRemindersUseCase(reminder.uuId)
    return completed
  }

  /** UTC time of the next occurrence, or null when the reminder has none left. */
  private fun nextEventDateTime(
    reminder: ReminderV2,
    strategy: ReminderBehaviorStrategyV2,
  ): LocalDateTime? {
    if (reminder.recurrence.repeatsFromCompletion()) {
      return completionBasedScheduleCalculator(reminder)
    }
    val fromDateTime =
      reminder.schedule.eventDateTime?.let { dateTimeManager.reminderUtcToLocal(reminder, it) }
        ?: dateTimeManager.reminderNow(reminder)
    return strategy.calculateNextOccurrence(reminder, fromDateTime)
      ?.let { dateTimeManager.reminderLocalToUtc(reminder, it) }
  }

  companion object {
    private const val TAG = "CompleteReminderUseCase"
  }
}
