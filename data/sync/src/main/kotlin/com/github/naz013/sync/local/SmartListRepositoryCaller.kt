package com.github.naz013.sync.local

import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.repository.SmartListRepository

internal class SmartListRepositoryCaller(
  private val smartListRepository: SmartListRepository
) : DataTypeRepositoryCaller<SmartList> {

  override suspend fun getById(id: String): SmartList? {
    return smartListRepository.getById(id)
  }

  override suspend fun getIdsByState(states: List<SyncState>): List<String> {
    return smartListRepository.getIdsByState(states)
  }

  override suspend fun updateSyncState(
    id: String,
    state: SyncState
  ) {
    smartListRepository.updateSyncState(id, state)
  }

  override suspend fun insertOrUpdate(item: Any) {
    if (item !is SmartList) {
      throw IllegalArgumentException("Invalid item type: ${item::class.java}, expected: ${SmartList::class.java}")
    }
    smartListRepository.save(item.copy(syncState = SyncState.Synced))
  }

  override suspend fun getAllIds(): List<String> {
    return smartListRepository.getAllIds()
  }
}
