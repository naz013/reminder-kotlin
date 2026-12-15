package com.github.naz013.logic.reminder.smartlist

import com.github.naz013.appwidgets.AppWidgetUpdater
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.files.DataType
import com.github.naz013.logic.schedule.ScheduleBackgroundWorkUseCase
import com.github.naz013.logic.schedule.WorkType
import com.github.naz013.repository.SmartListRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SaveSmartListUseCaseTest {

  private val smartListRepository = mockk<SmartListRepository>()
  private val scheduleBackgroundWorkUseCase = mockk<ScheduleBackgroundWorkUseCase>()
  private val appWidgetUpdater = mockk<AppWidgetUpdater>()

  private val useCase = SaveSmartListUseCase(
    smartListRepository,
    scheduleBackgroundWorkUseCase,
    appWidgetUpdater
  )

  @Before
  fun setUp() {
    coEvery { smartListRepository.save(any()) } just runs
    every { scheduleBackgroundWorkUseCase(any(), any(), any(), any()) } returns null
    coEvery { appWidgetUpdater.updateEventsWidget(any()) } just runs
  }

  @Test
  fun `invoke increments the version of the smart list before saving`() = runTest {
    val saved = slot<SmartList>()
    coEvery { smartListRepository.save(capture(saved)) } just runs

    useCase(SmartList(id = "1", version = 3L))

    assertEquals(4L, saved.captured.version)
  }

  @Test
  fun `invoke marks the smart list as waiting for upload before saving`() = runTest {
    val saved = slot<SmartList>()
    coEvery { smartListRepository.save(capture(saved)) } just runs

    useCase(SmartList(id = "1", syncState = SyncState.Synced))

    assertEquals(SyncState.WaitingForUpload, saved.captured.syncState)
  }

  @Test
  fun `invoke saves through the repository exactly once`() = runTest {
    useCase(SmartList(id = "1"))

    coVerify(exactly = 1) { smartListRepository.save(any()) }
  }

  @Test
  fun `invoke schedules an upload of the smart list`() = runTest {
    useCase(SmartList(id = "abc"))

    verify(exactly = 1) {
      scheduleBackgroundWorkUseCase(
        workType = WorkType.Upload,
        dataType = DataType.SMART_LIST,
        id = "abc"
      )
    }
  }

  @Test
  fun `invoke returns the same version and sync state that were persisted`() = runTest {
    val saved = slot<SmartList>()
    coEvery { smartListRepository.save(capture(saved)) } just runs

    val result = useCase(SmartList(id = "1", name = "Work", version = 0L))

    assertEquals(saved.captured, result)
    assertEquals(1L, result.version)
    assertEquals(SyncState.WaitingForUpload, result.syncState)
  }

  @Test
  fun `invoke refreshes the events widget after saving`() = runTest {
    useCase(SmartList(id = "1"))

    coVerify(exactly = 1) { appWidgetUpdater.updateEventsWidget(any()) }
  }

  @Test
  fun `invoke does not refresh the events widget when the repository save throws`() = runTest {
    coEvery { smartListRepository.save(any()) } throws IllegalStateException("disk full")

    val result = runCatching { useCase(SmartList(id = "1")) }

    assertTrue(result.isFailure)
    coVerify(exactly = 0) { appWidgetUpdater.updateEventsWidget(any()) }
  }

  @Test
  fun `invoke does not refresh the events widget when scheduling the upload throws`() = runTest {
    every { scheduleBackgroundWorkUseCase(any(), any(), any(), any()) } throws
      IllegalStateException("work manager unavailable")

    val result = runCatching { useCase(SmartList(id = "1")) }

    assertTrue(result.isFailure)
    coVerify(exactly = 0) { appWidgetUpdater.updateEventsWidget(any()) }
  }
}
