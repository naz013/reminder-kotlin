package com.github.naz013.repository.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Adds the pre-event alert list to the notification override of `ReminderV2` and `GroupV2`.
 * Existing rows stay `NULL` and are read from `notif_remindBefore`. */
internal val MIGRATION_50_51: Migration = object : Migration(50, 51) {
  override fun migrate(db: SupportSQLiteDatabase) {
    db.execSQL("ALTER TABLE `ReminderV2` ADD COLUMN `notif_remindBeforeList` TEXT")
    db.execSQL("ALTER TABLE `GroupV2` ADD COLUMN `notif_remindBeforeList` TEXT")
  }
}
