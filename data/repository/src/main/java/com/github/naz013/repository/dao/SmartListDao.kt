package com.github.naz013.repository.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.github.naz013.repository.entity.SmartListEntity
import kotlinx.coroutines.flow.Flow

@Dao
internal interface SmartListDao {

  @Query("SELECT * FROM SmartList ORDER BY sortOrder, name")
  fun observeAll(): Flow<List<SmartListEntity>>

  @Query("SELECT * FROM SmartList ORDER BY sortOrder, name")
  fun getAll(): List<SmartListEntity>

  @Query("SELECT * FROM SmartList WHERE id=:id")
  fun getById(id: String): SmartListEntity?

  @Query("SELECT * FROM SmartList WHERE id=:id")
  fun observeById(id: String): Flow<SmartListEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  fun insert(smartList: SmartListEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  fun insertAll(smartLists: List<SmartListEntity>)

  @Query("DELETE FROM SmartList WHERE id=:id")
  fun delete(id: String)

  @Query("DELETE FROM SmartList")
  fun deleteAll()

  @Query("SELECT id FROM SmartList WHERE syncState IN (:syncStates)")
  fun getBySyncStates(syncStates: List<String>): List<String>

  @Query("UPDATE SmartList SET syncState=:state WHERE id=:id")
  fun updateSyncState(id: String, state: String)

  @Query("SELECT id FROM SmartList")
  fun getAllIds(): List<String>
}
