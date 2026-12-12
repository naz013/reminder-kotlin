package com.github.naz013.common.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class NoiseGeneratorTest {

  @Test
  fun `loop has exactly the requested number of frames`() {
    val samples = NoiseGenerator.loop(AmbientSound.White, frames = 1_000, fadeFrames = 100, random = Random(1))

    assertEquals(1_000, samples.size)
  }

  @Test
  fun `turned off sound produces silence`() {
    val samples = NoiseGenerator.loop(AmbientSound.Off, frames = 500, fadeFrames = 50, random = Random(1))

    assertTrue(samples.all { it.toInt() == 0 })
  }

  @Test
  fun `white noise is audible and never leaves the 16-bit range`() {
    val samples = NoiseGenerator.loop(AmbientSound.White, frames = 2_000, fadeFrames = 100, random = Random(2))

    assertTrue(samples.any { it.toInt() != 0 })
    assertTrue(samples.all { it in Short.MIN_VALUE..Short.MAX_VALUE })
  }

  @Test
  fun `pink and brown noise stay within the 16-bit range`() {
    listOf(AmbientSound.Pink, AmbientSound.Brown).forEach { sound ->
      val samples = NoiseGenerator.loop(sound, frames = 2_000, fadeFrames = 100, random = Random(3))

      assertTrue(samples.any { it.toInt() != 0 })
      assertTrue(samples.all { it >= Short.MIN_VALUE && it <= Short.MAX_VALUE })
    }
  }

  @Test
  fun `same seed produces the same loop`() {
    val first = NoiseGenerator.loop(AmbientSound.Brown, frames = 800, fadeFrames = 80, random = Random(7))
    val second = NoiseGenerator.loop(AmbientSound.Brown, frames = 800, fadeFrames = 80, random = Random(7))

    assertTrue(first.contentEquals(second))
  }

  @Test
  fun `different sounds with the same seed produce different loops`() {
    val white = NoiseGenerator.loop(AmbientSound.White, frames = 800, fadeFrames = 0, random = Random(7))
    val pink = NoiseGenerator.loop(AmbientSound.Pink, frames = 800, fadeFrames = 0, random = Random(7))

    assertFalse(white.contentEquals(pink))
  }

  @Test
  fun `loop without a crossfade starts from the beginning of the noise stream`() {
    val withoutFade = NoiseGenerator.loop(AmbientSound.White, frames = 300, fadeFrames = 0, random = Random(9))
    val longer = NoiseGenerator.loop(AmbientSound.White, frames = 600, fadeFrames = 0, random = Random(9))

    assertTrue(withoutFade.contentEquals(longer.copyOf(300)))
  }

  @Test
  fun `crossfade changes the opening frames of the loop`() {
    val plain = NoiseGenerator.loop(AmbientSound.White, frames = 300, fadeFrames = 0, random = Random(4))
    val faded = NoiseGenerator.loop(AmbientSound.White, frames = 300, fadeFrames = 50, random = Random(4))

    assertNotEquals(plain.first(), faded.first())
    assertTrue(plain.copyOfRange(50, 300).contentEquals(faded.copyOfRange(50, 300)))
  }

  @Test(expected = IllegalArgumentException::class)
  fun `rejects a crossfade longer than the loop`() {
    NoiseGenerator.loop(AmbientSound.White, frames = 100, fadeFrames = 101, random = Random(1))
  }
}
