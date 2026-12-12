package com.github.naz013.common.audio

import kotlinx.coroutines.flow.StateFlow

/**
 * App-wide owner of the offline ambient noise. Timer engines report when they are running, screens
 * forward the user's choice. When both sources want sound, the most recently started or chosen one
 * wins and the other takes over again once it stops.
 */
interface AmbientSoundController {
  fun selection(source: AmbientSoundSource): StateFlow<AmbientSoundSelection>

  fun select(source: AmbientSoundSource, sound: AmbientSound)

  fun toggleMute(source: AmbientSoundSource)

  /** Sound is only audible for a [source] while it is running; safe to call repeatedly. */
  fun setRunning(source: AmbientSoundSource, isRunning: Boolean)

  /** The timer ended or was cancelled: stops its sound and forgets the choice. */
  fun endSession(source: AmbientSoundSource)
}
