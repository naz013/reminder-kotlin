package com.github.naz013.common.audio

enum class AmbientSound {
  Off,
  White,
  Pink,
  Brown,
}

/** Who drives the ambient sound: each timer keeps its own choice, but only one is ever audible. */
enum class AmbientSoundSource {
  Pomodoro,
  Routine,
}

data class AmbientSoundSelection(
  val sound: AmbientSound = AmbientSound.Off,
  val isMuted: Boolean = false,
)
