package com.github.naz013.common.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal class AmbientSoundControllerImpl(
  private val player: AmbientSoundPlayer,
  private val audioFocus: AmbientAudioFocus,
) : AmbientSoundController {

  private val selections = AmbientSoundSource.entries.associateWith { MutableStateFlow(AmbientSoundSelection()) }

  /** Running sources, the one with priority last. */
  private val runningSources = mutableListOf<AmbientSoundSource>()
  private var playingSound: AmbientSound? = null
  private var hasFocus = false
  private var isInterrupted = false

  override fun selection(source: AmbientSoundSource): StateFlow<AmbientSoundSelection> =
    selectionOf(source).asStateFlow()

  @Synchronized
  override fun select(source: AmbientSoundSource, sound: AmbientSound) {
    selectionOf(source).value = AmbientSoundSelection(sound = sound)
    onUserRequest(source)
  }

  @Synchronized
  override fun toggleMute(source: AmbientSoundSource) {
    selectionOf(source).update { it.copy(isMuted = !it.isMuted) }
    if (selectionOf(source).value.isMuted) refresh() else onUserRequest(source)
  }

  @Synchronized
  override fun setRunning(source: AmbientSoundSource, isRunning: Boolean) {
    if (isRunning == source in runningSources) return
    if (isRunning) runningSources.add(source) else runningSources.remove(source)
    refresh()
  }

  @Synchronized
  override fun endSession(source: AmbientSoundSource) {
    runningSources.remove(source)
    selectionOf(source).value = AmbientSoundSelection()
    refresh()
  }

  @Synchronized
  private fun onAudioFocusEvent(event: AudioFocusEvent) {
    if (!hasFocus) return
    when (event) {
      AudioFocusEvent.Gained -> isInterrupted = false
      AudioFocusEvent.LostTransient -> {
        isInterrupted = true
        stopPlayer()
      }
      // Another app took over for good: stay quiet until the user unmutes.
      AudioFocusEvent.Lost -> muteAll()
    }
    refresh()
  }

  private fun selectionOf(source: AmbientSoundSource) = selections.getValue(source)

  private fun onUserRequest(source: AmbientSoundSource) {
    if (runningSources.remove(source)) runningSources.add(source)
    // An explicit choice must not wait for a focus gain that may never come.
    if (isInterrupted) releaseFocus()
    refresh()
  }

  private fun refresh() {
    val sound = runningSources.asReversed()
      .map { selectionOf(it).value }
      .firstOrNull { it.sound != AmbientSound.Off && !it.isMuted }
      ?.sound
    if (sound == null) {
      stopPlayer()
      releaseFocus()
      return
    }
    if (!hasFocus) {
      hasFocus = audioFocus.request(::onAudioFocusEvent)
      if (!hasFocus) {
        muteAll()
        return
      }
    }
    if (isInterrupted || sound == playingSound) return
    player.play(sound)
    playingSound = sound
  }

  private fun muteAll() {
    selections.values.forEach { flow ->
      flow.update { if (it.sound == AmbientSound.Off) it else it.copy(isMuted = true) }
    }
  }

  private fun stopPlayer() {
    if (playingSound == null) return
    player.stop()
    playingSound = null
  }

  private fun releaseFocus() {
    isInterrupted = false
    if (!hasFocus) return
    hasFocus = false
    audioFocus.abandon()
  }
}
