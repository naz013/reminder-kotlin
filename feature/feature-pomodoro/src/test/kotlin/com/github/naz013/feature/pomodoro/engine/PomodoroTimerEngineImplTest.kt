package com.github.naz013.feature.pomodoro.engine

import com.github.naz013.appwidgets.AppWidgetUpdater
import com.github.naz013.common.audio.AmbientSoundController
import com.github.naz013.common.audio.AmbientSoundSource
import com.github.naz013.feature.pomodoro.PomodoroForegroundNotifier
import com.github.naz013.feature.pomodoro.PomodoroPreferences
import com.github.naz013.feature.pomodoro.usecase.RecordPomodoroSessionUseCase
import com.github.naz013.testing.mockDispatcherProvider
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PomodoroTimerEngineImplTest {

  private val pomodoroPreferences = mockk<PomodoroPreferences>()
  private val pomodoroForegroundNotifier = mockk<PomodoroForegroundNotifier>(relaxed = true)
  private val recordPomodoroSessionUseCase = mockk<RecordPomodoroSessionUseCase>(relaxed = true)
  private val appWidgetUpdater = mockk<AppWidgetUpdater>(relaxed = true)
  private val ambientSoundController = mockk<AmbientSoundController>(relaxed = true)

  private lateinit var engine: PomodoroTimerEngineImpl

  @Before
  fun setUp() {
    every { pomodoroPreferences.workDurationMinutes } returns 25
    every { pomodoroPreferences.breakDurationMinutes } returns 5
    every { pomodoroPreferences.longBreakDurationMinutes } returns 15
    every { pomodoroPreferences.sessionsUntilLongBreak } returns 4
    every { pomodoroPreferences.autoStartNext } returns false
    coEvery { recordPomodoroSessionUseCase(any(), any(), any(), any(), any()) } returns Unit

    engine = PomodoroTimerEngineImpl(
      dispatcherProvider = mockDispatcherProvider(),
      pomodoroPreferences = pomodoroPreferences,
      pomodoroForegroundNotifier = pomodoroForegroundNotifier,
      recordPomodoroSessionUseCase = recordPomodoroSessionUseCase,
      appWidgetUpdater = appWidgetUpdater,
      ambientSoundController = ambientSoundController,
    )
  }

  @Test
  fun `start begins a work session for the configured duration`() {
    engine.start(linkedReminderId = "r1")

    val state = engine.state.value
    assertEquals(PomodoroMode.Work, state.mode)
    assertTrue(state.isRunning)
    assertFalse(state.isPaused)
    assertEquals(25 * 60, state.remainingSeconds)
    assertEquals("r1", state.linkedReminderId)
  }

  @Test
  fun `starting a session shows the foreground notification`() {
    engine.start(linkedReminderId = null)

    coVerify { pomodoroForegroundNotifier.start() }
  }

  @Test
  fun `starting a session refreshes the pomodoro widget`() {
    engine.start(linkedReminderId = null)

    coVerify { appWidgetUpdater.updatePomodoroWidget(any()) }
  }

  @Test
  fun `starting a work session makes the pomodoro ambient sound audible`() {
    engine.start(linkedReminderId = null)

    verify { ambientSoundController.setRunning(AmbientSoundSource.Pomodoro, isRunning = true) }
  }

  @Test
  fun `pausing silences the pomodoro ambient sound`() {
    engine.start(linkedReminderId = null)

    engine.pause()

    verifyOrder {
      ambientSoundController.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)
      ambientSoundController.setRunning(AmbientSoundSource.Pomodoro, isRunning = false)
    }
  }

  @Test
  fun `resuming a paused work session makes the ambient sound audible again`() {
    engine.start(linkedReminderId = null)
    engine.pause()

    engine.resume()

    verifyOrder {
      ambientSoundController.setRunning(AmbientSoundSource.Pomodoro, isRunning = false)
      ambientSoundController.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)
    }
  }

  @Test
  fun `skipping to break silences the ambient sound because breaks are quiet`() {
    engine.start(linkedReminderId = null)

    engine.skipToBreak()

    verifyOrder {
      ambientSoundController.setRunning(AmbientSoundSource.Pomodoro, isRunning = true)
      ambientSoundController.setRunning(AmbientSoundSource.Pomodoro, isRunning = false)
    }
  }

  @Test
  fun `stopping a session ends the pomodoro ambient sound session`() {
    engine.start(linkedReminderId = null)

    engine.stop(discard = true)

    verify { ambientSoundController.endSession(AmbientSoundSource.Pomodoro) }
  }

  @Test
  fun `pausing a session refreshes the pomodoro widget`() {
    engine.start(linkedReminderId = null)
    engine.pause()

    coVerify(atLeast = 2) { appWidgetUpdater.updatePomodoroWidget(any()) }
  }

  @Test
  fun `pause freezes the countdown and marks the state paused`() {
    engine.start(linkedReminderId = null)

    engine.pause()

    assertTrue(engine.state.value.isPaused)
  }

  @Test
  fun `resume clears the paused flag`() {
    engine.start(linkedReminderId = null)
    engine.pause()

    engine.resume()

    assertFalse(engine.state.value.isPaused)
  }

  @Test
  fun `stopping mid-work records an interrupted session`() {
    engine.start(linkedReminderId = "r1")

    engine.stop(discard = false)

    coVerify {
      recordPomodoroSessionUseCase(
        linkedReminderId = "r1",
        startedAt = any(),
        plannedFocusSeconds = 25 * 60,
        actualFocusSeconds = any(),
        wasCompleted = false,
      )
    }
    assertEquals(PomodoroMode.Idle, engine.state.value.mode)
    assertFalse(engine.state.value.isRunning)
  }

  @Test
  fun `discarding a stopped session does not record it`() {
    engine.start(linkedReminderId = null)

    engine.stop(discard = true)

    coVerify(exactly = 0) { recordPomodoroSessionUseCase(any(), any(), any(), any(), any()) }
  }

  @Test
  fun `stop always tears down the foreground notification`() {
    engine.start(linkedReminderId = null)

    engine.stop(discard = false)

    coVerify { pomodoroForegroundNotifier.stop() }
  }

  @Test
  fun `skipping to break records the work session and switches mode`() {
    engine.start(linkedReminderId = null)

    engine.skipToBreak()

    coVerify { recordPomodoroSessionUseCase(any(), any(), any(), any(), wasCompleted = false) }
    assertEquals(PomodoroMode.Break, engine.state.value.mode)
    assertEquals(5 * 60, engine.state.value.remainingSeconds)
  }

  @Test
  fun `skipping to break is a no-op outside a work session`() {
    engine.skipToBreak()

    assertEquals(PomodoroMode.Idle, engine.state.value.mode)
    coVerify(exactly = 0) { recordPomodoroSessionUseCase(any(), any(), any(), any(), any()) }
  }

  @Test
  fun `linking a reminder while a session runs updates the link without restarting the timer`() {
    engine.start(linkedReminderId = null)
    val remainingBefore = engine.state.value.remainingSeconds

    engine.linkReminder("r2")

    val state = engine.state.value
    assertEquals("r2", state.linkedReminderId)
    assertEquals(PomodoroMode.Work, state.mode)
    assertTrue(state.isRunning)
    assertEquals(remainingBefore, state.remainingSeconds)
  }

  @Test
  fun `unlinking a running session clears the linked reminder`() {
    engine.start(linkedReminderId = "r1")

    engine.linkReminder(null)

    assertNull(engine.state.value.linkedReminderId)
  }

  @Test
  fun `a reminder linked mid-session is the one recorded when the session is stopped`() {
    engine.start(linkedReminderId = null)
    engine.linkReminder("r2")

    engine.stop(discard = false)

    coVerify {
      recordPomodoroSessionUseCase(
        linkedReminderId = "r2",
        startedAt = any(),
        plannedFocusSeconds = 25 * 60,
        actualFocusSeconds = any(),
        wasCompleted = false,
      )
    }
  }

  @Test
  fun `stopping a linked session does not mark its reminder as completed`() {
    engine.start(linkedReminderId = "r1")

    engine.stop(discard = false)

    assertNull(engine.completedLinkedReminderId.value)
  }

  @Test
  fun `skipping to break does not mark the linked reminder as completed`() {
    engine.start(linkedReminderId = "r1")

    engine.skipToBreak()

    assertNull(engine.completedLinkedReminderId.value)
  }

  @Test
  fun `a fully completed linked session exposes its reminder as the completed link`() {
    every { pomodoroPreferences.workDurationMinutes } returns 0
    engine.start(linkedReminderId = "r1")

    val completed = awaitCompletedLink()

    assertEquals("r1", completed)
    coVerify {
      recordPomodoroSessionUseCase(
        linkedReminderId = "r1",
        startedAt = any(),
        plannedFocusSeconds = 0,
        actualFocusSeconds = 0,
        wasCompleted = true,
      )
    }
  }

  @Test
  fun `a completed session linked mid-run exposes the newly linked reminder`() {
    every { pomodoroPreferences.workDurationMinutes } returns 0
    engine.start(linkedReminderId = null)
    engine.linkReminder("r2")

    assertEquals("r2", awaitCompletedLink())
  }

  @Test
  fun `a completed session without a linked reminder exposes no completed link`() {
    every { pomodoroPreferences.workDurationMinutes } returns 0
    engine.start(linkedReminderId = null)

    awaitCompletedSession()

    assertNull(engine.completedLinkedReminderId.value)
  }

  @Test
  fun `consuming the completed link clears it`() {
    every { pomodoroPreferences.workDurationMinutes } returns 0
    engine.start(linkedReminderId = "r1")
    awaitCompletedLink()

    engine.consumeCompletedLink()

    assertNull(engine.completedLinkedReminderId.value)
  }

  @Test
  fun `a reminder linked during a break stays linked after the break ends`() {
    every { pomodoroPreferences.breakDurationMinutes } returns 0
    engine.start(linkedReminderId = null)
    engine.skipToBreak()
    engine.linkReminder("r2")

    val idle = runBlocking {
      withTimeout(COMPLETION_TIMEOUT_MS) {
        engine.state.first { it.mode == PomodoroMode.Idle }
      }
    }

    assertEquals("r2", idle.linkedReminderId)
    assertFalse(idle.isRunning)
  }

  @Test
  fun `stopping during a break clears the linked reminder`() {
    engine.start(linkedReminderId = "r1")
    engine.skipToBreak()

    engine.stop(discard = false)

    assertNull(engine.state.value.linkedReminderId)
  }

  private fun awaitCompletedLink(): String? = runBlocking {
    withTimeout(COMPLETION_TIMEOUT_MS) {
      engine.completedLinkedReminderId.first { it != null }
    }
  }

  private fun awaitCompletedSession() {
    runBlocking {
      withTimeout(COMPLETION_TIMEOUT_MS) {
        engine.state.first { it.completedWorkSessionsToday > 0 }
      }
    }
  }

  private companion object {
    // The engine ticks once per second on real time, so a zero-length work session completes within ~1s.
    const val COMPLETION_TIMEOUT_MS = 5_000L
  }
}
