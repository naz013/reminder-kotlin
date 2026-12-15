package com.github.naz013.sync.local

import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.repository.SmartListRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartListRepositoryCallerTest {
  private val smartListRepository = mockk<SmartListRepository>()
  private val caller = SmartListRepositoryCaller(smartListRepository)

  @Test
  fun `getById delegates to the repository`() = runTest {
    coEvery { smartListRepository.getById("sl-1") } returns SmartList(id = "sl-1", name = "Work")

    val result = caller.getById("sl-1")

    assertEquals("Work", result?.name)
  }

  @Test
  fun `getIdsByState delegates to the repository`() = runTest {
    coEvery { smartListRepository.getIdsByState(listOf(SyncState.WaitingForUpload)) } returns listOf("sl-1")

    val result = caller.getIdsByState(listOf(SyncState.WaitingForUpload))

    assertEquals(listOf("sl-1"), result)
  }

  @Test
  fun `updateSyncState delegates to the repository`() = runTest {
    coEvery { smartListRepository.updateSyncState("sl-1", SyncState.Synced) } returns Unit

    caller.updateSyncState("sl-1", SyncState.Synced)

    coVerify { smartListRepository.updateSyncState("sl-1", SyncState.Synced) }
  }

  @Test
  fun `insertOrUpdate saves the smart list marked as Synced`() = runTest {
    coEvery { smartListRepository.save(any()) } returns Unit

    caller.insertOrUpdate(SmartList(id = "sl-1", syncState = SyncState.WaitingForUpload))

    coVerify { smartListRepository.save(match { it.id == "sl-1" && it.syncState == SyncState.Synced }) }
  }

  @Test(expected = IllegalArgumentException::class)
  fun `insertOrUpdate rejects an item that is not a smart list`() = runTest {
    caller.insertOrUpdate("not a smart list")
  }

  @Test
  fun `getAllIds delegates to the repository`() = runTest {
    coEvery { smartListRepository.getAllIds() } returns listOf("sl-1", "sl-2")

    val result = caller.getAllIds()

    assertEquals(listOf("sl-1", "sl-2"), result)
  }
}
