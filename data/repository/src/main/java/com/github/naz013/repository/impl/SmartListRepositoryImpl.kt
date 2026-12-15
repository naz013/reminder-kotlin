package com.github.naz013.repository.impl

import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.logging.Logger
import com.github.naz013.repository.SmartListRepository
import com.github.naz013.repository.dao.SmartListDao
import com.github.naz013.repository.entity.toDomain
import com.github.naz013.repository.entity.toEntity
import com.github.naz013.repository.observer.TableChangeNotifier
import com.github.naz013.repository.table.Table
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class SmartListRepositoryImpl(
  private val dao: SmartListDao,
  private val tableChangeNotifier: TableChangeNotifier
) : SmartListRepository {

  private val table = Table.SmartList

  override fun observeAll(): Flow<List<SmartList>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

  override suspend fun getAll(): List<SmartList> {
    Logger.d(TAG, "Get all smart lists")
    return dao.getAll().map { it.toDomain() }
  }

  override suspend fun getById(id: String): SmartList? {
    Logger.d(TAG, "Get smart list by id: $id")
    return dao.getById(id)?.toDomain()
  }

  override fun observeById(id: String): Flow<SmartList?> =
    dao.observeById(id).map { it?.toDomain() }

  override suspend fun save(smartList: SmartList) {
    Logger.d(TAG, "Save smart list: ${smartList.id}")
    dao.insert(smartList.toEntity())
    tableChangeNotifier.notify(table)
  }

  override suspend fun saveAll(lists: List<SmartList>) {
    if (lists.isEmpty()) return
    Logger.d(TAG, "Save smart lists: ${lists.size}")
    dao.insertAll(lists.map { it.toEntity() })
    tableChangeNotifier.notify(table)
  }

  override suspend fun delete(id: String) {
    Logger.d(TAG, "Delete smart list: $id")
    dao.delete(id)
    tableChangeNotifier.notify(table)
  }

  override suspend fun deleteAll() {
    Logger.d(TAG, "Delete all smart lists")
    dao.deleteAll()
    tableChangeNotifier.notify(table)
  }

  override suspend fun getIdsByState(states: List<SyncState>): List<String> {
    Logger.d(TAG, "Get smart lists by sync states: $states")
    return dao.getBySyncStates(states.map { it.name })
  }

  override suspend fun updateSyncState(id: String, state: SyncState) {
    Logger.d(TAG, "Updating sync state for smart list id: $id to state: $state")
    dao.updateSyncState(id, state.name)
    tableChangeNotifier.notify(table)
  }

  override suspend fun getAllIds(): List<String> {
    Logger.d(TAG, "Get all smart list ids")
    return dao.getAllIds()
  }

  companion object {
    private const val TAG = "SmartListRepository"
  }
}
