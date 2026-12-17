package com.github.naz013.wearsync

import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.logic.reminder.ReminderPreferences
import com.github.naz013.repository.ReminderV2Repository
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDateTime

class WearReminderSyncCoordinatorTest {

  private lateinit var reminderV2Repository: ReminderV2Repository
  private lateinit var wearSyncGateway: WearSyncGateway
  private lateinit var reminderPreferences: ReminderPreferences
  private lateinit var mapper: WearReminderSummaryMapper
  private lateinit var dispatcherProvider: DispatcherProvider

  @Before
  fun setup() {
    reminderV2Repository = mockk()
    wearSyncGateway = mockk(relaxed = true)
    reminderPreferences = mockk()
    mapper = mockk()
    dispatcherProvider = mockk()
  }

  private fun createCoordinator(): WearReminderSyncCoordinator =
    WearReminderSyncCoordinator(
      reminderV2Repository = reminderV2Repository,
      wearSyncGateway = wearSyncGateway,
      reminderPreferences = reminderPreferences,
      mapper = mapper,
      dispatcherProvider = dispatcherProvider,
    )

  private fun reminder(
    id: String,
    isActive: Boolean = true,
    eventDateTime: LocalDateTime? = null,
  ) = ReminderV2(
    uuId = id,
    summary = "Summary $id",
    isActive = isActive,
    schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 1, 1, 8, 0), eventDateTime = eventDateTime),
  )

  @Test
  fun `does not touch repository synchronously on calling thread`() {
    val scheduler = TestCoroutineScheduler()
    every { dispatcherProvider.io() } returns StandardTestDispatcher(scheduler)
    every { reminderV2Repository.observeByRemovedStatus(false) } returns emptyFlow()
    val coordinator = createCoordinator()

    coordinator.start()

    verify(exactly = 0) { reminderV2Repository.observeByRemovedStatus(any()) }

    scheduler.advanceUntilIdle()

    verify(exactly = 1) { reminderV2Repository.observeByRemovedStatus(false) }
  }

  @Test
  fun `observes repository on io dispatcher thread`() {
    val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
      Thread(runnable, "test-wear-sync-io")
    }
    val ioDispatcher = ioExecutor.asCoroutineDispatcher()
    val observedThread = AtomicReference<Thread>()
    val latch = CountDownLatch(1)
    every { dispatcherProvider.io() } returns ioDispatcher
    every { reminderV2Repository.observeByRemovedStatus(false) } answers {
      observedThread.set(Thread.currentThread())
      latch.countDown()
      emptyFlow()
    }
    val coordinator = createCoordinator()

    try {
      coordinator.start()

      assertTrue("Expected observeByRemovedStatus to run on IO thread", latch.await(5, TimeUnit.SECONDS))
      assertNotEquals(Thread.currentThread(), observedThread.get())
    } finally {
      ioExecutor.shutdownNow()
    }
  }

  @Test
  fun `ignores duplicate start calls`() {
    val scheduler = TestCoroutineScheduler()
    every { dispatcherProvider.io() } returns StandardTestDispatcher(scheduler)
    every { reminderV2Repository.observeByRemovedStatus(false) } returns emptyFlow()
    val coordinator = createCoordinator()

    coordinator.start()
    coordinator.start()
    scheduler.advanceUntilIdle()

    verify(exactly = 1) { reminderV2Repository.observeByRemovedStatus(false) }
  }

  @Test
  fun `pushes only active reminders sorted by event date when wear companion is enabled`() {
    val scheduler = TestCoroutineScheduler()
    every { dispatcherProvider.io() } returns StandardTestDispatcher(scheduler)
    every { reminderPreferences.isWearCompanionEnabled } returns true
    val later = reminder(id = "later", isActive = true, eventDateTime = LocalDateTime.of(2026, 1, 2, 10, 0))
    val earlier = reminder(id = "earlier", isActive = true, eventDateTime = LocalDateTime.of(2026, 1, 1, 10, 0))
    val inactive = reminder(id = "inactive", isActive = false, eventDateTime = LocalDateTime.of(2026, 1, 1, 9, 0))
    val earlierSummary = WearReminderSummary("earlier", "Summary earlier", 100L, null, true)
    val laterSummary = WearReminderSummary("later", "Summary later", 200L, null, true)
    every { mapper.toSummary(earlier) } returns earlierSummary
    every { mapper.toSummary(later) } returns laterSummary
    every { reminderV2Repository.observeByRemovedStatus(false) } returns flowOf(listOf(later, inactive, earlier))
    val coordinator = createCoordinator()

    coordinator.start()
    scheduler.advanceUntilIdle()

    coVerify(exactly = 1) { wearSyncGateway.pushReminders(listOf(earlierSummary, laterSummary)) }
  }

  @Test
  fun `skips pushing reminders when wear companion is disabled`() {
    val scheduler = TestCoroutineScheduler()
    every { dispatcherProvider.io() } returns StandardTestDispatcher(scheduler)
    every { reminderPreferences.isWearCompanionEnabled } returns false
    val active = reminder(id = "active", isActive = true, eventDateTime = LocalDateTime.of(2026, 1, 1, 10, 0))
    val summary = WearReminderSummary("active", "Summary active", 100L, null, true)
    every { mapper.toSummary(active) } returns summary
    every { reminderV2Repository.observeByRemovedStatus(false) } returns flowOf(listOf(active))
    val coordinator = createCoordinator()

    coordinator.start()
    scheduler.advanceUntilIdle()

    coVerify(exactly = 0) { wearSyncGateway.pushReminders(any()) }
  }
}
