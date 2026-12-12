package com.github.naz013.common.audio

import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AmbientSoundControllerImplTest {

  private val player = mockk<AmbientSoundPlayer>(relaxed = true)
  private val audioFocus = mockk<AmbientAudioFocus>(relaxed = true)
  private val focusListener = slot<(AudioFocusEvent) -> Unit>()

  private lateinit var controller: AmbientSoundControllerImpl

  @Before
  fun setUp() {
    every { audioFocus.request(capture(focusListener)) } returns true
    controller = AmbientSoundControllerImpl(player, audioFocus)
  }

  @Test
  fun `a running source with a chosen sound starts playing it`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)

    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)

    verify(exactly = 1) { player.play(AmbientSound.White) }
  }

  @Test
  fun `choosing a sound while the source is idle does not start playing`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)

    verify(exactly = 0) { player.play(any()) }
    verify(exactly = 0) { audioFocus.request(any()) }
  }

  @Test
  fun `a source with the sound turned off never requests audio focus`() {
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)

    verify(exactly = 0) { audioFocus.request(any()) }
    verify(exactly = 0) { player.play(any()) }
  }

  @Test
  fun `setting the same running state twice plays the sound only once`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.Pink)

    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)

    verify(exactly = 1) { player.play(AmbientSound.Pink) }
  }

  @Test
  fun `pausing a source stops the player and gives up audio focus`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)

    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = false)

    verify { player.stop() }
    verify { audioFocus.abandon() }
  }

  @Test
  fun `resuming a paused source starts the sound again`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = false)

    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)

    verify(exactly = 2) { player.play(AmbientSound.White) }
  }

  @Test
  fun `the source started last takes over from a source already playing`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)
    controller.select(AmbientSoundSource.Routine, AmbientSound.Pink)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)

    controller.setRunning(AmbientSoundSource.Routine, isRunning = true)

    verifyOrder {
      player.play(AmbientSound.White)
      player.play(AmbientSound.Pink)
    }
  }

  @Test
  fun `the previous source resumes once the one that took over stops`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)
    controller.select(AmbientSoundSource.Routine, AmbientSound.Pink)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)
    controller.setRunning(AmbientSoundSource.Routine, isRunning = true)

    controller.setRunning(AmbientSoundSource.Routine, isRunning = false)

    verifyOrder {
      player.play(AmbientSound.White)
      player.play(AmbientSound.Pink)
      player.play(AmbientSound.White)
    }
  }

  @Test
  fun `a source with the sound turned off does not take over from a playing source`() {
    controller.select(AmbientSoundSource.Routine, AmbientSound.Brown)
    controller.setRunning(AmbientSoundSource.Routine, isRunning = true)

    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)

    verify(exactly = 1) { player.play(AmbientSound.Brown) }
    verify(exactly = 1) { player.play(any()) }
  }

  @Test
  fun `a muted source does not play and the other running source is heard`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)
    controller.select(AmbientSoundSource.Routine, AmbientSound.Pink)
    controller.setRunning(AmbientSoundSource.Routine, isRunning = true)
    controller.toggleMute(AmbientSoundSource.Pomodoro)

    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)

    verify(exactly = 1) { player.play(AmbientSound.Pink) }
    verify(exactly = 0) { player.play(AmbientSound.White) }
  }

  @Test
  fun `muting the playing sound stops the player and unmuting starts it again`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)

    controller.toggleMute(AmbientSoundSource.Pomodoro)
    assertTrue(controller.selection(AmbientSoundSource.Pomodoro).value.isMuted)
    verify { player.stop() }

    controller.toggleMute(AmbientSoundSource.Pomodoro)

    assertFalse(controller.selection(AmbientSoundSource.Pomodoro).value.isMuted)
    verify(exactly = 2) { player.play(AmbientSound.White) }
  }

  @Test
  fun `choosing a new sound clears a previous mute`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)
    controller.toggleMute(AmbientSoundSource.Pomodoro)

    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.Brown)

    val selection = controller.selection(AmbientSoundSource.Pomodoro).value
    assertEquals(AmbientSoundSelection(AmbientSound.Brown, isMuted = false), selection)
  }

  @Test
  fun `ending a session stops the sound and forgets the choice`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)

    controller.endSession(AmbientSoundSource.Pomodoro)

    verify { player.stop() }
    verify { audioFocus.abandon() }
    assertEquals(AmbientSoundSelection(), controller.selection(AmbientSoundSource.Pomodoro).value)
  }

  @Test
  fun `ending one session keeps the other source playing`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)
    controller.select(AmbientSoundSource.Routine, AmbientSound.Pink)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)
    controller.setRunning(AmbientSoundSource.Routine, isRunning = true)

    controller.endSession(AmbientSoundSource.Routine)

    verifyOrder {
      player.play(AmbientSound.White)
      player.play(AmbientSound.Pink)
      player.play(AmbientSound.White)
    }
    assertEquals(AmbientSoundSelection(AmbientSound.White), controller.selection(AmbientSoundSource.Pomodoro).value)
  }

  @Test
  fun `a denied audio focus mutes the chosen sound instead of playing it`() {
    every { audioFocus.request(any()) } returns false
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)

    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)

    verify(exactly = 0) { player.play(any()) }
    assertTrue(controller.selection(AmbientSoundSource.Pomodoro).value.isMuted)
  }

  @Test
  fun `a transient focus loss stops the sound and the gain resumes it`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)

    focusListener.captured(AudioFocusEvent.LostTransient)
    focusListener.captured(AudioFocusEvent.Gained)

    verifyOrder {
      player.play(AmbientSound.White)
      player.stop()
      player.play(AmbientSound.White)
    }
  }

  @Test
  fun `a permanent focus loss mutes the sound until the user unmutes it`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)

    focusListener.captured(AudioFocusEvent.Lost)

    assertTrue(controller.selection(AmbientSoundSource.Pomodoro).value.isMuted)
    verify { player.stop() }
    verify { audioFocus.abandon() }

    focusListener.captured(AudioFocusEvent.Gained)

    verify(exactly = 1) { player.play(AmbientSound.White) }
  }

  @Test
  fun `choosing a sound during a transient focus loss plays it right away`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)
    focusListener.captured(AudioFocusEvent.LostTransient)

    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.Pink)

    verify(exactly = 1) { player.play(AmbientSound.Pink) }
  }

  @Test
  fun `focus events after the sound stopped are ignored`() {
    controller.select(AmbientSoundSource.Pomodoro, AmbientSound.White)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)
    controller.setRunning(AmbientSoundSource.Pomodoro, isRunning = false)

    focusListener.captured(AudioFocusEvent.Gained)

    verify(exactly = 1) { player.play(AmbientSound.White) }
    verify(exactly = 1) { player.stop() }
  }
}
