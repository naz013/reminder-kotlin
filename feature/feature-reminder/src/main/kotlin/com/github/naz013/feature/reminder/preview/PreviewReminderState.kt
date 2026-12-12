package com.github.naz013.feature.reminder.preview

import com.github.naz013.ui.googletask.GoogleTaskItemState
import com.github.naz013.feature.reminder.note.UiNoteList
import com.github.naz013.ui.reminder.UiReminderPlace
import com.github.naz013.ui.reminder.UiReminderStatus
import com.github.naz013.ui.reminder.UiReminderTarget
import com.github.naz013.ui.reminder.UiReminderType
import com.github.naz013.feature.reminder.build.valuedialog.controller.attachments.AttachmentFile
import com.github.naz013.feature.reminder.preview.data.UiCalendarEventList
import com.github.naz013.ui.tag.TagChipState

internal data class PreviewReminderState(
  val id: String = "",
  val isLoading: Boolean = true,
  val status: UiReminderStatus? = null,
  val summary: String = "",
  val description: String? = null,
  val dueDateTime: String? = null,
  val before: String? = null,
  val repeat: String = "",
  val repeatFromText: String? = null,
  val repeatLimitText: String? = null,
  val isRepeatLimitReached: Boolean = false,
  val repeatUntilText: String? = null,
  val triggeredCountText: String? = null,
  val snoozedCountText: String? = null,
  val remaining: String? = null,
  val groupTitle: String? = null,
  /** "Waiting for <title>" while this reminder is held back by a predecessor, else null. */
  val waitingForText: String? = null,
  val priorityTitle: String = "",
  val target: UiReminderTarget? = null,
  val targetType: UiReminderType? = null,
  val rawTarget: String = "",
  val attachments: List<AttachmentFile> = emptyList(),
  val subTasks: List<UiPreviewSubTask> = emptyList(),
  val places: List<UiReminderPlace> = emptyList(),
  val placesHeader: String = "",
  val note: UiNoteList? = null,
  val googleTask: GoogleTaskItemState? = null,
  val calendarEvents: List<UiCalendarEventList> = emptyList(),
  val canCopy: Boolean = false,
  val canDelete: Boolean = false,
  val isPinned: Boolean = false,
  val isCritical: Boolean = false,
  val showSyncToCloud: Boolean = false,
  val showDeleteConfirm: Boolean = false,
  val tags: List<TagChipState> = emptyList(),
  val isOfflineOnly: Boolean = false,
  val workflowRulesVisible: Boolean = false,
  val focusedMinutesTotal: Int? = null,
)

internal data class UiPreviewSubTask(
  val id: String,
  val text: String,
  val isChecked: Boolean,
)
