package com.github.naz013.logic.notificationaction.reminder

import com.github.naz013.analytics.AnalyticsEventSender
import com.github.naz013.analytics.Feature
import com.github.naz013.analytics.FeatureUsedEvent
import com.github.naz013.common.TextProvider
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.reminder.v2.NotificationSettings
import com.github.naz013.domain.reminder.v2.ReminderNotificationCategory
import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.logging.Logger
import com.github.naz013.logic.notificationaction.DoNotDisturbManager
import com.github.naz013.logic.notificationaction.DoNotDisturbPreferences
import com.github.naz013.logic.notificationaction.ForegroundStateTracker
import com.github.naz013.logic.notificationaction.InAppAlert
import com.github.naz013.logic.notificationaction.InAppAlertAction
import com.github.naz013.logic.notificationaction.InAppAlertBus
import com.github.naz013.logic.notificationaction.InAppAlertDomain
import com.github.naz013.logic.notificationaction.InAppAlertPreferences
import com.github.naz013.logic.notificationaction.PhoneCallStateProvider
import com.github.naz013.logic.notificationaction.SnoozePickerLauncher
import com.github.naz013.logic.reminder.ReminderPreferences
import com.github.naz013.logic.reminder.query.ResolveReminderV2NotificationSettingsUseCase
import com.github.naz013.logic.workflow.WorkflowTriggerRunner
import com.github.naz013.repository.ReminderV2Repository
import com.github.naz013.scheduler.JobSchedulerApi
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.icon.DrawableCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.threeten.bp.LocalDateTime

class ReminderActionProcessor(
  private val dispatcherProvider: DispatcherProvider,
  private val alertHandlerFactory: ReminderAlertHandlerFactory,
  private val completeSnoozeFactory: ReminderCompleteSnoozeFactory,
  private val reminderV2Repository: ReminderV2Repository,
  private val doNotDisturbPreferences: DoNotDisturbPreferences,
  private val doNotDisturbManager: DoNotDisturbManager,
  private val dateTimeManager: DateTimeManager,
  private val jobScheduler: JobSchedulerApi,
  private val phoneCallStateProvider: PhoneCallStateProvider,
  private val analyticsEventSender: AnalyticsEventSender,
  private val workflowTriggerRunner: WorkflowTriggerRunner,
  private val resolveReminderV2NotificationSettingsUseCase: ResolveReminderV2NotificationSettingsUseCase,
  private val inAppAlertBus: InAppAlertBus,
  private val foregroundStateTracker: ForegroundStateTracker,
  private val inAppAlertPreferences: InAppAlertPreferences,
  private val textProvider: TextProvider,
  private val reminderPreferences: ReminderPreferences,
  private val snoozePickerLauncher: SnoozePickerLauncher,
) {
  private val scope = CoroutineScope(dispatcherProvider.default())

  fun snooze(id: String) {
    Logger.i(TAG, "Snoozing reminder: $id")
    scope.launch {
      val reminder = reminderV2Repository.getById(id) ?: return@launch
      withContext(dispatcherProvider.main()) {
        completeSnoozeFactory.createSnooze().handle(reminder)
      }
    }
  }

  fun openSnoozePicker(id: String) {
    Logger.i(TAG, "Opening snooze picker for reminder: $id")
    snoozePickerLauncher.launch(id)
  }

  fun complete(id: String) {
    Logger.i(TAG, "Completing reminder: $id")
    scope.launch {
      val reminder = reminderV2Repository.getById(id) ?: return@launch
      jobScheduler.cancelReminder(reminder.uniqueId)
      withContext(dispatcherProvider.main()) {
        completeSnoozeFactory.createComplete().handle(reminder)
      }
      workflowTriggerRunner.onReminderCompleted(id)
    }
  }

  /**
   * @param repeatCount how many times this specific firing has already re-alerted (0 for the
   * original fire). Once it reaches [ReminderPreferences.escalateAfterRepeats], delivery is
   * escalated - forced past Do Not Disturb, at max priority, waking the screen - since the whole
   * point of a repeat that's gone unacknowledged this many times is to stop being ignorable.
   * [ReminderV2.isCritical] reminders skip that grace period entirely: every fire is escalated
   * from the start, and they always repeat up to at least [CRITICAL_MIN_REPEAT_COUNT] times
   * regardless of [ReminderPreferences.maxRepeatCount] or the resolved notification hierarchy.
   *
   * @param continueAlerts false when a snooze is firing, because snoozing drops the remaining
   * pre-event alerts. Repeats never advance the alert sequence, the original fire already did.
   */
  fun process(
    id: String,
    repeatCount: Int = 0,
    continueAlerts: Boolean = true,
  ) {
    Logger.i(TAG, "Going to process reminder: $id, repeatCount=$repeatCount")
    scope.launch {
      val reminder = reminderV2Repository.getById(id) ?: return@launch
      val scheduleNextAlert = continueAlerts && repeatCount == 0
      val resolved = resolveReminderV2NotificationSettingsUseCase(reminder)
      val isEscalated = repeatCount > 0 && repeatCount >= reminderPreferences.escalateAfterRepeats
      val effective =
        when {
          reminder.isCritical -> criticalize(resolved)
          isEscalated -> escalate(resolved)
          else -> resolved
        }
      val priority = effective.priority.ordinal
      if (!effective.bypassDoNotDisturb && doNotDisturbManager.applyDoNotDisturb(priority)) {
        if (doNotDisturbPreferences.doNotDisturbAction == 0) {
          val delayTime =
            dateTimeManager.millisToEndDnd(
              doNotDisturbPreferences.doNotDisturbFrom,
              doNotDisturbPreferences.doNotDisturbTo,
              LocalDateTime.now().minusMinutes(1),
            )
          if (delayTime > 0) {
            Logger.i(TAG, "Delaying reminder id=${reminder.uuId} for $delayTime ms due to DND")
            jobScheduler.scheduleReminderDelay(delayTime, id, reminder.uniqueId, continueAlerts)
          } else if (scheduleNextAlert) {
            jobScheduler.scheduleNextReminderAlert(reminder)
          }
        } else {
          Logger.w(TAG, "Skipping reminder id=${reminder.uuId} due to DND settings")
          if (scheduleNextAlert) jobScheduler.scheduleNextReminderAlert(reminder)
        }
      } else {
        val canShowWindow = !phoneCallStateProvider.isPhoneCallActive()
        analyticsEventSender.send(FeatureUsedEvent(Feature.REMINDER))
        val handler = alertHandlerFactory.create(canShowWindow, effective)
        Logger.d(TAG, "Processing reminder id=${reminder.uuId} with handler $handler")
        // Before showing the notification, so that any user action on it cancels this alarm too.
        if (scheduleNextAlert) jobScheduler.scheduleNextReminderAlert(reminder)
        withContext(dispatcherProvider.main()) {
          handler.handle(reminder)
          if (foregroundStateTracker.isForeground.value && inAppAlertPreferences.isInAppAlertBannerEnabled) {
            inAppAlertBus.show(buildInAppAlert(reminder))
          }
        }
        reminderV2Repository.save(reminder.copy(lastShownAt = dateTimeManager.localToUtc(LocalDateTime.now())))
        val maxRepeatCount =
          if (reminder.isCritical) {
            maxOf(reminderPreferences.maxRepeatCount, CRITICAL_MIN_REPEAT_COUNT)
          } else {
            reminderPreferences.maxRepeatCount
          }
        if (effective.repeatNotification && repeatCount < maxRepeatCount) {
          Logger.d(TAG, "Scheduling repeat #${repeatCount + 1} for reminder id=${reminder.uuId}")
          jobScheduler.scheduleReminderRepeat(reminder, repeatCount + 1)
        }
      }
    }
  }

  private fun escalate(settings: NotificationSettings): NotificationSettings =
    settings.copy(
      bypassDoNotDisturb = true,
      wakeScreen = true,
      priority = ReminderPriority.HIGHEST,
    )

  /** Forces the alarm-clock-style preset for [ReminderV2.isCritical] reminders, overriding
   * whatever the Settings/Group/Reminder notification hierarchy resolved to - a critical
   * reminder must not be silently defanged by an inherited override. */
  private fun criticalize(settings: NotificationSettings): NotificationSettings =
    settings.copy(
      bypassDoNotDisturb = true,
      wakeScreen = true,
      priority = ReminderPriority.HIGHEST,
      category = ReminderNotificationCategory.ALARM,
      repeatNotification = true,
    )

  /** Mirrors [com.elementary.tasks.core.services.action.reminder.process.ReminderNotificationHandler]'s
   *  content/actions so the banner reads the same as the system notification it accompanies. */
  private fun buildInAppAlert(reminder: ReminderV2): InAppAlert {
    val actions =
      mutableListOf(
        InAppAlertAction(
          iconRes = DrawableCatalog.Fluent.Checkmark,
          label = textProvider.getText(R.string.ok),
          onClick = { complete(reminder.uuId) },
        ),
      )
    if (reminder.places.isEmpty()) {
      actions +=
        InAppAlertAction(
          iconRes = DrawableCatalog.Fluent.Snooze,
          label = textProvider.getText(R.string.acc_button_snooze),
          onClick = { snooze(reminder.uuId) },
        )
      actions +=
        InAppAlertAction(
          iconRes = DrawableCatalog.Fluent.AlertSnooze,
          label = textProvider.getText(R.string.action_snooze_picker),
          onClick = { openSnoozePicker(reminder.uuId) },
        )
    }
    return InAppAlert(
      alertId = reminder.uuId,
      domain = InAppAlertDomain.REMINDER,
      title = reminder.summary,
      text = null,
      iconRes = DrawableCatalog.Fluent.Alert,
      actions = actions,
    )
  }

  companion object {
    private const val TAG = "ReminderActionProcessor"

    /** Critical reminders always get at least this many re-alerts, even if the user has turned
     * the global repeat cap down. */
    private const val CRITICAL_MIN_REPEAT_COUNT = 10
  }
}
