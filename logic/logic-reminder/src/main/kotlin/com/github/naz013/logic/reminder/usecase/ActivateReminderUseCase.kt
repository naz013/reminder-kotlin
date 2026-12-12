package com.github.naz013.logic.reminder.usecase

import com.github.naz013.domain.reminder.v2.LocationSettings
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.reminder.v2.alertOffsets
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.logging.Logger
import com.github.naz013.logic.reminder.behavior.BehaviorStrategyResolverV2
import com.github.naz013.logic.reminder.usecase.google.SaveReminderToGoogleCalendarUseCase
import com.github.naz013.logic.reminder.usecase.google.SaveReminderToGoogleTasksUseCase
import com.github.naz013.logic.reminder.work.CalculateReminderOccurrencesTask
import com.github.naz013.platform.SystemInfo
import com.github.naz013.repository.ReminderV2Repository
import com.github.naz013.scheduler.JobSchedulerApi
import com.github.naz013.workapi.WorkScheduler
import org.threeten.bp.temporal.ChronoUnit

/**
 * Activates a reminder based on its behavior strategy.
 */
class ActivateReminderUseCase(
  private val behaviorStrategyResolver: BehaviorStrategyResolverV2,
  // DeleteReminderUseCase holds ActivateChainedRemindersUseCase lazily to break the
  // Activate -> Delete -> ActivateChained -> Activate dependency cycle.
  private val deleteReminderUseCase: DeleteReminderUseCase,
  private val startLocationTrackingUseCase: StartLocationTrackingUseCase,
  private val saveReminderUseCase: SaveReminderUseCase,
  private val jobScheduler: JobSchedulerApi,
  private val updatePermanentReminderNotificationUseCase: UpdatePermanentReminderNotificationUseCase,
  private val saveReminderToGoogleTasksUseCase: SaveReminderToGoogleTasksUseCase,
  private val saveReminderToGoogleCalendarUseCase: SaveReminderToGoogleCalendarUseCase,
  private val workScheduler: WorkScheduler,
  private val systemInfo: SystemInfo,
  private val resolveChainedStartUseCase: ResolveChainedStartUseCase,
  private val pauseReminderUseCase: PauseReminderUseCase,
  private val reminderV2Repository: ReminderV2Repository,
) {

  @IgnorableReturnValue
  suspend operator fun invoke(
    reminder: ReminderV2,
    startAnyway: Boolean = false,
    skipGoogleTaskExport: Boolean = false,
  ): ReminderV2 {
    val resolved = resolveChainedStartUseCase(reminder)
    if (resolved.startAfterReminderId != null) {
      Logger.i(TAG, "Reminder id=${resolved.uuId} waits for id=${resolved.startAfterReminderId}, not scheduling.")
      val parked =
        resolved.copy(
          isActive = false,
          sync = resolved.sync.copy(syncState = SyncState.WaitingForUpload),
        )
      saveReminderUseCase(parked)
      pauseReminderUseCase(parked)
      return parked
    }
    return activate(resolved, startAnyway, skipGoogleTaskExport)
  }

  private suspend fun activate(
    reminder: ReminderV2,
    startAnyway: Boolean,
    skipGoogleTaskExport: Boolean,
  ): ReminderV2 {
    cancelOutdatedAlarms(reminder)
    val strategy = behaviorStrategyResolver.resolve(reminder)

    if (strategy.requiresBackgroundService(reminder) || !strategy.requiresTimeScheduling(reminder)) {
      if (!systemInfo.hasLocation) {
        deleteReminderUseCase(reminder)
        Logger.w(TAG, "Deleting location-based reminder id=${reminder.uuId} due to missing location module.")
        return reminder
      }
      Logger.d(TAG, "Activating reminder id=${reminder.uuId} without time scheduling.")
      val reminder =
        reminder.copy(
          isActive = true,
          isRemoved = false,
          eventCount = reminder.eventCount + 1,
          location = (reminder.location ?: LocationSettings()).copy(isNotificationShown = false, isLocked = false),
          sync = reminder.sync.copy(version = reminder.sync.version + 1, syncState = SyncState.WaitingForUpload),
        )
      saveReminderUseCase(reminder)
      startLocationTrackingUseCase(reminder)
      return reminder
    }

    if (strategy.requiresTimeScheduling(reminder) && reminder.places.isNotEmpty()) {
      val reminder =
        reminder.copy(
          isActive = true,
          isRemoved = false,
          eventCount = reminder.eventCount + 1,
          location = (reminder.location ?: LocationSettings()).copy(isNotificationShown = false, isLocked = false),
          sync = reminder.sync.copy(version = reminder.sync.version + 1, syncState = SyncState.WaitingForUpload),
        )
      saveReminderUseCase(reminder)
      if (jobScheduler.scheduleGpsDelay(reminder)) {
        Logger.d(TAG, "Scheduled GPS delay for reminder id=${reminder.uuId}.")
      } else {
        Logger.d(TAG, "Starting GPS tracking immediately for reminder id=${reminder.uuId}.")
        startLocationTrackingUseCase(reminder)
      }
      return reminder
    }

    if (strategy.canStartImmediately(reminder) || startAnyway) {
      Logger.d(TAG, "Starting reminder id=${reminder.uuId} immediately.")
      val reminder =
        reminder.copy(
          isActive = true,
          isRemoved = false,
          eventCount = reminder.eventCount + 1,
          sync = reminder.sync.copy(version = reminder.sync.version + 1, syncState = SyncState.WaitingForUpload),
        )
      saveReminderUseCase(reminder)
      updatePermanentReminderNotificationUseCase()
      jobScheduler.scheduleReminder(reminder)
      if (!skipGoogleTaskExport) {
        saveReminderToGoogleTasksUseCase(reminder)
      }
      saveReminderToGoogleCalendarUseCase(reminder)
      workScheduler.enqueue(CalculateReminderOccurrencesTask.prepareWorkRequest(reminder.uuId))
      return reminder
    } else {
      Logger.w(TAG, "Cannot start reminder id=${reminder.uuId} now, outdated eventTime=${reminder.schedule.eventDateTime}.")
      val reminder =
        reminder.copy(
          isActive = false,
          sync = reminder.sync.copy(version = reminder.sync.version + 1, syncState = SyncState.WaitingForUpload),
        )
      saveReminderUseCase(reminder)
      return reminder
    }
  }

  /**
   * Scheduling does not replace a repeat alarm, and does nothing for a time in the past, so alarms of a
   * schedule that is about to be overwritten have to be cancelled. An unchanged one keeps its snooze.
   */
  private suspend fun cancelOutdatedAlarms(reminder: ReminderV2) {
    val stored = reminderV2Repository.getById(reminder.uuId) ?: return
    if (!stored.hasSameAlarmsAs(reminder)) {
      jobScheduler.cancelReminder(stored.uniqueId)
    }
  }

  private fun ReminderV2.hasSameAlarmsAs(other: ReminderV2): Boolean =
    recurrence == other.recurrence &&
      places == other.places &&
      notification.alertOffsets().orEmpty() == other.notification.alertOffsets().orEmpty() &&
      schedule.eventDateTime?.truncatedTo(ChronoUnit.MINUTES) ==
      other.schedule.eventDateTime?.truncatedTo(ChronoUnit.MINUTES)

  companion object {
    private const val TAG = "ActivateReminderUseCase"
  }
}
