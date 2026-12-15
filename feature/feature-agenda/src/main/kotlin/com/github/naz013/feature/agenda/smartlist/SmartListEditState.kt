package com.github.naz013.feature.agenda.smartlist

import androidx.compose.ui.graphics.Color
import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.smartlist.SmartListDateWindow
import com.github.naz013.domain.smartlist.SmartListSortMode
import com.github.naz013.domain.smartlist.TagMatchMode

internal data class SmartListOption(
  val id: String,
  val title: String
)

internal data class SmartListEditState(
  val id: String? = null,
  val name: String = "",
  val nameError: Boolean = false,
  val iconIndex: Int? = null,
  val colorPosition: Int = 0,
  val pinned: Boolean = false,
  val sortMode: SmartListSortMode = SmartListSortMode.DATE,
  val groups: List<SmartListOption> = emptyList(),
  val selectedGroupIds: Set<String> = emptySet(),
  val tags: List<SmartListOption> = emptyList(),
  val selectedTagIds: Set<String> = emptySet(),
  val tagMatchMode: TagMatchMode = TagMatchMode.ANY,
  val minPriority: ReminderPriority? = null,
  val maxPriority: ReminderPriority? = null,
  val dateWindow: SmartListDateWindow = SmartListDateWindow.ANY,
  val hasLocation: Boolean? = null,
  val hasChecklist: Boolean? = null,
  val snoozedAtLeast: String = "",
  val canDelete: Boolean = false,
  val canMoveUp: Boolean = false,
  val canMoveDown: Boolean = false,
  val isDeleteConfirmationVisible: Boolean = false,
  val sliderColors: List<Color> = emptyList(),
  val hapticFeedbackEnabled: Boolean = true
)
