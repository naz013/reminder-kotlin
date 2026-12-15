package com.github.naz013.logic.reminder.smartlist

import com.github.naz013.domain.Place
import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.reminder.v2.ShopItemV2
import com.github.naz013.domain.smartlist.SmartListCriteria
import com.github.naz013.domain.smartlist.SmartListDateWindow
import com.github.naz013.domain.smartlist.SmartListSortMode
import com.github.naz013.domain.smartlist.TagMatchMode
import com.github.naz013.domain.sync.SyncState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.threeten.bp.LocalDateTime

class SmartListEvaluatorTest {

  private val now = LocalDateTime.of(2026, 8, 2, 12, 0)

  private fun reminder(
    summary: String = "reminder",
    eventDateTime: LocalDateTime? = now,
    startDateTime: LocalDateTime = now,
    groupId: String? = null,
    isActive: Boolean = true,
    places: List<Place> = emptyList(),
    shoppingItems: List<ShopItemV2> = emptyList(),
    snoozeCount: Long = 0
  ) = ReminderV2(
    summary = summary,
    groupId = groupId,
    schedule = ReminderSchedule(startDateTime = startDateTime, eventDateTime = eventDateTime),
    isActive = isActive,
    places = places,
    shoppingItems = shoppingItems,
    snoozeCount = snoozeCount
  )

  private fun snapshot(
    reminder: ReminderV2 = reminder(),
    priority: ReminderPriority = ReminderPriority.NORMAL,
    tagIds: Set<String> = emptySet()
  ) = SmartListReminderSnapshot(reminder, priority, tagIds)

  private fun matches(
    criteria: SmartListCriteria,
    snapshot: SmartListReminderSnapshot = snapshot()
  ) = SmartListEvaluator.matches(criteria, snapshot, now)

  private fun windowMatches(window: SmartListDateWindow, eventDateTime: LocalDateTime?, isActive: Boolean = true) =
    matches(
      SmartListCriteria(dateWindow = window),
      snapshot(reminder(eventDateTime = eventDateTime, isActive = isActive))
    )

  private fun sorted(mode: SmartListSortMode, vararg snapshots: SmartListReminderSnapshot) =
    snapshots.toList().sortedWith(SmartListEvaluator.comparator(mode)).map { it.reminder.summary }

  private fun place() = Place(latitude = 1.0, longitude = 2.0, syncState = SyncState.WaitingForUpload)

  private fun shopItem() = ShopItemV2(summary = "milk", createdAt = now)

  @Test
  fun `default criteria matches any reminder including one with no event date`() {
    val cases = listOf(reminder(eventDateTime = now), reminder(eventDateTime = null), reminder(isActive = false))
    cases.forEach { assertTrue(matches(SmartListCriteria(), snapshot(it))) }
  }

  @Test
  fun `group filter matches only reminders in one of the listed groups`() {
    val criteria = SmartListCriteria(groupIds = listOf("g1", "g2"))
    assertTrue(matches(criteria, snapshot(reminder(groupId = "g1"))))
    assertTrue(matches(criteria, snapshot(reminder(groupId = "g2"))))
    assertFalse(matches(criteria, snapshot(reminder(groupId = "g3"))))
    assertFalse(matches(criteria, snapshot(reminder(groupId = null))))
  }

  @Test
  fun `tag ANY matches when at least one criteria tag is present`() {
    val criteria = SmartListCriteria(tagIds = listOf("a", "b"), tagMatchMode = TagMatchMode.ANY)
    assertTrue(matches(criteria, snapshot(tagIds = setOf("b"))))
    assertTrue(matches(criteria, snapshot(tagIds = setOf("a", "b", "c"))))
    assertFalse(matches(criteria, snapshot(tagIds = setOf("c"))))
    assertFalse(matches(criteria, snapshot(tagIds = emptySet())))
  }

  @Test
  fun `tag ALL matches only when every criteria tag is present`() {
    val criteria = SmartListCriteria(tagIds = listOf("a", "b"), tagMatchMode = TagMatchMode.ALL)
    assertTrue(matches(criteria, snapshot(tagIds = setOf("a", "b"))))
    assertTrue(matches(criteria, snapshot(tagIds = setOf("a", "b", "c"))))
    assertFalse(matches(criteria, snapshot(tagIds = setOf("a"))))
    assertFalse(matches(criteria, snapshot(tagIds = emptySet())))
  }

  @Test
  fun `empty tag criteria ignores reminder tags in both match modes`() {
    listOf(TagMatchMode.ANY, TagMatchMode.ALL).forEach { mode ->
      val criteria = SmartListCriteria(tagIds = emptyList(), tagMatchMode = mode)
      assertTrue(matches(criteria, snapshot(tagIds = emptySet())))
    }
  }

  @Test
  fun `priority range is inclusive at both ends`() {
    val criteria = SmartListCriteria(minPriority = ReminderPriority.HIGH, maxPriority = ReminderPriority.HIGHEST)
    assertTrue(matches(criteria, snapshot(priority = ReminderPriority.HIGH)))
    assertTrue(matches(criteria, snapshot(priority = ReminderPriority.HIGHEST)))
    assertFalse(matches(criteria, snapshot(priority = ReminderPriority.NORMAL)))
  }

  @Test
  fun `min priority alone matches that level and above`() {
    val criteria = SmartListCriteria(minPriority = ReminderPriority.HIGH)
    assertFalse(matches(criteria, snapshot(priority = ReminderPriority.NORMAL)))
    assertTrue(matches(criteria, snapshot(priority = ReminderPriority.HIGH)))
    assertTrue(matches(criteria, snapshot(priority = ReminderPriority.HIGHEST)))
  }

  @Test
  fun `max priority alone matches that level and below`() {
    val criteria = SmartListCriteria(maxPriority = ReminderPriority.LOW)
    assertTrue(matches(criteria, snapshot(priority = ReminderPriority.LOWEST)))
    assertTrue(matches(criteria, snapshot(priority = ReminderPriority.LOW)))
    assertFalse(matches(criteria, snapshot(priority = ReminderPriority.NORMAL)))
  }

  @Test
  fun `has location true matches only reminders with places and false matches only without`() {
    val withPlace = snapshot(reminder(places = listOf(place())))
    val withoutPlace = snapshot(reminder(places = emptyList()))

    assertTrue(matches(SmartListCriteria(hasLocation = true), withPlace))
    assertFalse(matches(SmartListCriteria(hasLocation = true), withoutPlace))
    assertTrue(matches(SmartListCriteria(hasLocation = false), withoutPlace))
    assertFalse(matches(SmartListCriteria(hasLocation = false), withPlace))
    assertTrue(matches(SmartListCriteria(hasLocation = null), withPlace))
    assertTrue(matches(SmartListCriteria(hasLocation = null), withoutPlace))
  }

  @Test
  fun `has checklist true matches only reminders with shopping items and false matches only without`() {
    val withItems = snapshot(reminder(shoppingItems = listOf(shopItem())))
    val withoutItems = snapshot(reminder(shoppingItems = emptyList()))

    assertTrue(matches(SmartListCriteria(hasChecklist = true), withItems))
    assertFalse(matches(SmartListCriteria(hasChecklist = true), withoutItems))
    assertTrue(matches(SmartListCriteria(hasChecklist = false), withoutItems))
    assertFalse(matches(SmartListCriteria(hasChecklist = false), withItems))
    assertTrue(matches(SmartListCriteria(hasChecklist = null), withItems))
  }

  @Test
  fun `snoozed at least matches exactly at the threshold and above`() {
    val criteria = SmartListCriteria(snoozedAtLeast = 3)
    assertFalse(matches(criteria, snapshot(reminder(snoozeCount = 2))))
    assertTrue(matches(criteria, snapshot(reminder(snoozeCount = 3))))
    assertTrue(matches(criteria, snapshot(reminder(snoozeCount = 4))))
  }

  @Test
  fun `ANY date window matches reminders regardless of date or active state`() {
    assertTrue(windowMatches(SmartListDateWindow.ANY, null, isActive = false))
    assertTrue(windowMatches(SmartListDateWindow.ANY, now.minusYears(1)))
    assertTrue(windowMatches(SmartListDateWindow.ANY, now.plusYears(1)))
  }

  @Test
  fun `NO_DATE matches only reminders without an event date`() {
    assertTrue(windowMatches(SmartListDateWindow.NO_DATE, null))
    assertFalse(windowMatches(SmartListDateWindow.NO_DATE, now))
  }

  @Test
  fun `NO_DATE still matches a paused reminder without an event date`() {
    assertTrue(windowMatches(SmartListDateWindow.NO_DATE, null, isActive = false))
  }

  @Test
  fun `OVERDUE boundary excludes the exact current time and includes one minute before`() {
    assertTrue(windowMatches(SmartListDateWindow.OVERDUE, now.minusMinutes(1)))
    assertFalse(windowMatches(SmartListDateWindow.OVERDUE, now))
    assertFalse(windowMatches(SmartListDateWindow.OVERDUE, now.plusMinutes(1)))
  }

  @Test
  fun `OVERDUE ignores paused reminders and reminders without a date`() {
    assertFalse(windowMatches(SmartListDateWindow.OVERDUE, now.minusHours(1), isActive = false))
    assertFalse(windowMatches(SmartListDateWindow.OVERDUE, null))
  }

  @Test
  fun `TODAY matches any time on the same calendar date and rejects adjacent dates`() {
    assertTrue(windowMatches(SmartListDateWindow.TODAY, LocalDateTime.of(2026, 8, 2, 0, 0)))
    assertTrue(windowMatches(SmartListDateWindow.TODAY, LocalDateTime.of(2026, 8, 2, 23, 59)))
    assertFalse(windowMatches(SmartListDateWindow.TODAY, LocalDateTime.of(2026, 8, 1, 23, 59)))
    assertFalse(windowMatches(SmartListDateWindow.TODAY, LocalDateTime.of(2026, 8, 3, 0, 0)))
  }

  @Test
  fun `TODAY ignores paused reminders due today`() {
    assertFalse(windowMatches(SmartListDateWindow.TODAY, now, isActive = false))
  }

  @Test
  fun `NEXT_7_DAYS includes now and excludes exactly seven days ahead`() {
    assertTrue(windowMatches(SmartListDateWindow.NEXT_7_DAYS, now))
    assertTrue(windowMatches(SmartListDateWindow.NEXT_7_DAYS, now.plusDays(7).minusMinutes(1)))
    assertFalse(windowMatches(SmartListDateWindow.NEXT_7_DAYS, now.plusDays(7)))
    assertFalse(windowMatches(SmartListDateWindow.NEXT_7_DAYS, now.minusMinutes(1)))
  }

  @Test
  fun `NEXT_7_DAYS ignores paused reminders in the window`() {
    assertFalse(windowMatches(SmartListDateWindow.NEXT_7_DAYS, now.plusDays(1), isActive = false))
  }

  @Test
  fun `THIS_MONTH matches first and last day of the month and rejects neighbouring months`() {
    assertTrue(windowMatches(SmartListDateWindow.THIS_MONTH, LocalDateTime.of(2026, 8, 1, 0, 0)))
    assertTrue(windowMatches(SmartListDateWindow.THIS_MONTH, LocalDateTime.of(2026, 8, 31, 23, 59)))
    assertFalse(windowMatches(SmartListDateWindow.THIS_MONTH, LocalDateTime.of(2026, 7, 31, 23, 59)))
    assertFalse(windowMatches(SmartListDateWindow.THIS_MONTH, LocalDateTime.of(2026, 9, 1, 0, 0)))
  }

  @Test
  fun `THIS_MONTH rejects same month number in a different year`() {
    assertFalse(windowMatches(SmartListDateWindow.THIS_MONTH, LocalDateTime.of(2025, 8, 15, 12, 0)))
  }

  @Test
  fun `THIS_MONTH ignores paused reminders in the month`() {
    assertFalse(windowMatches(SmartListDateWindow.THIS_MONTH, now, isActive = false))
  }

  @Test
  fun `all criteria must hold for a reminder to match`() {
    val criteria = SmartListCriteria(
      groupIds = listOf("g1"),
      tagIds = listOf("t1"),
      tagMatchMode = TagMatchMode.ALL,
      minPriority = ReminderPriority.HIGH,
      dateWindow = SmartListDateWindow.TODAY,
      hasLocation = true,
      hasChecklist = false,
      snoozedAtLeast = 1
    )
    val matching = snapshot(
      reminder(groupId = "g1", eventDateTime = now.plusHours(1), places = listOf(place()), snoozeCount = 2),
      priority = ReminderPriority.HIGHEST,
      tagIds = setOf("t1")
    )
    assertTrue(matches(criteria, matching))
  }

  @Test
  fun `a single failing criterion rejects an otherwise matching reminder`() {
    val criteria = SmartListCriteria(
      groupIds = listOf("g1"),
      dateWindow = SmartListDateWindow.TODAY,
      hasLocation = true
    )
    val failsOnLocation = snapshot(reminder(groupId = "g1", eventDateTime = now, places = emptyList()))
    val failsOnDate = snapshot(reminder(groupId = "g1", eventDateTime = now.plusDays(3), places = listOf(place())))
    val failsOnGroup = snapshot(reminder(groupId = "g9", eventDateTime = now, places = listOf(place())))

    assertFalse(matches(criteria, failsOnLocation))
    assertFalse(matches(criteria, failsOnDate))
    assertFalse(matches(criteria, failsOnGroup))
  }

  @Test
  fun `DATE sort puts earliest event first and null dates last`() {
    val result = sorted(
      SmartListSortMode.DATE,
      snapshot(reminder(summary = "none", eventDateTime = null)),
      snapshot(reminder(summary = "late", eventDateTime = now.plusDays(5))),
      snapshot(reminder(summary = "early", eventDateTime = now.minusDays(1)))
    )
    assertEquals(listOf("early", "late", "none"), result)
  }

  @Test
  fun `DATE sort treats two reminders without a date as equal`() {
    val comparator = SmartListEvaluator.comparator(SmartListSortMode.DATE)
    val first = snapshot(reminder(eventDateTime = null))
    val second = snapshot(reminder(eventDateTime = null))
    assertEquals(0, comparator.compare(first, second))
  }

  @Test
  fun `PRIORITY sort puts highest priority first and breaks ties by earliest date with nulls last`() {
    val result = sorted(
      SmartListSortMode.PRIORITY,
      snapshot(reminder(summary = "low", eventDateTime = now), priority = ReminderPriority.LOW),
      snapshot(reminder(summary = "highest-none", eventDateTime = null), priority = ReminderPriority.HIGHEST),
      snapshot(reminder(summary = "normal", eventDateTime = now), priority = ReminderPriority.NORMAL),
      snapshot(reminder(summary = "highest-late", eventDateTime = now.plusDays(2)), priority = ReminderPriority.HIGHEST),
      snapshot(reminder(summary = "highest-early", eventDateTime = now.minusDays(1)), priority = ReminderPriority.HIGHEST)
    )
    assertEquals(
      listOf("highest-early", "highest-late", "highest-none", "normal", "low"),
      result
    )
  }

  @Test
  fun `NAME sort is case insensitive and puts empty names first`() {
    val result = sorted(
      SmartListSortMode.NAME,
      snapshot(reminder(summary = "cherry")),
      snapshot(reminder(summary = "Apple")),
      snapshot(reminder(summary = "")),
      snapshot(reminder(summary = "banana"))
    )
    assertEquals(listOf("", "Apple", "banana", "cherry"), result)
  }

  @Test
  fun `CREATED sort orders by start date newest first and ignores event date`() {
    val result = sorted(
      SmartListSortMode.CREATED,
      snapshot(reminder(summary = "oldest", startDateTime = now.minusDays(5), eventDateTime = null)),
      snapshot(reminder(summary = "newest", startDateTime = now, eventDateTime = now.minusDays(9))),
      snapshot(reminder(summary = "middle", startDateTime = now.minusDays(1), eventDateTime = now.plusDays(9)))
    )
    assertEquals(listOf("newest", "middle", "oldest"), result)
  }
}
