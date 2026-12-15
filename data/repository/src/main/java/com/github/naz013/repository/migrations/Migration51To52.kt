package com.github.naz013.repository.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Creates the `SmartList` table; criteria are stored as a single JSON text column. */
internal val MIGRATION_51_52: Migration = object : Migration(51, 52) {
  override fun migrate(db: SupportSQLiteDatabase) {
    db.execSQL(
      "CREATE TABLE IF NOT EXISTS `SmartList` (" +
        "`id` TEXT NOT NULL, " +
        "`name` TEXT NOT NULL, " +
        "`icon` TEXT NOT NULL, " +
        "`color` INTEGER NOT NULL, " +
        "`sortOrder` INTEGER NOT NULL, " +
        "`pinned` INTEGER NOT NULL, " +
        "`sortMode` TEXT NOT NULL, " +
        "`criteria` TEXT NOT NULL, " +
        "`version` INTEGER NOT NULL, " +
        "`syncState` TEXT NOT NULL, " +
        "PRIMARY KEY(`id`))"
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS `index_SmartList_syncState` ON `SmartList` (`syncState`)")
  }
}
