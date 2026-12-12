package com.github.naz013.logic.reminder.usecase

import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.logic.reminder.behavior.BehaviorStrategyResolverV2
import com.github.naz013.scheduler.JobSchedulerApi
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.threeten.bp.LocalDateTime

class ResumeReminderUseCaseTest {
  private val jobScheduler = mockk<JobSchedulerApi>(relaxed = true)
  private val strategyResolver = mockk<BehaviorStrategyResolverV2> {
    every { resolve(any()) } returns mockk(relaxed = true)
  }
  private val useCase = ResumeReminderUseCase(jobScheduler, strategyResolver, mockk(relaxed = true))

  @Test
  fun `leaves a pending snooze alarm in place for a time-based reminder`() = runTest {
    val reminder = ReminderV2(
      uuId = "r",
      isActive = true,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 6, 1, 9, 0)),
    )

    useCase(reminder)

    verify(exactly = 0) { jobScheduler.scheduleReminder(any()) }
  }
}
