package com.elementary.tasks.e2e

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.elementary.tasks.countdown.CountdownLiveUpdateController
import com.elementary.tasks.navigation.BottomNavActivity
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.routine.Routine
import com.github.naz013.domain.routine.RoutineStep
import com.github.naz013.feature.pomodoro.engine.PomodoroMode
import com.github.naz013.feature.pomodoro.engine.PomodoroTimerEngine
import com.github.naz013.feature.routine.run.RoutineRunEngine
import com.github.naz013.feature.routine.run.RoutineRunState
import com.github.naz013.featureflags.FeatureFlag
import com.github.naz013.featureflags.FeatureFlags
import com.github.naz013.repository.RoutineRepository
import com.github.naz013.repository.testfixtures.testRepositoryModule
import com.github.naz013.scheduler.JobSchedulerApi
import com.github.naz013.ui.common.R
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.test.KoinTest
import org.koin.test.inject
import org.threeten.bp.LocalDateTime
import org.threeten.bp.ZoneOffset

/**
 * Tier-B instrumented suite for Android 16+ Live Updates & ongoing timer notifications
 * (Pomodoro, Routines, and Countdown reminders).
 */
@RunWith(AndroidJUnit4::class)
class LiveUpdatesNotificationE2ETest : KoinTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<BottomNavActivity>()

  @get:Rule
  val notificationPermissionRule: TestRule =
    if (Build.VERSION.SDK_INT >= 33) {
      GrantPermissionRule.grant("android.permission.POST_NOTIFICATIONS")
    } else {
      TestRule { base, _ -> base }
    }

  private val routineRepository: RoutineRepository by inject()
  private val routineRunEngine: RoutineRunEngine by inject()
  private val pomodoroTimerEngine: PomodoroTimerEngine by inject()
  private val jobScheduler: JobSchedulerApi by inject()

  @After
  fun tearDown() {
    if (pomodoroTimerEngine.state.value.isRunning) {
      pomodoroTimerEngine.stop(discard = true)
    }
    if (routineRunEngine.state.value is RoutineRunState.Running) {
      routineRunEngine.stop()
    }
  }

  private fun r(resId: Int): String = composeRule.activity.getString(resId)

  private fun notificationManager(): NotificationManager =
    composeRule.activity.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

  private fun ensureOnHomeScreen() =
    composeRule.ensureOnHomeScreen(r(R.string.acc_add), r(R.string.accept))

  @Test
  fun routineExecution_emitsSegmentedProgressNotificationState() {
    val routineTitle = "Live Routine ${UUID.randomUUID().toString().take(8)}"
    val now = LocalDateTime.now()
    val routine =
      Routine(
        id = UUID.randomUUID().toString(),
        title = routineTitle,
        steps =
          listOf(
            RoutineStep(id = UUID.randomUUID().toString(), title = "Warm up", durationSeconds = 120, order = 0),
            RoutineStep(id = UUID.randomUUID().toString(), title = "Stretch", durationSeconds = 120, order = 1),
          ),
        createdAt = now,
        updatedAt = now,
      )
    runBlocking { routineRepository.save(routine) }

    ensureOnHomeScreen()
    val routinesLabel = r(R.string.routines)
    composeRule.waitUntil(timeoutMillis = 15_000) {
      composeRule.onAllNodesWithText(routinesLabel).fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText(routinesLabel).performScrollTo().performClick()
    composeRule.waitForIdle()

    composeRule.waitUntil(timeoutMillis = 10_000) {
      composeRule.onAllNodesWithText(routineTitle).fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText(routineTitle).performClick()
    composeRule.waitForIdle()

    val startLabel = r(R.string.start_routine)
    composeRule.waitUntil(timeoutMillis = 10_000) {
      composeRule.onAllNodesWithText(startLabel, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText(startLabel, useUnmergedTree = true).performClick()
    composeRule.waitForIdle()

    composeRule.waitUntil(timeoutMillis = 10_000) {
      routineRunEngine.state.value is RoutineRunState.Running
    }
    val running = routineRunEngine.state.value as RoutineRunState.Running
    assertEquals(2, running.stepCount)
    assertEquals(0, running.completedCount)

    composeRule.waitUntil(timeoutMillis = 10_000) {
      notificationManager().activeNotifications.any { it.id == ROUTINE_NOTIFICATION_ID }
    }
    val posted =
      notificationManager().activeNotifications.firstOrNull { it.id == ROUTINE_NOTIFICATION_ID }
    assertNotNull(posted)
    assertTrue((posted!!.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0)

    routineRunEngine.skip()
    composeRule.waitUntil(timeoutMillis = 10_000) {
      val state = routineRunEngine.state.value as? RoutineRunState.Running
      state != null && state.stepIndex == 1
    }

    routineRunEngine.stop()
    composeRule.waitUntil(timeoutMillis = 10_000) {
      notificationManager().activeNotifications.none { it.id == ROUTINE_NOTIFICATION_ID }
    }
  }

  @Test
  fun pomodoroTimer_emitsLiveProgressAndClearsOnStop() {
    ensureOnHomeScreen()
    val focusTimerLabel = r(R.string.pomodoro_focus_timer)
    composeRule.waitUntil(timeoutMillis = 15_000) {
      composeRule.onAllNodesWithText(focusTimerLabel).fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText(focusTimerLabel).performScrollTo().performClick()
    composeRule.waitForIdle()

    val startLabel = r(R.string.pomodoro_start)
    composeRule.waitUntil(timeoutMillis = 10_000) {
      composeRule.onAllNodesWithText(startLabel).fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithText(startLabel).performClick()
    composeRule.waitForIdle()

    composeRule.waitUntil(timeoutMillis = 10_000) {
      pomodoroTimerEngine.state.value.isRunning &&
        pomodoroTimerEngine.state.value.mode == PomodoroMode.Work
    }
    composeRule.waitUntil(timeoutMillis = 10_000) {
      notificationManager().activeNotifications.any { it.id == POMODORO_NOTIFICATION_ID }
    }
    val posted =
      notificationManager().activeNotifications.firstOrNull { it.id == POMODORO_NOTIFICATION_ID }
    assertNotNull(posted)
    assertTrue((posted!!.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0)

    val stopLabel = r(R.string.pomodoro_stop)
    composeRule.waitUntil(timeoutMillis = 10_000) {
      composeRule.onAllNodesWithContentDescription(stopLabel).fetchSemanticsNodes().isNotEmpty()
    }
    composeRule.onNodeWithContentDescription(stopLabel).performClick()
    composeRule.waitForIdle()

    composeRule.waitUntil(timeoutMillis = 10_000) {
      !pomodoroTimerEngine.state.value.isRunning &&
        notificationManager().activeNotifications.none { it.id == POMODORO_NOTIFICATION_ID }
    }
    assertFalse(pomodoroTimerEngine.state.value.isRunning)
  }

  @Test
  fun countdownLiveUpdate_postsOngoingNotificationOnApi36AndClearsOnCancel() {
    val now = LocalDateTime.now(ZoneOffset.UTC)
    val reminder =
      ReminderV2(
        summary = "Tea countdown",
        recurrence = RecurrenceRule.Countdown(after = 5 * 60 * 1_000L),
        schedule = ReminderSchedule(startDateTime = now, eventDateTime = now.plusMinutes(5)),
        liveUpdateEnabled = true,
      )

    jobScheduler.scheduleReminder(reminder)

    if (Build.VERSION.SDK_INT >= 36) {
      composeRule.waitUntil(timeoutMillis = 5_000) {
        notificationManager().activeNotifications.any {
          it.tag == CountdownLiveUpdateController.NOTIFICATION_TAG && it.id == reminder.uniqueId
        }
      }
      val posted =
        notificationManager().activeNotifications.firstOrNull {
          it.tag == CountdownLiveUpdateController.NOTIFICATION_TAG && it.id == reminder.uniqueId
        }
      assertNotNull(posted)
      assertTrue((posted!!.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0)
    } else {
      val posted =
        notificationManager().activeNotifications.firstOrNull {
          it.tag == CountdownLiveUpdateController.NOTIFICATION_TAG && it.id == reminder.uniqueId
        }
      assertNull(posted)
    }

    jobScheduler.cancelReminder(reminder.uniqueId)
    composeRule.waitUntil(timeoutMillis = 5_000) {
      notificationManager().activeNotifications.none {
        it.tag == CountdownLiveUpdateController.NOTIFICATION_TAG && it.id == reminder.uniqueId
      }
    }
  }

  private class TestFeatureFlags : FeatureFlags {
    override fun isEnabled(feature: FeatureFlag): Boolean =
      if (feature == FeatureFlag.ROUTINE_ENABLED) true else feature.defaultValue
  }

  companion object {
    private const val POMODORO_NOTIFICATION_ID = 1246
    private const val ROUTINE_NOTIFICATION_ID = 1247

    private fun testFeatureFlagsModule(): Module =
      module {
        factory<FeatureFlags> { TestFeatureFlags() }
      }

    @JvmStatic
    @BeforeClass
    fun setUpClass() {
      val context = InstrumentationRegistry.getInstrumentation().targetContext
      loadKoinModules(testRepositoryModule(context))
      skipFirstRunSetup()
      loadKoinModules(testFeatureFlagsModule())
    }
  }
}
