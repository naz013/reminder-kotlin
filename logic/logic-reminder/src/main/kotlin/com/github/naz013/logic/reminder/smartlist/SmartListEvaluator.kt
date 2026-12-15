package com.github.naz013.logic.reminder.smartlist

import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.smartlist.SmartListCriteria
import com.github.naz013.domain.smartlist.SmartListDateWindow
import com.github.naz013.domain.smartlist.SmartListSortMode
import com.github.naz013.domain.smartlist.TagMatchMode
import org.threeten.bp.LocalDateTime

data class SmartListReminderSnapshot(
  val reminder: ReminderV2,
  val resolvedPriority: ReminderPriority,
  val tagIds: Set<String>
)

object SmartListEvaluator {

  fun matches(
    criteria: SmartListCriteria,
    snapshot: SmartListReminderSnapshot,
    now: LocalDateTime
  ): Boolean {
    val reminder = snapshot.reminder
    return matchesGroups(criteria, reminder) &&
      matchesTags(criteria, snapshot.tagIds) &&
      matchesPriority(criteria, snapshot.resolvedPriority) &&
      matchesDateWindow(criteria.dateWindow, reminder, now) &&
      criteria.hasLocation.matchesPresence(reminder.places.isNotEmpty()) &&
      criteria.hasChecklist.matchesPresence(reminder.shoppingItems.isNotEmpty()) &&
      (criteria.snoozedAtLeast?.let { reminder.snoozeCount >= it } ?: true)
  }

  fun comparator(sortMode: SmartListSortMode): Comparator<SmartListReminderSnapshot> {
    val byDate = compareBy<SmartListReminderSnapshot, LocalDateTime?>(nullsLast()) {
      it.reminder.schedule.eventDateTime
    }
    return when (sortMode) {
      SmartListSortMode.DATE -> byDate
      SmartListSortMode.PRIORITY -> compareByDescending<SmartListReminderSnapshot> {
        it.resolvedPriority.ordinal
      }.then(byDate)
      SmartListSortMode.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) {
        it.reminder.summary
      }
      SmartListSortMode.CREATED -> compareByDescending {
        it.reminder.schedule.startDateTime
      }
    }
  }

  private fun Boolean?.matchesPresence(present: Boolean): Boolean {
    return this == null || this == present
  }

  private fun matchesGroups(criteria: SmartListCriteria, reminder: ReminderV2): Boolean {
    if (criteria.groupIds.isEmpty()) return true
    return reminder.groupId in criteria.groupIds
  }

  private fun matchesTags(criteria: SmartListCriteria, tagIds: Set<String>): Boolean {
    if (criteria.tagIds.isEmpty()) return true
    return when (criteria.tagMatchMode) {
      TagMatchMode.ANY -> criteria.tagIds.any { it in tagIds }
      TagMatchMode.ALL -> criteria.tagIds.all { it in tagIds }
    }
  }

  private fun matchesPriority(criteria: SmartListCriteria, priority: ReminderPriority): Boolean {
    val min = criteria.minPriority
    val max = criteria.maxPriority
    return (min == null || priority >= min) && (max == null || priority <= max)
  }

  private fun matchesDateWindow(
    window: SmartListDateWindow,
    reminder: ReminderV2,
    now: LocalDateTime
  ): Boolean {
    val eventDateTime = reminder.schedule.eventDateTime
    return when (window) {
      SmartListDateWindow.ANY -> true
      SmartListDateWindow.NO_DATE -> eventDateTime == null
      SmartListDateWindow.OVERDUE -> reminder.isActive && eventDateTime != null &&
        eventDateTime.isBefore(now)
      SmartListDateWindow.TODAY -> reminder.isActive && eventDateTime != null &&
        eventDateTime.toLocalDate() == now.toLocalDate()
      SmartListDateWindow.NEXT_7_DAYS -> reminder.isActive && eventDateTime != null &&
        !eventDateTime.isBefore(now) && eventDateTime.isBefore(now.plusDays(7))
      SmartListDateWindow.THIS_MONTH -> reminder.isActive && eventDateTime != null &&
        eventDateTime.year == now.year && eventDateTime.month == now.month
    }
  }
}
