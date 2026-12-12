package com.github.naz013.logic.reminder.usecase

import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.datecalc.NowDateTimeProvider
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.logic.reminder.behavior.BehaviorStrategyResolverV2
import com.github.naz013.logic.reminder.behavior.ReminderBehaviorStrategyV2
import com.github.naz013.logic.reminder.scheduling.CompletionBasedScheduleCalculator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.threeten.bp.Instant
import org.threeten.bp.LocalDateTime
import java.util.TimeZone

/** Device zone America/New_York. "Now" is Monday 2025-01-06 05:00 New York (10:00Z). */
class SkipReminderUseCaseTest {
  private val originalZone: TimeZone = TimeZone.getDefault()
  private val nowProvider = mockk<NowDateTimeProvider>()
  private val strategyResolver = mockk<BehaviorStrategyResolverV2>()
  private val strategy = mockk<ReminderBehaviorStrategyV2>()
  private val activateReminderUseCase = mockk<ActivateReminderUseCase>(relaxed = true)
  private lateinit var dateTimeManager: DateTimeManager
  private lateinit var useCase: SkipReminderUseCase

  @Before
  fun setUp() {
    TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
    every { nowProvider.nowDateTime() } returns LocalDateTime.of(2025, 1, 6, 5, 0)
    every { nowProvider.nowInstant() } returns Instant.parse("2025-01-06T10:00:00Z")
    dateTimeManager = DateTimeManager(nowProvider, mockk(relaxed = true))
    every { strategyResolver.resolve(any()) } returns strategy
    every { strategy.canSkip(any()) } returns true
    coEvery { activateReminderUseCase(any(), any(), any()) } answers { firstArg() }
    useCase = SkipReminderUseCase(
      strategyResolver = strategyResolver,
      activateReminderUseCase = activateReminderUseCase,
      dateTimeManager = dateTimeManager,
      completionBasedScheduleCalculator = CompletionBasedScheduleCalculator(dateTimeManager),
    )
  }

  @After
  fun tearDown() {
    TimeZone.setDefault(originalZone)
  }

  private fun reminder(event: LocalDateTime, recurrence: RecurrenceRule) = ReminderV2(
    uuId = "skip-1",
    recurrence = recurrence,
    schedule = ReminderSchedule(startDateTime = event, eventDateTime = event),
  )

  @Test
  fun `skipping an overdue completion-based reminder moves it to the first interval still in the future`() =
    runTest {
      val overdue = LocalDateTime.of(2025, 1, 1, 14, 0)
      val rule = RecurrenceRule.Daily(repeatInterval = 3 * DAY, repeatFromCompletion = true)
      val captured = slot<ReminderV2>()
      coEvery { activateReminderUseCase(capture(captured), any(), any()) } answers { firstArg() }

      useCase(reminder(overdue, rule))

      assertEquals(LocalDateTime.of(2025, 1, 7, 14, 0), captured.captured.schedule.eventDateTime)
    }

  @Test
  fun `skipping a future completion-based reminder moves one interval from its scheduled event`() =
    runTest {
      val future = LocalDateTime.of(2025, 1, 9, 14, 0)
      val rule = RecurrenceRule.Daily(repeatInterval = 3 * DAY, repeatFromCompletion = true)
      val captured = slot<ReminderV2>()
      coEvery { activateReminderUseCase(capture(captured), any(), any()) } answers { firstArg() }

      useCase(reminder(future, rule))

      assertEquals(LocalDateTime.of(2025, 1, 12, 14, 0), captured.captured.schedule.eventDateTime)
    }

  @Test
  fun `skipping a completion-based reminder increments its event count`() =
    runTest {
      val captured = slot<ReminderV2>()
      coEvery { activateReminderUseCase(capture(captured), any(), any()) } answers { firstArg() }
      val rule = RecurrenceRule.Daily(repeatInterval = DAY, repeatFromCompletion = true)

      useCase(reminder(LocalDateTime.of(2025, 1, 1, 14, 0), rule))

      assertEquals(1L, captured.captured.eventCount)
    }

  @Test
  fun `skipping a completion-based reminder without a usable interval leaves it unchanged and inactive`() =
    runTest {
      val original = reminder(
        LocalDateTime.of(2025, 1, 1, 14, 0),
        RecurrenceRule.Daily(repeatInterval = 0, repeatFromCompletion = true),
      )

      val result = useCase(original)

      assertSame(original, result)
      coVerify(exactly = 0) { activateReminderUseCase(any(), any(), any()) }
    }

  @Test
  fun `skipping a reminder whose strategy cannot skip returns it unchanged`() =
    runTest {
      every { strategy.canSkip(any()) } returns false
      val original = reminder(LocalDateTime.of(2025, 1, 1, 14, 0), RecurrenceRule.Daily(repeatInterval = DAY))

      val result = useCase(original)

      assertSame(original, result)
      coVerify(exactly = 0) { activateReminderUseCase(any(), any(), any()) }
    }

  private companion object {
    const val DAY = 24 * 60 * 60 * 1000L
  }
}
