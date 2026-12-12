package com.github.naz013.common.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal object NoiseGenerator {

  /**
   * 16-bit mono PCM that loops without a click: the [fadeFrames] following the loop end are
   * cross-faded into the loop start, so the last frame flows straight into the first one.
   */
  fun loop(sound: AmbientSound, frames: Int, fadeFrames: Int, random: Random = Random.Default): ShortArray {
    require(fadeFrames in 0..frames) { "fadeFrames must be within 0..frames" }
    val source = generate(sound, frames + fadeFrames, random)
    val loop = source.copyOf(frames)
    for (i in 0 until fadeFrames) {
      val angle = i.toDouble() / fadeFrames * PI / 2
      loop[i] = (source[frames + i] * cos(angle) + source[i] * sin(angle)).toFloat()
    }
    return ShortArray(frames) { (loop[it].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort() }
  }

  private fun generate(sound: AmbientSound, size: Int, random: Random): FloatArray {
    val white = { random.nextFloat() * 2f - 1f }
    return when (sound) {
      AmbientSound.Off -> FloatArray(size)
      AmbientSound.White -> FloatArray(size) { white() * WHITE_GAIN }
      AmbientSound.Pink -> pink(size, white)
      AmbientSound.Brown -> brown(size, white)
    }
  }

  // Paul Kellet's refined pink noise filter.
  private fun pink(size: Int, white: () -> Float): FloatArray {
    var b0 = 0f
    var b1 = 0f
    var b2 = 0f
    var b3 = 0f
    var b4 = 0f
    var b5 = 0f
    var b6 = 0f
    return FloatArray(size) {
      val w = white()
      b0 = 0.99886f * b0 + w * 0.0555179f
      b1 = 0.99332f * b1 + w * 0.0750759f
      b2 = 0.96900f * b2 + w * 0.1538520f
      b3 = 0.86650f * b3 + w * 0.3104856f
      b4 = 0.55000f * b4 + w * 0.5329522f
      b5 = -0.7616f * b5 - w * 0.0168980f
      val value = b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362f
      b6 = w * 0.115926f
      value * PINK_GAIN
    }
  }

  private fun brown(size: Int, white: () -> Float): FloatArray {
    var last = 0f
    return FloatArray(size) {
      last = (last + BROWN_STEP * white()) / (1f + BROWN_STEP)
      last * BROWN_GAIN
    }
  }

  private const val WHITE_GAIN = 0.25f
  private const val PINK_GAIN = 0.08f
  private const val BROWN_STEP = 0.02f
  private const val BROWN_GAIN = 2.5f
}
