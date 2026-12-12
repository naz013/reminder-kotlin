package com.github.naz013.feature.pomodoro.compose

import com.github.naz013.common.audio.AmbientSoundController
import com.github.naz013.common.audio.AmbientSound
import com.github.naz013.common.audio.AmbientSoundSelection
import com.github.naz013.common.audio.AmbientSoundSource
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.feature.pomodoro.engine.PomodoroEngineState
import com.github.naz013.feature.pomodoro.engine.PomodoroMode
import com.github.naz013.feature.pomodoro.engine.PomodoroTimerEngine
import com.github.naz013.logic.reminder.usecase.CompleteReminderUseCase
import com.github.naz013.repository.ReminderV2Repository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class PomodoroTimerViewModelTest {

  private val engineState = MutableStateFlow(PomodoroEngineState())
  private val completedLink = MutableStateFlow<String?>(null)
  private val pomodoroTimerEngine = mockk<PomodoroTimerEngine>(relaxed = true)
  private val reminderV2Repository = mockk<ReminderV2Repository>()
  private val completeReminderUseCase = mockk<CompleteReminderUseCase>()
  private val dispatcherProvider = mockk<DispatcherProvider>()
  private val ambientSelection = MutableStateFlow(AmbientSoundSelection())
  private val ambientSoundController = mockk<AmbientSoundController>(relaxed = true) {
    every { selection(any()) } returns ambientSelection
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    every { dispatcherProvider.default() } returns Dispatchers.Unconfined
    every { dispatcherProvider.io() } returns Dispatchers.Unconfined
    every { dispatcherProvider.main() } returns Dispatchers.Unconfined
    every { pomodoroTimerEngine.state } returns engineState
    every { pomodoroTimerEngine.completedLinkedReminderId } returns completedLink
    every { pomodoroTimerEngine.consumeCompletedLink() } answers { completedLink.value = null }
    coEvery { reminderV2Repository.getById(any()) } returns null
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `starts a session for the initial reminder when the timer is idle`() = runTest {
    createViewModel(initialLinkedReminderId = "r1")

    verify { pomodoroTimerEngine.start("r1") }
  }

  @Test
  fun `links the initial reminder without restarting when a session is already running`() = runTest {
    engineState.value = runningState()

    createViewModel(initialLinkedReminderId = "r1")

    verify { pomodoroTimerEngine.linkReminder("r1") }
    verify(exactly = 0) { pomodoroTimerEngine.start(any()) }
  }

  @Test
  fun `shows the summary of the reminder the session is linked to`() = runTest {
    engineState.value = runningState(linkedReminderId = "r1")
    coEvery { reminderV2Repository.getById("r1") } returns reminder("r1", "Write report")

    val viewModel = createViewModel()

    assertEquals("Write report", viewModel.state.value.linkedReminderSummary)
  }

  @Test
  fun `shows a completion prompt when a linked session completes`() = runTest {
    coEvery { reminderV2Repository.getById("r1") } returns reminder("r1", "Write report")

    val viewModel = createViewModel()
    completedLink.value = "r1"

    assertEquals(UiCompletionPrompt("r1", "Write report"), viewModel.state.value.completionPrompt)
  }

  @Test
  fun `shows no completion prompt when the completed reminder is already inactive`() = runTest {
    coEvery { reminderV2Repository.getById("r1") } returns reminder("r1", "Write report", isActive = false)

    val viewModel = createViewModel()
    completedLink.value = "r1"

    assertNull(viewModel.state.value.completionPrompt)
  }

  @Test
  fun `shows no completion prompt when the completed reminder was removed`() = runTest {
    coEvery { reminderV2Repository.getById("r1") } returns reminder("r1", "Write report", isRemoved = true)

    val viewModel = createViewModel()
    completedLink.value = "r1"

    assertNull(viewModel.state.value.completionPrompt)
  }

  @Test
  fun `dismissing the completion prompt consumes the completed link`() = runTest {
    coEvery { reminderV2Repository.getById("r1") } returns reminder("r1", "Write report")
    val viewModel = createViewModel()
    completedLink.value = "r1"

    viewModel.onCompletionPromptDismiss()

    verify { pomodoroTimerEngine.consumeCompletedLink() }
    assertNull(viewModel.state.value.completionPrompt)
  }

  @Test
  fun `completing a one-off reminder marks it done and unlinks the session`() = runTest {
    val reminder = reminder("r1", "Write report")
    coEvery { reminderV2Repository.getById("r1") } returns reminder
    coEvery { completeReminderUseCase(reminder) } returns reminder.copy(isActive = false)
    engineState.value = runningState(linkedReminderId = "r1")
    completedLink.value = "r1"
    val viewModel = createViewModel()

    viewModel.onCompleteReminderClick()

    coVerify { completeReminderUseCase(reminder) }
    verify { pomodoroTimerEngine.consumeCompletedLink() }
    verify { pomodoroTimerEngine.linkReminder(null) }
  }

  @Test
  fun `completing a repeating reminder keeps the session linked to it`() = runTest {
    val reminder = reminder("r1", "Water plants")
    coEvery { reminderV2Repository.getById("r1") } returns reminder
    coEvery { completeReminderUseCase(reminder) } returns reminder.copy(isActive = true)
    engineState.value = runningState(linkedReminderId = "r1")
    completedLink.value = "r1"
    val viewModel = createViewModel()

    viewModel.onCompleteReminderClick()

    coVerify { completeReminderUseCase(reminder) }
    verify(exactly = 0) { pomodoroTimerEngine.linkReminder(null) }
  }

  @Test
  fun `completing does not unlink a session that was re-linked to another reminder`() = runTest {
    val reminder = reminder("r1", "Write report")
    coEvery { reminderV2Repository.getById("r1") } returns reminder
    coEvery { completeReminderUseCase(reminder) } returns reminder.copy(isActive = false)
    engineState.value = runningState(linkedReminderId = "r2")
    completedLink.value = "r1"
    val viewModel = createViewModel()

    viewModel.onCompleteReminderClick()

    verify(exactly = 0) { pomodoroTimerEngine.linkReminder(null) }
  }

  @Test
  fun `completing without a pending completed link does nothing`() = runTest {
    val viewModel = createViewModel()

    viewModel.onCompleteReminderClick()

    coVerify(exactly = 0) { completeReminderUseCase(any()) }
    verify(exactly = 0) { pomodoroTimerEngine.consumeCompletedLink() }
  }

  @Test
  fun `picking a reminder while idle starts a session for it`() = runTest {
    val viewModel = createViewModel()

    viewModel.onReminderPicked(UiPickableReminder(id = "r1", summary = "Write report"))

    verify { pomodoroTimerEngine.start("r1") }
    assertEquals(false, viewModel.state.value.isReminderPickerVisible)
  }

  @Test
  fun `picking a reminder during a session links it to the running session`() = runTest {
    engineState.value = runningState()
    val viewModel = createViewModel()

    viewModel.onReminderPicked(UiPickableReminder(id = "r1", summary = "Write report"))

    verify { pomodoroTimerEngine.linkReminder("r1") }
    verify(exactly = 0) { pomodoroTimerEngine.start(any()) }
  }

  @Test
  fun `shows the chosen ambient sound on the screen`() = runTest {
    ambientSelection.value = AmbientSoundSelection(sound = AmbientSound.Brown, isMuted = true)
    val viewModel = createViewModel()

    assertEquals(AmbientSoundSelection(sound = AmbientSound.Brown, isMuted = true), viewModel.state.value.ambientSound)
  }

  @Test
  fun `picking an ambient sound forwards it to the controller for the pomodoro source`() = runTest {
    val viewModel = createViewModel()

    viewModel.onAmbientSoundSelected(AmbientSound.Pink)

    verify { ambientSoundController.select(AmbientSoundSource.Pomodoro, AmbientSound.Pink) }
  }

  @Test
  fun `toggling the ambient mute forwards it to the controller for the pomodoro source`() = runTest {
    val viewModel = createViewModel()

    viewModel.onAmbientSoundMuteToggle()

    verify { ambientSoundController.toggleMute(AmbientSoundSource.Pomodoro) }
  }

  private fun TestScope.createViewModel(initialLinkedReminderId: String? = null): PomodoroTimerViewModel {
    val viewModel = PomodoroTimerViewModel(
      initialLinkedReminderId = initialLinkedReminderId,
      pomodoroTimerEngine = pomodoroTimerEngine,
      reminderV2Repository = reminderV2Repository,
      completeReminderUseCase = completeReminderUseCase,
      dispatcherProvider = dispatcherProvider,
      ambientSoundController = ambientSoundController,
    )
    backgroundScope.launch(Dispatchers.Unconfined) { viewModel.state.collect {} }
    return viewModel
  }

  private fun runningState(linkedReminderId: String? = null) = PomodoroEngineState(
    mode = PomodoroMode.Work,
    isRunning = true,
    remainingSeconds = 25 * 60,
    totalSeconds = 25 * 60,
    linkedReminderId = linkedReminderId,
  )

  private fun reminder(
    id: String,
    summary: String,
    isActive: Boolean = true,
    isRemoved: Boolean = false,
  ) = ReminderV2(
    uuId = id,
    summary = summary,
    schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 8, 2, 9, 0)),
    isActive = isActive,
    isRemoved = isRemoved,
  )
}
