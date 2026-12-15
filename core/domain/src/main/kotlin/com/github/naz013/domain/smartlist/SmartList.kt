package com.github.naz013.domain.smartlist

import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.sync.SyncState
import java.util.UUID

data class SmartList(
  val id: String = UUID.randomUUID().toString(),
  val name: String = "",
  val icon: String = "",
  val color: Int = 0,
  val sortOrder: Int = 0,
  val pinned: Boolean = false,
  val sortMode: SmartListSortMode = SmartListSortMode.DATE,
  val criteria: SmartListCriteria = SmartListCriteria(),
  val version: Long = 0L,
  val syncState: SyncState = SyncState.WaitingForUpload
)

/** Every field is a filter; the default value means "do not filter on this". */
data class SmartListCriteria(
  val groupIds: List<String> = emptyList(),
  val tagIds: List<String> = emptyList(),
  val tagMatchMode: TagMatchMode = TagMatchMode.ANY,
  val minPriority: ReminderPriority? = null,
  val maxPriority: ReminderPriority? = null,
  val dateWindow: SmartListDateWindow = SmartListDateWindow.ANY,
  val hasLocation: Boolean? = null,
  val hasChecklist: Boolean? = null,
  val snoozedAtLeast: Int? = null
)

enum class TagMatchMode {
  ANY,
  ALL
}

enum class SmartListDateWindow {
  ANY,
  OVERDUE,
  TODAY,
  NEXT_7_DAYS,
  THIS_MONTH,
  NO_DATE
}

enum class SmartListSortMode {
  DATE,
  PRIORITY,
  NAME,
  CREATED
}
