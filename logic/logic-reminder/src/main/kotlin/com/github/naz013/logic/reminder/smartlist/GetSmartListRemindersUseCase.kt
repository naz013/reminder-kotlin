package com.github.naz013.logic.reminder.smartlist

import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.TaggedItemType
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.reminder.v2.resolve
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.repository.GroupV2Repository
import com.github.naz013.repository.ReminderSettingsRepository
import com.github.naz013.repository.ReminderV2Repository
import com.github.naz013.repository.SmartListRepository
import com.github.naz013.repository.TagAssignmentRepository
import org.threeten.bp.LocalDateTime

data class SmartListReminders(
  val reminders: List<ReminderV2>,
  val count: Int
)

class GetSmartListRemindersUseCase(
  private val reminderV2Repository: ReminderV2Repository,
  private val groupV2Repository: GroupV2Repository,
  private val tagAssignmentRepository: TagAssignmentRepository,
  private val reminderSettingsRepository: ReminderSettingsRepository,
  private val smartListRepository: SmartListRepository,
  private val dateTimeManager: DateTimeManager
) {

  suspend operator fun invoke(smartListId: String, now: LocalDateTime): SmartListReminders? {
    val smartList = smartListRepository.getById(smartListId) ?: return null
    return invoke(smartList, now)
  }

  suspend operator fun invoke(smartList: SmartList, now: LocalDateTime): SmartListReminders {
    return evaluate(smartList, loadEntries(), now)
  }

  suspend fun counts(smartLists: List<SmartList>, now: LocalDateTime): Map<String, Int> {
    if (smartLists.isEmpty()) return emptyMap()
    val entries = loadEntries()
    return smartLists.associate { it.id to evaluate(it, entries, now).count }
  }

  private fun evaluate(
    smartList: SmartList,
    entries: List<Entry>,
    now: LocalDateTime
  ): SmartListReminders {
    val matched = entries
      .filter { SmartListEvaluator.matches(smartList.criteria, it.snapshot, now) }
      .sortedWith(
        compareBy<Entry, SmartListReminderSnapshot>(
          SmartListEvaluator.comparator(smartList.sortMode)
        ) { it.snapshot }
      )
    return SmartListReminders(reminders = matched.map { it.original }, count = matched.size)
  }

  private suspend fun loadEntries(): List<Entry> {
    val reminders = reminderV2Repository.getAll(active = true, removed = false)
    val groups = groupV2Repository.getAll().associateBy { it.uuId }
    val defaults = reminderSettingsRepository.getNotificationDefaults()
    val tagIdsByReminder = tagAssignmentRepository.getAll()
      .filter { it.itemType == TaggedItemType.REMINDER }
      .groupBy({ it.itemId }, { it.tagId })

    return reminders.map { reminder ->
      val group = reminder.groupId?.let { groups[it] }
      Entry(
        original = reminder,
        snapshot = SmartListReminderSnapshot(
          reminder = reminder.withLocalEventDateTime(),
          resolvedPriority = reminder.notification.resolve(group?.notification, defaults).priority,
          tagIds = tagIdsByReminder[reminder.uuId]?.toSet() ?: emptySet()
        )
      )
    }
  }

  private fun ReminderV2.withLocalEventDateTime(): ReminderV2 {
    val eventDateTime = schedule.eventDateTime ?: return this
    return copy(schedule = schedule.copy(eventDateTime = dateTimeManager.utcToLocal(eventDateTime)))
  }

  private class Entry(
    val original: ReminderV2,
    val snapshot: SmartListReminderSnapshot
  )
}
