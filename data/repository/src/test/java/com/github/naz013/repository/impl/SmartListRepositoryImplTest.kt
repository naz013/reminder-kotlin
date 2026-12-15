package com.github.naz013.repository.impl

import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.repository.dao.SmartListDao
import com.github.naz013.repository.observer.TableChangeNotifier
import com.github.naz013.repository.table.Table
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class SmartListRepositoryImplTest {
  private val dao = mockk<SmartListDao>(relaxed = true)
  private val notifier = mockk<TableChangeNotifier>(relaxed = true)
  private lateinit var repository: SmartListRepositoryImpl

  @Before
  fun setUp() {
    repository = SmartListRepositoryImpl(dao, notifier)
  }

  @Test
  fun `saveAll with an empty list neither writes to the dao nor notifies observers`() = runTest {
    repository.saveAll(emptyList())

    verify(exactly = 0) { dao.insertAll(any()) }
    verify(exactly = 0) { notifier.notify(any()) }
  }

  @Test
  fun `saveAll inserts every list in a single dao call`() = runTest {
    repository.saveAll(listOf(SmartList(id = "1"), SmartList(id = "2")))

    verify(exactly = 1) {
      dao.insertAll(match { entities -> entities.map { it.id } == listOf("1", "2") })
    }
  }

  @Test
  fun `saveAll notifies smart list table observers once after writing`() = runTest {
    repository.saveAll(listOf(SmartList(id = "1"), SmartList(id = "2")))

    verify(exactly = 1) { notifier.notify(Table.SmartList) }
  }

  @Test
  fun `saveAll does not call the single-item insert`() = runTest {
    repository.saveAll(listOf(SmartList(id = "1")))

    verify(exactly = 0) { dao.insert(any()) }
  }
}
