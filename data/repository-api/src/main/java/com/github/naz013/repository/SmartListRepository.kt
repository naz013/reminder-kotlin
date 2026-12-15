package com.github.naz013.repository

import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.sync.SyncState
import kotlinx.coroutines.flow.Flow

interface SmartListRepository {
  fun observeAll(): Flow<List<SmartList>>

  suspend fun getAll(): List<SmartList>

  suspend fun getById(id: String): SmartList?

  fun observeById(id: String): Flow<SmartList?>

  suspend fun save(smartList: SmartList)

  suspend fun saveAll(lists: List<SmartList>)

  suspend fun delete(id: String)

  suspend fun deleteAll()

  suspend fun getIdsByState(states: List<SyncState>): List<String>

  suspend fun updateSyncState(id: String, state: SyncState)

  suspend fun getAllIds(): List<String>
}
