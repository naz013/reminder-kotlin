package com.github.naz013.files

import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.smartlist.SmartListCriteria
import com.github.naz013.domain.smartlist.SmartListDateWindow
import com.github.naz013.domain.smartlist.SmartListSortMode
import com.github.naz013.domain.smartlist.TagMatchMode
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.files.model.SmartListJson
import com.github.naz013.files.model.TagJson
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The private `Any.toJson()` dispatcher in DataConverterImpl.kt is the only domain -> wire path for
 * smart lists, and `toData`/`toInputStream` go through android.util.Base64 which is unavailable on
 * plain JVM tests. So the wire side is exercised with the same Gson + detectClass + toDomain steps
 * that `toData` runs, with the dispatcher reached by reflection.
 */
class SmartListJsonTest {

  private val fullSmartList = SmartList(
    id = "sl-1",
    name = "Urgent this week",
    icon = "flame",
    color = 7,
    sortOrder = 2,
    pinned = true,
    sortMode = SmartListSortMode.PRIORITY,
    criteria = SmartListCriteria(
      groupIds = listOf("group-1"),
      tagIds = listOf("tag-1", "tag-2"),
      tagMatchMode = TagMatchMode.ALL,
      minPriority = ReminderPriority.NORMAL,
      maxPriority = ReminderPriority.HIGHEST,
      dateWindow = SmartListDateWindow.NEXT_7_DAYS,
      hasLocation = true,
      hasChecklist = false,
      snoozedAtLeast = 3
    ),
    version = 9L,
    syncState = SyncState.WaitingForUpload
  )

  @Test
  fun `round trips a smart list through the backup wire format and marks it synced`() {
    val wire = toWireJson(fullSmartList)

    val result = readBack(wire)

    assertEquals(fullSmartList.copy(syncState = SyncState.Synced), result)
  }

  @Test
  fun `detects a smart list backup file as SmartListJson`() {
    val json = Gson().toJsonTree(toWireJson(fullSmartList)).asJsonObject

    assertEquals(SmartListJson::class.java, detectClass(json))
  }

  @Test
  fun `detects a tag backup file as TagJson and not as a smart list`() {
    val json = Gson().toJsonTree(TagJson(id = "tag-1", name = "Work", color = 2)).asJsonObject

    assertEquals(TagJson::class.java, detectClass(json))
  }

  @Test
  fun `detects a smart list file that has id name and color keys as SmartListJson`() {
    val json = JsonParser.parseString(
      """{"id":"sl-2","name":"Home","color":1,"sortMode":"NAME","criteria":{}}"""
    ).asJsonObject

    assertEquals(SmartListJson::class.java, detectClass(json))
  }

  @Test
  fun `restores a backup file that is missing optional keys without crashing`() {
    val json = JsonParser.parseString("""{"id":"sl-3","sortMode":"DATE","criteria":{}}""").asJsonObject

    val result = readBack(json)

    assertEquals("sl-3", result.id)
    assertEquals("", result.name)
    assertEquals("", result.icon)
    assertEquals(SmartListCriteria(), result.criteria)
  }

  @Test
  fun `restores a backup file that is missing its id without crashing`() {
    val json = JsonParser.parseString("""{"name":"Orphan","sortMode":"DATE","criteria":{}}""").asJsonObject

    val result = runCatching { readBack(json) }

    assertEquals(true, result.isSuccess)
  }

  @Test
  fun `restores a backup file with no sortMode or criteria keys using defaults`() {
    val json = JsonParser.parseString("""{"id":"sl-4","name":"Bare"}""").asJsonObject

    val result = readBack(json)

    assertEquals("Bare", result.name)
    assertEquals(SmartListSortMode.DATE, result.sortMode)
    assertEquals(SmartListCriteria(), result.criteria)
  }

  @Test
  fun `restores a backup file with null criteria and null list values without crashing`() {
    val json = JsonParser.parseString(
      """{"id":"sl-5","name":null,"sortMode":"CREATED","criteria":{"groupIds":null,"tagIds":null,"minPriority":null}}"""
    ).asJsonObject

    val result = readBack(json)

    assertEquals("", result.name)
    assertEquals(SmartListSortMode.CREATED, result.sortMode)
    assertEquals(emptyList<String>(), result.criteria.groupIds)
    assertEquals(emptyList<String>(), result.criteria.tagIds)
  }

  @Test
  fun `restores an unknown sort mode from a newer backup as DATE`() {
    val json = JsonParser.parseString(
      """{"id":"sl-6","sortMode":"SOMETHING_NEW","criteria":{"tagMatchMode":"LATER"}}"""
    ).asJsonObject

    val result = readBack(json)

    assertEquals(SmartListSortMode.DATE, result.sortMode)
    assertEquals(TagMatchMode.ANY, result.criteria.tagMatchMode)
  }

  private fun toWireJson(smartList: SmartList): SmartListJson {
    val method = Class.forName("com.github.naz013.files.DataConverterImplKt")
      .getDeclaredMethod("toJson", Any::class.java)
    method.isAccessible = true
    return method.invoke(null, smartList) as SmartListJson
  }

  private fun readBack(json: SmartListJson): SmartList {
    val element = Gson().toJsonTree(json).asJsonObject
    return (Gson().fromJson(element, detectClass(element)) as SmartListJson).toDomain()
  }

  private fun readBack(json: JsonObject): SmartList {
    return Gson().fromJson(json, SmartListJson::class.java).toDomain()
  }
}
