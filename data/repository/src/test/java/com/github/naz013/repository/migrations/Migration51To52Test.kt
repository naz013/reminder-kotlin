package com.github.naz013.repository.migrations

import androidx.sqlite.db.SupportSQLiteDatabase
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verifyOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration51To52Test {

  private val database = mockk<SupportSQLiteDatabase>(relaxed = true)

  @Test
  fun `migration moves the schema from version 51 to version 52`() {
    assertEquals(51, MIGRATION_51_52.startVersion)
    assertEquals(52, MIGRATION_51_52.endVersion)
  }

  @Test
  fun `migration creates the SmartList table before indexing its syncState column`() {
    MIGRATION_51_52.migrate(database)

    verifyOrder {
      database.execSQL(match { it.startsWith("CREATE TABLE IF NOT EXISTS `SmartList`") })
      database.execSQL("CREATE INDEX IF NOT EXISTS `index_SmartList_syncState` ON `SmartList` (`syncState`)")
    }
  }

  @Test
  fun `migration table declares id as the primary key and criteria as a text column`() {
    val statements = mutableListOf<String>()
    val recording = mockk<SupportSQLiteDatabase>(relaxed = true)
    every { recording.execSQL(capture(statements)) } just Runs

    MIGRATION_51_52.migrate(recording)

    val table = statements.first()
    assertTrue(table.contains("`criteria` TEXT NOT NULL"))
    assertTrue(table.contains("PRIMARY KEY(`id`)"))
    assertEquals(2, statements.size)
  }
}
