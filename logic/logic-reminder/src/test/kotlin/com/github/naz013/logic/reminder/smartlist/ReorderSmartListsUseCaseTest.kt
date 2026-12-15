package com.github.naz013.logic.reminder.smartlist

import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.files.DataType
import com.github.naz013.logic.reminder.smartlist.ReorderSmartListsUseCase.Direction
import com.github.naz013.logic.schedule.ScheduleBackgroundWorkUseCase
import com.github.naz013.logic.schedule.WorkType
import com.github.naz013.repository.SmartListRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ReorderSmartListsUseCaseTest {

  private val smartListRepository = mockk<SmartListRepository>()
  private val scheduleBackgroundWorkUseCase = mockk<ScheduleBackgroundWorkUseCase>()

  private val useCase = ReorderSmartListsUseCase(smartListRepository, scheduleBackgroundWorkUseCase)

  @Before
  fun setUp() {
    coEvery { smartListRepository.saveAll(any()) } returns Unit
    every { scheduleBackgroundWorkUseCase(any(), any(), any(), any()) } returns null
  }

  private fun list(id: String, sortOrder: Int, pinned: Boolean = false, version: Long = 0L) = SmartList(
    id = id,
    sortOrder = sortOrder,
    pinned = pinned,
    version = version,
    syncState = SyncState.Synced,
  )

  private fun stubLists(vararg lists: SmartList) {
    coEvery { smartListRepository.getAll() } returns lists.toList()
  }

  @Test
  fun `move up swaps the list with its previous neighbour in display order`() = runTest {
    stubLists(list("a", 0), list("b", 1), list("c", 2))

    val result = useCase("b", Direction.UP)

    assertEquals(listOf("b", "a", "c"), result.map { it.id })
  }

  @Test
  fun `move down swaps the list with its next neighbour in display order`() = runTest {
    stubLists(list("a", 0), list("b", 1), list("c", 2))

    val result = useCase("b", Direction.DOWN)

    assertEquals(listOf("a", "c", "b"), result.map { it.id })
  }

  @Test
  fun `move up on the first list is a no-op that saves and schedules nothing`() = runTest {
    stubLists(list("a", 0), list("b", 1))

    val result = useCase("a", Direction.UP)

    assertEquals(listOf("a", "b"), result.map { it.id })
    coVerify(exactly = 0) { smartListRepository.saveAll(any()) }
    verify(exactly = 0) { scheduleBackgroundWorkUseCase(any(), any(), any(), any()) }
  }

  @Test
  fun `move down on the last list is a no-op that saves and schedules nothing`() = runTest {
    stubLists(list("a", 0), list("b", 1))

    val result = useCase("b", Direction.DOWN)

    assertEquals(listOf("a", "b"), result.map { it.id })
    coVerify(exactly = 0) { smartListRepository.saveAll(any()) }
    verify(exactly = 0) { scheduleBackgroundWorkUseCase(any(), any(), any(), any()) }
  }

  @Test
  fun `move with an unknown id is a no-op that saves and schedules nothing`() = runTest {
    stubLists(list("a", 0), list("b", 1))

    val result = useCase("missing", Direction.UP)

    assertEquals(listOf("a", "b"), result.map { it.id })
    coVerify(exactly = 0) { smartListRepository.saveAll(any()) }
    verify(exactly = 0) { scheduleBackgroundWorkUseCase(any(), any(), any(), any()) }
  }

  @Test
  fun `move up does not cross from the unpinned group into the pinned group`() = runTest {
    stubLists(list("pinned", 5, pinned = true), list("free", 0))

    val result = useCase("free", Direction.UP)

    assertEquals(listOf("pinned", "free"), result.map { it.id })
    coVerify(exactly = 0) { smartListRepository.saveAll(any()) }
  }

  @Test
  fun `move down does not cross from the pinned group into the unpinned group`() = runTest {
    stubLists(list("pinned", 0, pinned = true), list("free", 1))

    val result = useCase("pinned", Direction.DOWN)

    assertEquals(listOf("pinned", "free"), result.map { it.id })
    coVerify(exactly = 0) { smartListRepository.saveAll(any()) }
  }

  @Test
  fun `move within the pinned group swaps only pinned lists and leaves unpinned untouched`() = runTest {
    stubLists(
      list("p1", 0, pinned = true),
      list("p2", 1, pinned = true),
      list("free", 2),
    )

    val result = useCase("p1", Direction.DOWN)

    assertEquals(listOf("p2", "p1", "free"), result.map { it.id })
    val saved = slot<List<SmartList>>()
    coVerify(exactly = 1) { smartListRepository.saveAll(capture(saved)) }
    assertTrue(saved.captured.none { it.id == "free" })
  }

  @Test
  fun `move renumbers sort orders densely across gaps in the existing sort orders`() = runTest {
    stubLists(list("a", 0), list("b", 5), list("c", 10))
    val saved = slot<List<SmartList>>()
    coEvery { smartListRepository.saveAll(capture(saved)) } returns Unit

    useCase("c", Direction.UP)

    assertEquals(
      mapOf("c" to 1, "b" to 2),
      saved.captured.associate { it.id to it.sortOrder },
    )
  }

  @Test
  fun `move renumbers the full display order so pinned lists come first`() = runTest {
    stubLists(list("p1", 3, pinned = true), list("p2", 7, pinned = true), list("free", 1))
    val saved = slot<List<SmartList>>()
    coEvery { smartListRepository.saveAll(capture(saved)) } returns Unit

    val result = useCase("p2", Direction.UP)

    assertEquals(listOf("p2", "p1", "free"), result.map { it.id })
    assertEquals(0, saved.captured.first { it.id == "p2" }.sortOrder)
    assertEquals(1, saved.captured.first { it.id == "p1" }.sortOrder)
    assertEquals(2, saved.captured.first { it.id == "free" }.sortOrder)
  }

  @Test
  fun `move saves only the lists whose sort order changed`() = runTest {
    stubLists(list("a", 0), list("b", 1), list("c", 2), list("d", 3))
    val saved = slot<List<SmartList>>()
    coEvery { smartListRepository.saveAll(capture(saved)) } returns Unit

    useCase("b", Direction.UP)

    assertEquals(setOf("a", "b"), saved.captured.map { it.id }.toSet())
    coVerify(exactly = 1) { smartListRepository.saveAll(any()) }
  }

  @Test
  fun `move schedules an upload once for each changed list`() = runTest {
    stubLists(list("a", 0), list("b", 1), list("c", 2))

    useCase("b", Direction.UP)

    verify(exactly = 1) {
      scheduleBackgroundWorkUseCase(WorkType.Upload, DataType.SMART_LIST, "a", null)
    }
    verify(exactly = 1) {
      scheduleBackgroundWorkUseCase(WorkType.Upload, DataType.SMART_LIST, "b", null)
    }
    verify(exactly = 2) { scheduleBackgroundWorkUseCase(any(), any(), any(), any()) }
  }

  @Test
  fun `move bumps the version and marks changed lists as waiting for upload`() = runTest {
    stubLists(
      list("a", 0, version = 4L),
      list("b", 1, version = 9L),
    )
    val saved = slot<List<SmartList>>()
    coEvery { smartListRepository.saveAll(capture(saved)) } returns Unit

    useCase("b", Direction.UP)

    val savedB = saved.captured.first { it.id == "b" }
    assertEquals(10L, savedB.version)
    assertEquals(SyncState.WaitingForUpload, savedB.syncState)
    val savedA = saved.captured.first { it.id == "a" }
    assertEquals(5L, savedA.version)
    assertEquals(SyncState.WaitingForUpload, savedA.syncState)
  }
}
