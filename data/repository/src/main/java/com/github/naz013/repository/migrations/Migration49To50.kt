package com.github.naz013.repository.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Adds `ReminderV2.liveUpdateEnabled`: opt-in Android 16+ Live Update progress notification
 * during the final 15 minutes of a countdown reminder. */
internal val MIGRATION_49_50: Migration = object : Migration(49, 50) {
  override fun migrate(db: SupportSQLiteDatabase) {
    db.execSQL("ALTER TABLE `ReminderV2` ADD COLUMN `liveUpdateEnabled` INTEGER NOT NULL DEFAULT 0")
  }
}
