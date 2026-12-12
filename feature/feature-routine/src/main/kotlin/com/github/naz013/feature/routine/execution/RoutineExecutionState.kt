package com.github.naz013.feature.routine.execution

import com.github.naz013.common.audio.AmbientSoundSelection

internal sealed interface RoutineExecutionState {
  data object Loading : RoutineExecutionState

  data class Running(
    val routineTitle: String,
    val stepIndex: Int,
    val stepCount: Int,
    val stepTitle: String,
    val scheduledTimeLabel: String?,
    val isTimed: Boolean,
    val remainingSeconds: Int,
    val timeLabel: String,
    val progress: Float,
    val isPaused: Boolean,
    val isFirstStep: Boolean,
    /** Null when ambient sound is not available (PRO only). */
    val ambientSound: AmbientSoundSelection? = null,
  ) : RoutineExecutionState

  data class Finished(
    val totalTimeLabel: String,
    val completedCount: Int,
    val totalCount: Int,
  ) : RoutineExecutionState
}
