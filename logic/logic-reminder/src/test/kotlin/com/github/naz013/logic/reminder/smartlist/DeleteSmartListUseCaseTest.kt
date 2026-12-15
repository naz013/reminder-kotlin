package com.github.naz013.logic.reminder.smartlist

import com.github.naz013.appwidgets.AppWidgetUpdater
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
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DeleteSmartListUseCaseTest {

  private val smartListRepository = mockk<SmartListRepository>()
  private val scheduleBackgroundWorkUseCase = mockk<ScheduleBackgroundWorkUseCase>()
  private val appWidgetUpdater = mockk<AppWidgetUpdater>()

  private val useCase = DeleteSmartListUseCase(
    smartListRepository,
    scheduleBackgroundWorkUseCase,
    appWidgetUpdater
  )

  @Before
  fun setUp() {
    coEvery { smartListRepository.delete(any()) } just runs
    every { scheduleBackgroundWorkUseCase(any(), any(), any(), any()) } returns null
    coEvery { appWidgetUpdater.updateEventsWidget(any()) } just runs
  }

  @Test
  fun `invoke deletes the smart list with the given id from the repository`() = runTest {
    useCase("list-1")

    coVerify(exactly = 1) { smartListRepository.delete("list-1") }
  }

  @Test
  fun `invoke schedules a delete work for the smart list data type`() = runTest {
    useCase("list-1")

    verify(exactly = 1) {
      scheduleBackgroundWorkUseCase(
        workType = WorkType.Delete,
        dataType = DataType.SMART_LIST,
        id = "list-1"
      )
    }
  }

  @Test
  fun `invoke deletes from the repository before scheduling the delete work`() = runTest {
    val order = mutableListOf<String>()
    coEvery { smartListRepository.delete(any()) } answers { order += "delete" }
    every { scheduleBackgroundWorkUseCase(any(), any(), any(), any()) } answers {
      order += "schedule"
      null
    }

    useCase("list-1")

    assertEquals(listOf("delete", "schedule"), order)
  }

  @Test
  fun `invoke refreshes the events widget after deleting`() = runTest {
    useCase("list-1")

    coVerify(exactly = 1) { appWidgetUpdater.updateEventsWidget(any()) }
  }

  @Test
  fun `invoke does not refresh the events widget when the repository delete throws`() = runTest {
    coEvery { smartListRepository.delete(any()) } throws IllegalStateException("disk full")

    val result = runCatching { useCase("list-1") }

    assertTrue(result.isFailure)
    coVerify(exactly = 0) { appWidgetUpdater.updateEventsWidget(any()) }
  }

  @Test
  fun `invoke does not refresh the events widget when scheduling the delete work throws`() = runTest {
    every { scheduleBackgroundWorkUseCase(any(), any(), any(), any()) } throws
      IllegalStateException("work manager unavailable")

    val result = runCatching { useCase("list-1") }

    assertTrue(result.isFailure)
    coVerify(exactly = 0) { appWidgetUpdater.updateEventsWidget(any()) }
  }
}
