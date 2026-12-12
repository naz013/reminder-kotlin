package com.github.naz013.feature.reminder.build

import com.github.naz013.feature.reminder.build.logic.builderstate.ReminderPrediction
import com.github.naz013.ui.tag.TagChipState

internal data class BuildReminderState(
  val isLoadingForEdit: Boolean = false,
  val builderItems: List<UiBuilderItem> = emptyList(),
  val prediction: ReminderPrediction? = null,
  val canSave: Boolean = false,
  val canRemove: Boolean = false,
  val isRemoved: Boolean = false,
  val canSaveAsPreset: Boolean = false,
  val saveAsPresetChecked: Boolean = false,
  val presetName: String = "",
  /** Only shown while creating a brand-new reminder ([BuildReminderViewModel.originalV2] null) -
   * the flag can't be turned on for an already-persisted reminder. */
  val canSetOfflineOnly: Boolean = false,
  val offlineOnlyChecked: Boolean = false,
  /** Opt-in alarm-clock-style escalation: repeats, bypasses Do Not Disturb, wakes the screen.
   * See [com.github.naz013.domain.reminder.v2.ReminderV2.isCritical]. */
  val isCriticalChecked: Boolean = false,
  /** Shown only for countdown reminders on API 36+. */
  val canShowLiveUpdate: Boolean = false,
  val liveUpdateChecked: Boolean = false,
  /** Shown only for date based recurring reminders. */
  val canRepeatFromCompletion: Boolean = false,
  val repeatFromCompletion: Boolean = false,
  val iconIndex: Int? = null,
  val colorIndex: Int? = null,
  val startAfterReminderId: String? = null,
  val startAfterTitle: String? = null,
  /** Non-null while the start-after picker sheet is open. */
  val startAfterCandidates: List<UiStartAfterCandidate>? = null,
  val editingItem: Pair<Int, BuilderItem<*>>? = null,
  val isFromFile: Boolean = false,
  val hasSameInDb: Boolean = false,
  val is24HourFormat: Boolean = true,
  val hapticFeedbackEnabled: Boolean = true,
  val allTags: List<TagChipState> = emptyList(),
  val selectedTagIds: Set<String> = emptySet(),
) {
  val hasColor: Boolean get() = colorIndex != null
  val colorPickerIndex: Int get() = colorIndex ?: NO_COLOR_SELECTION

  private companion object {
    const val NO_COLOR_SELECTION = -1
  }
}
