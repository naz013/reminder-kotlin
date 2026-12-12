package com.github.naz013.feature.pomodoro.compose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.naz013.common.audio.AmbientSound
import com.github.naz013.common.audio.AmbientSoundController
import com.github.naz013.common.audio.AmbientSoundSource
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.feature.pomodoro.engine.PomodoroEngineState
import com.github.naz013.feature.pomodoro.engine.PomodoroMode
import com.github.naz013.feature.pomodoro.engine.PomodoroTimerEngine
import com.github.naz013.logic.reminder.usecase.CompleteReminderUseCase
import com.github.naz013.repository.ReminderV2Repository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal class PomodoroTimerViewModel(
  initialLinkedReminderId: String?,
  private val pomodoroTimerEngine: PomodoroTimerEngine,
  private val reminderV2Repository: ReminderV2Repository,
  private val completeReminderUseCase: CompleteReminderUseCase,
  private val dispatcherProvider: DispatcherProvider,
  private val ambientSoundController: AmbientSoundController,
) : ViewModel() {

  private val linkedReminderSummary = pomodoroTimerEngine.state
    .map { it.linkedReminderId }
    .distinctUntilChanged()
    .map { id -> id?.let { reminderV2Repository.getById(it)?.summary } }
    .flowOn(dispatcherProvider.io())
  private val completionPrompt = pomodoroTimerEngine.completedLinkedReminderId
    .map { id -> id?.let { findOpenReminder(it) }?.let { UiCompletionPrompt(it.uuId, it.summary) } }
    .flowOn(dispatcherProvider.io())
  private val reminderPickerVisible = MutableStateFlow(false)
  private val availableReminders = MutableStateFlow<List<UiPickableReminder>>(emptyList())

  val state: StateFlow<PomodoroScreenState> = combine(
    pomodoroTimerEngine.state,
    linkedReminderSummary,
    reminderPickerVisible,
    availableReminders,
    completionPrompt,
  ) { engineState, summary, pickerVisible, reminders, prompt ->
    engineState.toScreenState(summary, pickerVisible, reminders, prompt)
  }.combine(ambientSoundController.selection(AmbientSoundSource.Pomodoro)) { screenState, ambientSound ->
    screenState.copy(ambientSound = ambientSound)
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PomodoroScreenState())

  init {
    if (initialLinkedReminderId != null) {
      if (pomodoroTimerEngine.state.value.isRunning) {
        pomodoroTimerEngine.linkReminder(initialLinkedReminderId)
      } else {
        pomodoroTimerEngine.start(initialLinkedReminderId)
      }
    }
  }

  fun onStartClick() {
    if (pomodoroTimerEngine.state.value.mode == PomodoroMode.Idle) {
      pomodoroTimerEngine.start(pomodoroTimerEngine.state.value.linkedReminderId)
    }
  }

  fun onPauseResumeClick() {
    val current = pomodoroTimerEngine.state.value
    if (current.isPaused) pomodoroTimerEngine.resume() else pomodoroTimerEngine.pause()
  }

  fun onSkipToBreakClick() {
    pomodoroTimerEngine.skipToBreak()
  }

  fun onStopClick() {
    pomodoroTimerEngine.stop(discard = false)
  }

  fun onAmbientSoundSelected(sound: AmbientSound) {
    ambientSoundController.select(AmbientSoundSource.Pomodoro, sound)
  }

  fun onAmbientSoundMuteToggle() {
    ambientSoundController.toggleMute(AmbientSoundSource.Pomodoro)
  }

  fun onLinkReminderClick() {
    reminderPickerVisible.value = true
    viewModelScope.launch(dispatcherProvider.io()) {
      val reminders = reminderV2Repository.getAll(active = true, removed = false)
        .map { UiPickableReminder(id = it.uuId, summary = it.summary) }
      availableReminders.value = reminders
    }
  }

  fun onReminderPickerDismiss() {
    reminderPickerVisible.value = false
  }

  fun onReminderPicked(reminder: UiPickableReminder) {
    reminderPickerVisible.value = false
    if (pomodoroTimerEngine.state.value.mode == PomodoroMode.Idle) {
      pomodoroTimerEngine.start(reminder.id)
    } else {
      pomodoroTimerEngine.linkReminder(reminder.id)
    }
  }

  fun onCompleteReminderClick() {
    val reminderId = pomodoroTimerEngine.completedLinkedReminderId.value ?: return
    pomodoroTimerEngine.consumeCompletedLink()
    viewModelScope.launch(dispatcherProvider.io()) {
      val reminder = findOpenReminder(reminderId) ?: return@launch
      val completed = completeReminderUseCase(reminder)
      // A repeating reminder stays linked for the next session, a finished one must not.
      if (!completed.isActive && pomodoroTimerEngine.state.value.linkedReminderId == reminderId) {
        pomodoroTimerEngine.linkReminder(null)
      }
    }
  }

  fun onCompletionPromptDismiss() {
    pomodoroTimerEngine.consumeCompletedLink()
  }

  private suspend fun findOpenReminder(reminderId: String): ReminderV2? =
    reminderV2Repository.getById(reminderId)?.takeIf { it.isActive && !it.isRemoved }

  private fun PomodoroEngineState.toScreenState(
    summary: String?,
    pickerVisible: Boolean,
    reminders: List<UiPickableReminder>,
    prompt: UiCompletionPrompt?,
  ): PomodoroScreenState = PomodoroScreenState(
    mode = mode,
    isRunning = isRunning,
    isPaused = isPaused,
    remainingSeconds = remainingSeconds,
    totalSeconds = totalSeconds,
    timeLabel = formatTime(remainingSeconds),
    progress = if (totalSeconds > 0) remainingSeconds / totalSeconds.toFloat() else 0f,
    completedWorkSessionsToday = completedWorkSessionsToday,
    linkedReminderId = linkedReminderId,
    linkedReminderSummary = summary,
    isReminderPickerVisible = pickerVisible,
    availableReminders = reminders,
    completionPrompt = prompt,
  )

  private fun formatTime(totalSeconds: Int): String {
    val minutes = totalSeconds / SECONDS_PER_MINUTE
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    return "%02d:%02d".format(minutes, seconds)
  }

  companion object {
    private const val STOP_TIMEOUT_MS = 5000L
    private const val SECONDS_PER_MINUTE = 60
  }
}
