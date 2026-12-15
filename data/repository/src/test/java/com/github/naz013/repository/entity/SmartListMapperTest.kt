package com.github.naz013.repository.entity

import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.smartlist.SmartListCriteria
import com.github.naz013.domain.smartlist.SmartListDateWindow
import com.github.naz013.domain.smartlist.SmartListSortMode
import com.github.naz013.domain.smartlist.TagMatchMode
import com.github.naz013.domain.sync.SyncState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartListMapperTest {

  private val fullCriteria = SmartListCriteria(
    groupIds = listOf("group-1", "group-2"),
    tagIds = listOf("tag-1"),
    tagMatchMode = TagMatchMode.ALL,
    minPriority = ReminderPriority.LOW,
    maxPriority = ReminderPriority.HIGHEST,
    dateWindow = SmartListDateWindow.NEXT_7_DAYS,
    hasLocation = true,
    hasChecklist = false,
    snoozedAtLeast = 2
  )

  private fun entityWithCriteria(criteria: String) = SmartListEntity(
    id = "sl-1",
    name = "Work",
    icon = "work",
    color = 3,
    sortOrder = 1,
    pinned = true,
    sortMode = "PRIORITY",
    criteria = criteria,
    version = 4L,
    syncState = SyncState.Synced.name
  )

  @Test
  fun `round trips a fully populated smart list through the entity`() {
    val smartList = SmartList(
      id = "sl-1",
      name = "Work",
      icon = "work",
      color = 3,
      sortOrder = 1,
      pinned = true,
      sortMode = SmartListSortMode.PRIORITY,
      criteria = fullCriteria,
      version = 4L,
      syncState = SyncState.WaitingForUpload
    )

    assertEquals(smartList, smartList.toEntity().toDomain())
  }

  @Test
  fun `stores sort mode by enum name and criteria as a JSON string`() {
    val entity = SmartList(sortMode = SmartListSortMode.CREATED, criteria = fullCriteria).toEntity()

    assertEquals("CREATED", entity.sortMode)
    assertTrue(entity.criteria.contains("\"tagMatchMode\":\"ALL\""))
    assertTrue(entity.criteria.contains("\"dateWindow\":\"NEXT_7_DAYS\""))
  }

  @Test
  fun `falls back to default criteria when criteria JSON is corrupt`() {
    val result = entityWithCriteria("{not valid json").toDomain()

    assertEquals(SmartListCriteria(), result.criteria)
  }

  @Test
  fun `falls back to default criteria when criteria string is empty`() {
    val result = entityWithCriteria("").toDomain()

    assertEquals(SmartListCriteria(), result.criteria)
  }

  @Test
  fun `falls back to default criteria when criteria JSON is a bare string`() {
    val result = entityWithCriteria("\"oops\"").toDomain()

    assertEquals(SmartListCriteria(), result.criteria)
  }

  @Test
  fun `keeps valid criteria fields when one enum inside criteria is unknown`() {
    val json = """{"groupIds":["g"],"tagMatchMode":"SOMETHING_NEW","dateWindow":"TODAY"}"""

    val result = entityWithCriteria(json).toDomain()

    assertEquals(listOf("g"), result.criteria.groupIds)
    assertEquals(TagMatchMode.ANY, result.criteria.tagMatchMode)
    assertEquals(SmartListDateWindow.TODAY, result.criteria.dateWindow)
  }

  @Test
  fun `drops unknown priority inside criteria to null`() {
    val json = """{"minPriority":"ULTRA","maxPriority":"HIGH"}"""

    val result = entityWithCriteria(json).toDomain()

    assertEquals(null, result.criteria.minPriority)
    assertEquals(ReminderPriority.HIGH, result.criteria.maxPriority)
  }

  @Test
  fun `turns null lists inside criteria JSON into empty lists`() {
    val json = """{"groupIds":null,"tagIds":null}"""

    val result = entityWithCriteria(json).toDomain()

    assertEquals(emptyList<String>(), result.criteria.groupIds)
    assertEquals(emptyList<String>(), result.criteria.tagIds)
  }

  @Test
  fun `falls back to DATE sort mode when stored sort mode is unknown`() {
    val entity = entityWithCriteria("{}").copy(sortMode = "RANDOM_FUTURE_MODE")

    assertEquals(SmartListSortMode.DATE, entity.toDomain().sortMode)
  }
}
