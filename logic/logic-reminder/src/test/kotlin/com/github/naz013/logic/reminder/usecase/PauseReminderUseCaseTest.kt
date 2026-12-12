package com.github.naz013.logic.reminder.usecase

import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.logic.reminder.behavior.BehaviorStrategyResolverV2
import com.github.naz013.notification.NotificationApi
import com.github.naz013.scheduler.JobSchedulerApi
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.threeten.bp.LocalDateTime

class PauseReminderUseCaseTest {
  private val notificationApi = mockk<NotificationApi>(relaxed = true)
  private val jobScheduler = mockk<JobSchedulerApi>(relaxed = true)
  private val strategyResolver = mockk<BehaviorStrategyResolverV2> {
    every { resolve(any()) } returns mockk(relaxed = true)
  }
  private val useCase = PauseReminderUseCase(notificationApi, jobScheduler, mockk(relaxed = true), strategyResolver)

  private val reminder = ReminderV2(uuId = "r", schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 6, 1, 9, 0)))

  @Test
  fun `cancels the alarms and the notification`() = runTest {
    useCase(reminder)

    verify(exactly = 1) { jobScheduler.cancelReminder(reminder.uniqueId) }
    verify(exactly = 1) { notificationApi.cancel(reminder.uniqueId) }
  }

  @Test
  fun `keeps the alarms when paused for editing`() = runTest {
    useCase(reminder, keepAlarms = true)

    verify(exactly = 0) { jobScheduler.cancelReminder(any()) }
    verify(exactly = 1) { notificationApi.cancel(reminder.uniqueId) }
  }
}
