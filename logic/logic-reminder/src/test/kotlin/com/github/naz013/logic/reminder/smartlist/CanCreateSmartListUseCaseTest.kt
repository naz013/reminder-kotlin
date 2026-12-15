package com.github.naz013.logic.reminder.smartlist

import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.platform.BuildInfo
import com.github.naz013.repository.SmartListRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class CanCreateSmartListUseCaseTest {

  private val buildInfo = mockk<BuildInfo>()
  private val smartListRepository = mockk<SmartListRepository>()

  private val useCase = CanCreateSmartListUseCase(buildInfo, smartListRepository)

  @Before
  fun setUp() {
    every { buildInfo.isPro } returns false
    coEvery { smartListRepository.getAll() } returns emptyList()
  }

  @Test
  fun `invoke allows creating a smart list for a Pro user with many smart lists`() = runTest {
    every { buildInfo.isPro } returns true
    coEvery { smartListRepository.getAll() } returns smartLists(5)

    assertEquals(CanCreateSmartListUseCase.Result.Allowed, useCase())
  }

  @Test
  fun `invoke allows creating a smart list during the Pro trial with many smart lists`() = runTest {
    every { buildInfo.isPro } returns true
    coEvery { smartListRepository.getAll() } returns smartLists(3)

    assertEquals(CanCreateSmartListUseCase.Result.Allowed, useCase())
  }

  @Test
  fun `invoke allows the first smart list for a free user with none yet`() = runTest {
    coEvery { smartListRepository.getAll() } returns emptyList()

    assertEquals(CanCreateSmartListUseCase.Result.Allowed, useCase())
  }

  @Test
  fun `invoke returns limit reached for a free user who already has one smart list`() = runTest {
    coEvery { smartListRepository.getAll() } returns smartLists(1)

    assertEquals(CanCreateSmartListUseCase.Result.LimitReached, useCase())
  }

  @Test
  fun `invoke returns limit reached for a free user who has more than one smart list`() = runTest {
    coEvery { smartListRepository.getAll() } returns smartLists(2)

    assertEquals(CanCreateSmartListUseCase.Result.LimitReached, useCase())
  }

  @Test
  fun `invoke reads isPro on each call so a trial starting between calls unlocks creation`() =
    runTest {
      every { buildInfo.isPro } returnsMany listOf(false, true, false)
      coEvery { smartListRepository.getAll() } returns smartLists(1)

      assertEquals(CanCreateSmartListUseCase.Result.LimitReached, useCase())
      assertEquals(CanCreateSmartListUseCase.Result.Allowed, useCase())
      assertEquals(CanCreateSmartListUseCase.Result.LimitReached, useCase())
    }

  private fun smartLists(count: Int): List<SmartList> =
    (1..count).map { SmartList(id = "list-$it") }
}
