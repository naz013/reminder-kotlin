package com.github.naz013.scheduler

import com.github.naz013.domain.GoogleCalendarEvent
import com.github.naz013.domain.GoogleTask
import com.github.naz013.domain.reminder.v2.ReminderV2

interface JobSchedulerApi {

  fun scheduleBirthdaysCheck()

  fun cancelBirthdaysCheck()

  fun scheduleWorkflowRulesCheck()

  fun scheduleWorkflowUnacknowledgedCheck()

  fun scheduleWorkflowWifiPollCheck()

  fun scheduleRoutineRecurrenceResetCheck()

  fun scheduleGoogleCalendarScanFallbackCheck()

  fun scheduleHabitNudge(habitId: String, triggerAtMillis: Long)

  fun cancelHabitNudge(habitId: String)

  fun scheduleBirthdayPermanent()

  fun cancelBirthdayPermanent()

  fun scheduleAutoBackup()

  fun cancelDailyBirthday()

  fun scheduleDailyBirthday()

  fun scheduleReminderRepeat(
    reminderV2: ReminderV2,
    repeatCount: Int,
  ): Boolean

  /** Snooze: replaces all remaining pre-event alerts. */
  fun scheduleReminderDelay(
    minutes: Int,
    uuId: String,
    requestCode: Int,
  )

  fun scheduleReminderDelay(
    millis: Long,
    uuId: String,
    requestCode: Int,
    continueAlerts: Boolean = true,
  )

  fun scheduleGpsDelay(reminderV2: ReminderV2): Boolean

  fun scheduleReminder(reminderV2: ReminderV2?)

  /** Schedules the pre-event or main alert that follows the one which has just fired, if any. */
  fun scheduleNextReminderAlert(reminderV2: ReminderV2)

  fun cancelReminder(requestCode: Int)

  fun scheduleSaveNewTask(
    googleTask: GoogleTask,
    uuId: String,
  )

  fun scheduleTaskDone(
    googleTask: GoogleTask,
    uuId: String,
  )

  fun scheduleGoogleCalendarEvent(event: GoogleCalendarEvent)

  fun cancelGoogleCalendarEvent(requestCode: Int)
}
