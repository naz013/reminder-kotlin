package com.elementary.tasks.countdown

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import com.elementary.tasks.BaseTest
import com.elementary.tasks.R
import com.elementary.tasks.core.utils.Notifier
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.repository.ReminderV2Repository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class CountdownLiveUpdateControllerTest : BaseTest() {

  private val context = mockk<Context>(relaxed = true)
  private val notifier = mockk<Notifier>(relaxed = true)
  private val reminderV2Repository = mockk<ReminderV2Repository>()
  private val notificationFactory = mockk<CountdownNotificationFactory>()
  private val builder = mockk<NotificationCompat.Builder>(relaxed = true)
  private val notification = mockk<Notification>()
  private val pendingIntent = mockk<PendingIntent>()
  private val testDispatcher = UnconfinedTestDispatcher()
  private val dispatcherProvider = mockk<DispatcherProvider> {
    every { default() } returns testDispatcher
    every { io() } returns testDispatcher
    every { main() } returns testDispatcher
  }

  @Before
  override fun setUp() {
    super.setUp()
    mockkStatic(PendingIntent::class)
    every { PendingIntent.getActivity(any(), any(), any(), any()) } returns pendingIntent
    every { context.getString(R.string.app_name) } returns "Reminder"
    every { notifier.getNotificationBuilder(Notifier.CHANNEL_COUNTDOWN_LIVE_UPDATE) } returns builder
    every { notifier.canPostPromotedNotifications() } returns true
    every { notificationFactory.build(any(), any(), any(), any()) } returns notification
  }

  @After
  override fun tearDown() {
    unmockkStatic(PendingIntent::class)
    super.tearDown()
  }

  private fun controller(
    nowMillis: Long = 100_000L,
    sdkInt: Int = 36,
  ) = CountdownLiveUpdateController(
    context = context,
    notifier = notifier,
    reminderV2Repository = reminderV2Repository,
    dispatcherProvider = dispatcherProvider,
    notificationFactory = notificationFactory,
    nowProvider = { nowMillis },
    sdkIntProvider = { sdkInt },
  )

  private fun countdownReminder(
    summary: String = "Laundry",
    isActive: Boolean = true,
    isRemoved: Boolean = false,
    liveUpdateEnabled: Boolean = true,
    recurrence: RecurrenceRule = RecurrenceRule.Countdown(after = 600_000L),
  ) = ReminderV2(
    uuId = "rem-1",
    uniqueId = 42,
    summary = summary,
    recurrence = recurrence,
    schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 7, 22, 9, 0)),
    isActive = isActive,
    isRemoved = isRemoved,
    liveUpdateEnabled = liveUpdateEnabled,
  )

  @Test
  fun `show does nothing below API 36`() {
    controller(sdkInt = 35).show(countdownReminder(), windowStartMillis = 50_000L, fireTimeMillis = 200_000L)

    verify(exactly = 0) { notifier.notify(any<String>(), any(), any()) }
  }

  @Test
  fun `show does nothing when fire time is not in the future`() {
    controller(nowMillis = 200_000L, sdkInt = 36)
      .show(countdownReminder(), windowStartMillis = 50_000L, fireTimeMillis = 200_000L)

    verify(exactly = 0) { notifier.notify(any<String>(), any(), any()) }
  }

  @Test
  fun `show posts notification with reminder summary and remaining timeout on API 36`() {
    val planSlot = slot<CountdownNotificationPlan>()
    val timeoutSlot = slot<Long>()
    every {
      notificationFactory.build(builder, capture(planSlot), pendingIntent, capture(timeoutSlot))
    } returns notification

    controller(nowMillis = 100_000L, sdkInt = 36)
      .show(countdownReminder(summary = "Laundry"), windowStartMillis = 50_000L, fireTimeMillis = 200_000L)

    assertEquals("Laundry", planSlot.captured.title)
    assertEquals(100_000L, timeoutSlot.captured)
    verify(exactly = 1) { notifier.notify(CountdownLiveUpdateController.NOTIFICATION_TAG, 42, notification) }
  }

  @Test
  fun `show falls back to app name when reminder summary is blank`() {
    val planSlot = slot<CountdownNotificationPlan>()
    every {
      notificationFactory.build(builder, capture(planSlot), pendingIntent, any())
    } returns notification

    controller(nowMillis = 100_000L, sdkInt = 36)
      .show(countdownReminder(summary = "   "), windowStartMillis = 50_000L, fireTimeMillis = 200_000L)

    assertEquals("Reminder", planSlot.captured.title)
  }

  @Test
  fun `showForReminderId skips missing, inactive, removed, disabled, and non-countdown reminders`() {
    coEvery { reminderV2Repository.getById("missing") } returns null
    coEvery { reminderV2Repository.getById("inactive") } returns countdownReminder(isActive = false)
    coEvery { reminderV2Repository.getById("removed") } returns countdownReminder(isRemoved = true)
    coEvery { reminderV2Repository.getById("disabled") } returns countdownReminder(liveUpdateEnabled = false)
    coEvery { reminderV2Repository.getById("once") } returns countdownReminder(recurrence = RecurrenceRule.Once)
    val sut = controller(nowMillis = 100_000L, sdkInt = 36)

    listOf("missing", "inactive", "removed", "disabled", "once").forEach { id ->
      sut.showForReminderId(id, windowStartMillis = 50_000L, fireTimeMillis = 200_000L)
    }

    verify(exactly = 0) { notifier.notify(any<String>(), any(), any()) }
  }

  @Test
  fun `showForReminderId posts notification for active countdown with live update enabled`() {
    coEvery { reminderV2Repository.getById("rem-1") } returns countdownReminder()
    var completed = 0

    controller(nowMillis = 100_000L, sdkInt = 36)
      .showForReminderId("rem-1", windowStartMillis = 50_000L, fireTimeMillis = 200_000L) {
        completed++
      }

    verify(exactly = 1) { notifier.notify(CountdownLiveUpdateController.NOTIFICATION_TAG, 42, notification) }
    assertEquals(1, completed)
  }

  @Test
  fun `showForReminderId invokes onComplete on API 35 early return`() {
    var completed = 0

    controller(nowMillis = 100_000L, sdkInt = 35)
      .showForReminderId("rem-1", windowStartMillis = 50_000L, fireTimeMillis = 200_000L) {
        completed++
      }

    verify(exactly = 0) { notifier.notify(any<String>(), any(), any()) }
    assertEquals(1, completed)
  }

  @Test
  fun `showForReminderId invokes onComplete even when async lookup skips posting`() {
    coEvery { reminderV2Repository.getById("missing") } returns null
    var completed = 0

    controller(nowMillis = 100_000L, sdkInt = 36)
      .showForReminderId("missing", windowStartMillis = 50_000L, fireTimeMillis = 200_000L) {
        completed++
      }

    verify(exactly = 0) { notifier.notify(any<String>(), any(), any()) }
    assertEquals(1, completed)
  }

  @Test
  fun `cancel delegates to notifier with countdown live update tag`() {
    controller().cancel(42)

    verify(exactly = 1) { notifier.cancel(CountdownLiveUpdateController.NOTIFICATION_TAG, 42) }
  }
}
