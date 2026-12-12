package com.github.naz013.feature.home

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.threeten.bp.LocalDate
import org.threeten.bp.LocalTime

class HomeScreenStateMultiSelectTest {

  @Test
  fun `withMultiSelection marks only reminders whose ids are in the selection`() {
    val state = readyState(
      overdue = listOf(event("r1", HomeEvent.EventType.Reminder)),
      allDay = listOf(event("b1", HomeEvent.EventType.Birthday)),
    )

    val result = state.withMultiSelection(setOf("r1", "b1")).schedule()

    assertTrue(result.overdue.single().isSelected)
    assertFalse(result.allDay.single().isSelected)
  }

  @Test
  fun `withMultiSelection counts selected events across every section`() {
    val state = readyState(
      overdue = listOf(event("o1", HomeEvent.EventType.Reminder)),
      earlierTimed = listOf(TimeSection("9:00", event("e1", HomeEvent.EventType.Reminder))),
      upcomingTimed = listOf(TimeSection("13:00", event("u1", HomeEvent.EventType.Reminder))),
      allDay = listOf(event("a1", HomeEvent.EventType.Reminder)),
      anytime = listOf(event("t1", HomeEvent.EventType.Reminder)),
    )

    val result = state.withMultiSelection(setOf("o1", "e1", "u1", "a1", "t1"))

    assertEquals(5, result.selectedCount)
  }

  @Test
  fun `withMultiSelection counts only selected ids that are still on screen`() {
    val state = readyState(allDay = listOf(event("r1", HomeEvent.EventType.Reminder)))

    val result = state.withMultiSelection(setOf("r1", "vanished"))

    assertEquals(1, result.selectedCount)
  }

  @Test
  fun `withMultiSelection does not count a selected birthday`() {
    val state = readyState(anytime = listOf(event("b1", HomeEvent.EventType.Birthday)))

    val result = state.withMultiSelection(setOf("b1"))

    assertEquals(0, result.selectedCount)
  }

  @Test
  fun `withMultiSelection with an empty set clears previous selection flags and count`() {
    val selected = readyState(allDay = listOf(event("r1", HomeEvent.EventType.Reminder)))
      .withMultiSelection(setOf("r1"))

    val result = selected.withMultiSelection(emptySet())

    assertFalse(result.schedule().allDay.single().isSelected)
    assertEquals(0, result.selectedCount)
  }

  @Test
  fun `withMultiSelection returns a zero count when the list is not ready`() {
    val state = HomeScreenState(listState = ListState.Loading)

    val result = state.withMultiSelection(setOf("r1"))

    assertEquals(0, result.selectedCount)
    assertEquals(ListState.Loading, result.listState)
  }

  @Test
  fun `withMultiSelection leaves the highlighted flag untouched`() {
    val highlighted = readyState(allDay = listOf(event("r1", HomeEvent.EventType.Reminder)))
      .withSelectedEvent("r1")

    val result = highlighted.withMultiSelection(setOf("r1"))

    val item = result.schedule().allDay.single()
    assertTrue(item.isHighlighted)
    assertTrue(item.isSelected)
  }

  @Test
  fun `withSelectedEvent highlights one event without marking it as multi-selected`() {
    val state = readyState(
      allDay = listOf(event("r1", HomeEvent.EventType.Reminder), event("r2", HomeEvent.EventType.Reminder)),
    )

    val result = state.withSelectedEvent("r1").schedule()

    assertTrue(result.allDay[0].isHighlighted)
    assertFalse(result.allDay[0].isSelected)
    assertFalse(result.allDay[1].isHighlighted)
  }

  @Test
  fun `withSelectedEvent with null clears the highlight and keeps multi-selection`() {
    val state = readyState(allDay = listOf(event("r1", HomeEvent.EventType.Reminder)))
      .withSelectedEvent("r1")
      .withMultiSelection(setOf("r1"))

    val result = state.withSelectedEvent(null).schedule().allDay.single()

    assertFalse(result.isHighlighted)
    assertTrue(result.isSelected)
  }

  @Test
  fun `events returns every bucket of the schedule`() {
    val schedule = TodaySchedule(
      overdue = listOf(event("o", HomeEvent.EventType.Reminder)),
      earlierTimed = listOf(TimeSection("t", event("e", HomeEvent.EventType.Reminder))),
      upcomingTimed = listOf(TimeSection("t", event("u", HomeEvent.EventType.Reminder))),
      allDay = listOf(event("a", HomeEvent.EventType.Reminder)),
      anytime = listOf(event("n", HomeEvent.EventType.Reminder)),
    )

    val ids = schedule.events().map { it.id }

    assertEquals(listOf("o", "a", "e", "u", "n"), ids)
  }

  private fun readyState(
    overdue: List<HomeEvent> = emptyList(),
    earlierTimed: List<TimeSection> = emptyList(),
    upcomingTimed: List<TimeSection> = emptyList(),
    allDay: List<HomeEvent> = emptyList(),
    anytime: List<HomeEvent> = emptyList(),
  ) = HomeScreenState(
    listState = ListState.Ready(
      TodaySchedule(
        earlierTimed = earlierTimed,
        upcomingTimed = upcomingTimed,
        allDay = allDay,
        anytime = anytime,
        overdue = overdue,
      ),
    ),
  )

  private fun HomeScreenState.schedule(): TodaySchedule =
    (listState as ListState.Ready).schedule

  private fun event(id: String, type: HomeEvent.EventType) =
    HomeEvent(
      id = id,
      text = null,
      description = null,
      groupName = null,
      remaining = null,
      color = Color.Black,
      action = null,
      date = LocalDate.of(2026, 7, 15),
      time = LocalTime.of(9, 0),
      type = type,
    )
}
