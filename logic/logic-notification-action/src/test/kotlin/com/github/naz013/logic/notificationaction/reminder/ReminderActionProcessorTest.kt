package com.github.naz013.logic.notificationaction.reminder

import com.github.naz013.analytics.AnalyticsEventSender
import com.github.naz013.common.TextProvider
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.reminder.v2.LockScreenVisibility
import com.github.naz013.domain.reminder.v2.NotificationSettings
import com.github.naz013.domain.reminder.v2.ReminderNotificationCategory
import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.logic.notificationaction.ActionHandler
import com.github.naz013.logic.notificationaction.DoNotDisturbManager
import com.github.naz013.logic.notificationaction.DoNotDisturbPreferences
import com.github.naz013.logic.notificationaction.ForegroundStateTracker
import com.github.naz013.logic.notificationaction.InAppAlert
import com.github.naz013.logic.notificationaction.InAppAlertBus
import com.github.naz013.logic.notificationaction.SnoozePickerLauncher
import com.github.naz013.logic.notificationaction.InAppAlertPreferences
import com.github.naz013.logic.notificationaction.PhoneCallStateProvider
import com.github.naz013.logic.reminder.ReminderPreferences
import com.github.naz013.logic.reminder.query.ResolveReminderV2NotificationSettingsUseCase
import com.github.naz013.logic.workflow.WorkflowTriggerRunner
import com.github.naz013.repository.ReminderV2Repository
import com.github.naz013.scheduler.JobSchedulerApi
import com.github.naz013.testing.mockDispatcherProvider
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDateTime

class ReminderActionProcessorTest {
  private val alertHandlerFactory = mockk<ReminderAlertHandlerFactory>()
  private val completeSnoozeFactory = mockk<ReminderCompleteSnoozeFactory>(relaxed = true)
  private val reminderV2Repository = mockk<ReminderV2Repository>()
  private val doNotDisturbPreferences = mockk<DoNotDisturbPreferences>(relaxed = true)
  private val doNotDisturbManager = mockk<DoNotDisturbManager>()
  private val dateTimeManager = mockk<DateTimeManager>()
  private val jobScheduler = mockk<JobSchedulerApi>(relaxed = true)
  private val phoneCallStateProvider = mockk<PhoneCallStateProvider>()
  private val analyticsEventSender = mockk<AnalyticsEventSender>(relaxed = true)
  private val workflowTriggerRunner = mockk<WorkflowTriggerRunner>(relaxed = true)
  private val resolveReminderV2NotificationSettingsUseCase = mockk<ResolveReminderV2NotificationSettingsUseCase>()
  private val inAppAlertBus = mockk<InAppAlertBus>(relaxed = true)
  private val foregroundStateTracker = mockk<ForegroundStateTracker>()
  private val inAppAlertPreferences = mockk<InAppAlertPreferences>(relaxed = true)
  private val textProvider = mockk<TextProvider>(relaxed = true)
  private val reminderPreferences = mockk<ReminderPreferences>(relaxed = true)
  private val snoozePickerLauncher = mockk<SnoozePickerLauncher>(relaxed = true)
  private val handler = mockk<ActionHandler<ReminderV2>>(relaxed = true)

  private lateinit var processor: ReminderActionProcessor

  private val reminder = ReminderV2(uuId = "1", schedule = ReminderSchedule(startDateTime = LocalDateTime.now()))

  private fun notificationSettings(
    priority: ReminderPriority = ReminderPriority.NORMAL,
    bypassDoNotDisturb: Boolean = false,
    repeatNotification: Boolean = false,
  ) = NotificationSettings(
    priority = priority,
    bypassDoNotDisturb = bypassDoNotDisturb,
    repeatNotification = repeatNotification,
    category = ReminderNotificationCategory.DEFAULT,
    lockScreenVisibility = LockScreenVisibility.PRIVATE,
  )

  @Before
  fun setUp() {
    coEvery { reminderV2Repository.getById("1") } returns reminder
    coEvery { reminderV2Repository.save(any()) } returns Unit
    every { dateTimeManager.localToUtc(any()) } returns LocalDateTime.now()
    every { alertHandlerFactory.create(any(), any()) } returns handler
    every { phoneCallStateProvider.isPhoneCallActive() } returns false
    every { foregroundStateTracker.isForeground } returns MutableStateFlow(false)
    every { inAppAlertPreferences.isInAppAlertBannerEnabled } returns true
    every { reminderPreferences.maxRepeatCount } returns 10
    every { reminderPreferences.escalateAfterRepeats } returns 3

    processor = ReminderActionProcessor(
      dispatcherProvider = mockDispatcherProvider(),
      alertHandlerFactory = alertHandlerFactory,
      completeSnoozeFactory = completeSnoozeFactory,
      reminderV2Repository = reminderV2Repository,
      doNotDisturbPreferences = doNotDisturbPreferences,
      doNotDisturbManager = doNotDisturbManager,
      dateTimeManager = dateTimeManager,
      jobScheduler = jobScheduler,
      phoneCallStateProvider = phoneCallStateProvider,
      analyticsEventSender = analyticsEventSender,
      workflowTriggerRunner = workflowTriggerRunner,
      resolveReminderV2NotificationSettingsUseCase = resolveReminderV2NotificationSettingsUseCase,
      inAppAlertBus = inAppAlertBus,
      foregroundStateTracker = foregroundStateTracker,
      inAppAlertPreferences = inAppAlertPreferences,
      textProvider = textProvider,
      reminderPreferences = reminderPreferences,
      snoozePickerLauncher = snoozePickerLauncher,
    )
  }

  @Test
  fun `process suppresses the notification during quiet hours when bypassDoNotDisturb is off`() =
    runTest {
      val settings = notificationSettings(bypassDoNotDisturb = false)
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns true
      every { doNotDisturbPreferences.doNotDisturbAction } returns 1

      processor.process("1")

      coVerify(exactly = 0) { handler.handle(any()) }
    }

  @Test
  fun `process still shows the notification during quiet hours when bypassDoNotDisturb is on`() =
    runTest {
      val settings = notificationSettings(bypassDoNotDisturb = true)
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns true

      processor.process("1")

      coVerify(exactly = 1) { handler.handle(reminder) }
    }

  @Test
  fun `process builds the handler with the resolved notification settings`() =
    runTest {
      val settings = notificationSettings(priority = ReminderPriority.HIGH)
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false

      processor.process("1")

      coVerify(exactly = 1) { alertHandlerFactory.create(any(), settings) }
    }

  @Test
  fun `process does not emit an in-app alert when the app is backgrounded`() =
    runTest {
      val settings = notificationSettings()
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false
      every { foregroundStateTracker.isForeground } returns MutableStateFlow(false)

      processor.process("1")

      verify(exactly = 0) { inAppAlertBus.show(any()) }
    }

  @Test
  fun `process emits an in-app alert when the app is foregrounded`() =
    runTest {
      val settings = notificationSettings()
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false
      every { foregroundStateTracker.isForeground } returns MutableStateFlow(true)

      processor.process("1")

      verify(exactly = 1) { inAppAlertBus.show(any()) }
    }

  @Test
  fun `in-app alert banner offers a snooze picker action that opens the picker`() =
    runTest {
      val settings = notificationSettings()
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false
      every { foregroundStateTracker.isForeground } returns MutableStateFlow(true)
      val alert = slot<InAppAlert>()
      every { inAppAlertBus.show(capture(alert)) } returns Unit

      processor.process("1")
      alert.captured.actions.last().onClick()

      assertEquals(3, alert.captured.actions.size)
      verify(exactly = 1) { snoozePickerLauncher.launch(reminder.uuId) }
    }

  @Test
  fun `openSnoozePicker delegates to the launcher`() {
    processor.openSnoozePicker("abc")

    verify(exactly = 1) { snoozePickerLauncher.launch("abc") }
  }

  @Test
  fun `process does not emit an in-app alert when the in-app banner setting is disabled`() =
    runTest {
      val settings = notificationSettings()
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false
      every { foregroundStateTracker.isForeground } returns MutableStateFlow(true)
      every { inAppAlertPreferences.isInAppAlertBannerEnabled } returns false

      processor.process("1")

      verify(exactly = 0) { inAppAlertBus.show(any()) }
    }

  @Test
  fun `process does not emit an in-app alert when quiet hours suppress the notification`() =
    runTest {
      val settings = notificationSettings(bypassDoNotDisturb = false)
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns true
      every { doNotDisturbPreferences.doNotDisturbAction } returns 1
      every { foregroundStateTracker.isForeground } returns MutableStateFlow(true)

      processor.process("1")

      verify(exactly = 0) { inAppAlertBus.show(any()) }
    }

  @Test
  fun `process schedules a repeat when repeat notification is enabled and under the cap`() =
    runTest {
      val settings = notificationSettings(repeatNotification = true)
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false

      processor.process("1", repeatCount = 2)

      coVerify(exactly = 1) { jobScheduler.scheduleReminderRepeat(reminder, 3) }
    }

  @Test
  fun `process does not schedule a repeat once the max repeat count is reached`() =
    runTest {
      val settings = notificationSettings(repeatNotification = true)
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false
      every { reminderPreferences.maxRepeatCount } returns 3

      processor.process("1", repeatCount = 3)

      coVerify(exactly = 0) { jobScheduler.scheduleReminderRepeat(any(), any()) }
    }

  @Test
  fun `process does not schedule a repeat when repeat notification is disabled`() =
    runTest {
      val settings = notificationSettings(repeatNotification = false)
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false

      processor.process("1", repeatCount = 1)

      coVerify(exactly = 0) { jobScheduler.scheduleReminderRepeat(any(), any()) }
    }

  @Test
  fun `process escalates delivery once the escalation threshold is reached`() =
    runTest {
      val settings = notificationSettings(priority = ReminderPriority.NORMAL, bypassDoNotDisturb = false)
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { reminderPreferences.escalateAfterRepeats } returns 3
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false

      processor.process("1", repeatCount = 3)

      coVerify(exactly = 1) {
        alertHandlerFactory.create(
          any(),
          match {
            it.bypassDoNotDisturb && it.wakeScreen && it.priority == ReminderPriority.HIGHEST
          },
        )
      }
    }

  @Test
  fun `process below the escalation threshold does not alter the resolved settings`() =
    runTest {
      val settings = notificationSettings(priority = ReminderPriority.NORMAL, bypassDoNotDisturb = false)
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { reminderPreferences.escalateAfterRepeats } returns 3
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false

      processor.process("1", repeatCount = 2)

      coVerify(exactly = 1) { alertHandlerFactory.create(any(), settings) }
    }

  @Test
  fun `process breaks through do not disturb once escalated even though the base settings do not bypass it`() =
    runTest {
      val settings = notificationSettings(bypassDoNotDisturb = false)
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns settings
      every { reminderPreferences.escalateAfterRepeats } returns 1
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns true

      processor.process("1", repeatCount = 1)

      coVerify(exactly = 1) { handler.handle(reminder) }
    }

  @Test
  fun `process forces the critical preset on a critical reminder from the very first fire`() =
    runTest {
      val criticalReminder = reminder.copy(isCritical = true)
      coEvery { reminderV2Repository.getById("1") } returns criticalReminder
      val settings = notificationSettings(priority = ReminderPriority.NORMAL, bypassDoNotDisturb = false)
      coEvery { resolveReminderV2NotificationSettingsUseCase(criticalReminder) } returns settings
      every { reminderPreferences.escalateAfterRepeats } returns 3

      processor.process("1", repeatCount = 0)

      coVerify(exactly = 1) {
        alertHandlerFactory.create(
          any(),
          match {
            it.bypassDoNotDisturb &&
              it.wakeScreen &&
              it.priority == ReminderPriority.HIGHEST &&
              it.category == ReminderNotificationCategory.ALARM &&
              it.repeatNotification
          },
        )
      }
    }

  @Test
  fun `process never suppresses a critical reminder for do not disturb`() =
    runTest {
      val criticalReminder = reminder.copy(isCritical = true)
      coEvery { reminderV2Repository.getById("1") } returns criticalReminder
      coEvery { resolveReminderV2NotificationSettingsUseCase(criticalReminder) } returns notificationSettings()

      processor.process("1")

      coVerify(exactly = 1) { handler.handle(criticalReminder) }
      coVerify(exactly = 0) { doNotDisturbManager.applyDoNotDisturb(any(), any()) }
    }

  @Test
  fun `process keeps repeating a critical reminder even when the resolved settings disable repeats`() =
    runTest {
      val criticalReminder = reminder.copy(isCritical = true)
      coEvery { reminderV2Repository.getById("1") } returns criticalReminder
      coEvery { resolveReminderV2NotificationSettingsUseCase(criticalReminder) } returns
        notificationSettings(repeatNotification = false)
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false

      processor.process("1", repeatCount = 4)

      coVerify(exactly = 1) { jobScheduler.scheduleReminderRepeat(criticalReminder, 5) }
    }

  @Test
  fun `process keeps repeating a critical reminder past the global max repeat count`() =
    runTest {
      val criticalReminder = reminder.copy(isCritical = true)
      coEvery { reminderV2Repository.getById("1") } returns criticalReminder
      coEvery { resolveReminderV2NotificationSettingsUseCase(criticalReminder) } returns
        notificationSettings(repeatNotification = true)
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false
      every { reminderPreferences.maxRepeatCount } returns 2

      processor.process("1", repeatCount = 5)

      coVerify(exactly = 1) { jobScheduler.scheduleReminderRepeat(criticalReminder, 6) }
    }

  @Test
  fun `process stops repeating a critical reminder once its own minimum repeat count is reached`() =
    runTest {
      val criticalReminder = reminder.copy(isCritical = true)
      coEvery { reminderV2Repository.getById("1") } returns criticalReminder
      coEvery { resolveReminderV2NotificationSettingsUseCase(criticalReminder) } returns
        notificationSettings(repeatNotification = true)
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false

      processor.process("1", repeatCount = 10)

      coVerify(exactly = 0) { jobScheduler.scheduleReminderRepeat(any(), any()) }
    }

  @Test
  fun `process schedules the next pre-event alert when the notification is shown`() =
    runTest {
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns notificationSettings()
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false

      processor.process("1")

      verify(exactly = 1) { jobScheduler.scheduleNextReminderAlert(reminder) }
    }

  @Test
  fun `process schedules the next pre-event alert before handing the notification over`() =
    runTest {
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns notificationSettings()
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false

      processor.process("1")

      coVerifyOrder {
        jobScheduler.scheduleNextReminderAlert(reminder)
        handler.handle(reminder)
      }
    }

  @Test
  fun `process schedules the next pre-event alert when do not disturb skips the notification`() =
    runTest {
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns notificationSettings()
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns true
      every { doNotDisturbPreferences.doNotDisturbAction } returns 1

      processor.process("1")

      verify(exactly = 1) { jobScheduler.scheduleNextReminderAlert(reminder) }
    }

  @Test
  fun `process delays a do not disturb reminder with continueAlerts and does not schedule the next alert yet`() =
    runTest {
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns notificationSettings()
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns true
      every { doNotDisturbPreferences.doNotDisturbAction } returns 0
      every { dateTimeManager.millisToEndDnd(any(), any(), any()) } returns 60_000L

      processor.process("1")

      verify(exactly = 1) { jobScheduler.scheduleReminderDelay(60_000L, "1", reminder.uniqueId, true) }
      verify(exactly = 0) { jobScheduler.scheduleNextReminderAlert(any()) }
    }

  @Test
  fun `process schedules the next pre-event alert when the do not disturb delay has already ended`() =
    runTest {
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns notificationSettings()
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns true
      every { doNotDisturbPreferences.doNotDisturbAction } returns 0
      every { dateTimeManager.millisToEndDnd(any(), any(), any()) } returns 0L

      processor.process("1")

      verify(exactly = 0) { jobScheduler.scheduleReminderDelay(any<Long>(), any(), any(), any()) }
      verify(exactly = 1) { jobScheduler.scheduleNextReminderAlert(reminder) }
    }

  @Test
  fun `process passes continueAlerts false through a do not disturb delay during a snooze`() =
    runTest {
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns notificationSettings()
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns true
      every { doNotDisturbPreferences.doNotDisturbAction } returns 0
      every { dateTimeManager.millisToEndDnd(any(), any(), any()) } returns 60_000L

      processor.process("1", continueAlerts = false)

      verify(exactly = 1) { jobScheduler.scheduleReminderDelay(60_000L, "1", reminder.uniqueId, false) }
      verify(exactly = 0) { jobScheduler.scheduleNextReminderAlert(any()) }
    }

  @Test
  fun `process does not schedule the next pre-event alert for a repeat firing`() =
    runTest {
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns notificationSettings()
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false

      processor.process("1", repeatCount = 2)

      verify(exactly = 0) { jobScheduler.scheduleNextReminderAlert(any()) }
    }

  @Test
  fun `process does not schedule the next pre-event alert for a snooze firing`() =
    runTest {
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns notificationSettings()
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns false

      processor.process("1", continueAlerts = false)

      coVerify(exactly = 1) { handler.handle(reminder) }
      verify(exactly = 0) { jobScheduler.scheduleNextReminderAlert(any()) }
    }

  @Test
  fun `process does not schedule the next pre-event alert for a snooze firing skipped by do not disturb`() =
    runTest {
      coEvery { resolveReminderV2NotificationSettingsUseCase(reminder) } returns notificationSettings()
      every { doNotDisturbManager.applyDoNotDisturb(any(), any()) } returns true
      every { doNotDisturbPreferences.doNotDisturbAction } returns 1

      processor.process("1", continueAlerts = false)

      verify(exactly = 0) { jobScheduler.scheduleNextReminderAlert(any()) }
    }
}
