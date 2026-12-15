package com.github.naz013.repository.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
  tableName = "SmartList",
  indices = [
    Index(value = ["syncState"])
  ]
)
@Keep
internal data class SmartListEntity(
  @PrimaryKey
  val id: String = UUID.randomUUID().toString(),
  val name: String = "",
  val icon: String = "",
  val color: Int = 0,
  val sortOrder: Int = 0,
  val pinned: Boolean = false,
  val sortMode: String = "DATE",
  val criteria: String = "{}",
  val version: Long = 0L,
  val syncState: String
)
