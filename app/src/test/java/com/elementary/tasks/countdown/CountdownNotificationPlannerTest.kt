package com.elementary.tasks.countdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CountdownNotificationPlannerTest {

  private val windowMillis = CountdownNotificationPlanner.WINDOW_MILLIS

  @Test
  fun `decideSchedule returns None when live update is disabled`() {
    val result = CountdownNotificationPlanner.decideSchedule(
      liveUpdateEnabled = false,
      isCountdown = true,
      fireTimeMillis = 100_000L,
      totalDurationMillis = 60_000L,
      nowMillis = 50_000L,
      sdkInt = 36,
    )

    assertEquals(CountdownLiveUpdateSchedule.None, result)
  }

  @Test
  fun `decideSchedule returns None when reminder is not a countdown`() {
    val result = CountdownNotificationPlanner.decideSchedule(
      liveUpdateEnabled = true,
      isCountdown = false,
      fireTimeMillis = 100_000L,
      totalDurationMillis = 60_000L,
      nowMillis = 50_000L,
      sdkInt = 36,
    )

    assertEquals(CountdownLiveUpdateSchedule.None, result)
  }

  @Test
  fun `decideSchedule returns None below API 36`() {
    val result = CountdownNotificationPlanner.decideSchedule(
      liveUpdateEnabled = true,
      isCountdown = true,
      fireTimeMillis = 100_000L,
      totalDurationMillis = 60_000L,
      nowMillis = 50_000L,
      sdkInt = 35,
    )

    assertEquals(CountdownLiveUpdateSchedule.None, result)
  }

  @Test
  fun `decideSchedule returns None when fire time is at or before now`() {
    val atNow = CountdownNotificationPlanner.decideSchedule(
      liveUpdateEnabled = true,
      isCountdown = true,
      fireTimeMillis = 50_000L,
      totalDurationMillis = 60_000L,
      nowMillis = 50_000L,
      sdkInt = 36,
    )
    val beforeNow = CountdownNotificationPlanner.decideSchedule(
      liveUpdateEnabled = true,
      isCountdown = true,
      fireTimeMillis = 40_000L,
      totalDurationMillis = 60_000L,
      nowMillis = 50_000L,
      sdkInt = 36,
    )

    assertEquals(CountdownLiveUpdateSchedule.None, atNow)
    assertEquals(CountdownLiveUpdateSchedule.None, beforeNow)
  }

  @Test
  fun `decideSchedule returns ShowNow using total duration when countdown is shorter than 15 minutes`() {
    val totalDuration = 5 * 60 * 1_000L
    val now = 1_000_000L
    val fireTime = now + totalDuration

    val result = CountdownNotificationPlanner.decideSchedule(
      liveUpdateEnabled = true,
      isCountdown = true,
      fireTimeMillis = fireTime,
      totalDurationMillis = totalDuration,
      nowMillis = now,
      sdkInt = 36,
    )

    assertEquals(
      CountdownLiveUpdateSchedule.ShowNow(
        windowStartMillis = fireTime - totalDuration,
        fireTimeMillis = fireTime,
      ),
      result,
    )
  }

  @Test
  fun `decideSchedule returns ShowNow using 15 minute window when long countdown is within final 15 minutes`() {
    val now = 2_000_000L
    val fireTime = now + 10 * 60 * 1_000L

    val result = CountdownNotificationPlanner.decideSchedule(
      liveUpdateEnabled = true,
      isCountdown = true,
      fireTimeMillis = fireTime,
      totalDurationMillis = 60 * 60 * 1_000L,
      nowMillis = now,
      sdkInt = 36,
    )

    assertEquals(
      CountdownLiveUpdateSchedule.ShowNow(
        windowStartMillis = fireTime - windowMillis,
        fireTimeMillis = fireTime,
      ),
      result,
    )
  }

  @Test
  fun `decideSchedule returns ShowNow at the exact 15 minute boundary`() {
    val now = 5_000_000L
    val fireTime = now + windowMillis

    val result = CountdownNotificationPlanner.decideSchedule(
      liveUpdateEnabled = true,
      isCountdown = true,
      fireTimeMillis = fireTime,
      totalDurationMillis = 30 * 60 * 1_000L,
      nowMillis = now,
      sdkInt = 36,
    )

    assertEquals(
      CountdownLiveUpdateSchedule.ShowNow(
        windowStartMillis = now,
        fireTimeMillis = fireTime,
      ),
      result,
    )
  }

  @Test
  fun `decideSchedule clamps windowStartMillis to zero when fire time is smaller than window`() {
    val result = CountdownNotificationPlanner.decideSchedule(
      liveUpdateEnabled = true,
      isCountdown = true,
      fireTimeMillis = 10_000L,
      totalDurationMillis = 0L,
      nowMillis = 5_000L,
      sdkInt = 36,
    )

    assertEquals(
      CountdownLiveUpdateSchedule.ShowNow(
        windowStartMillis = 0L,
        fireTimeMillis = 10_000L,
      ),
      result,
    )
  }

  @Test
  fun `decideSchedule returns ScheduleAt 15 minutes before fire time when countdown is more than 15 minutes away`() {
    val now = 1_000_000L
    val fireTime = now + 30 * 60 * 1_000L
    val expectedTrigger = fireTime - windowMillis

    val result = CountdownNotificationPlanner.decideSchedule(
      liveUpdateEnabled = true,
      isCountdown = true,
      fireTimeMillis = fireTime,
      totalDurationMillis = 30 * 60 * 1_000L,
      nowMillis = now,
      sdkInt = 36,
    )

    assertEquals(
      CountdownLiveUpdateSchedule.ScheduleAt(
        triggerAtMillis = expectedTrigger,
        windowStartMillis = expectedTrigger,
        fireTimeMillis = fireTime,
      ),
      result,
    )
  }

  @Test
  fun `plan computes promoted progress on API 36 when promoted notifications are allowed`() {
    val plan = CountdownNotificationPlanner.plan(
      title = "Tea timer",
      windowStartMillis = 100_000L,
      fireTimeMillis = 400_000L,
      nowMillis = 220_000L,
      sdkInt = 36,
      canPostPromoted = true,
    )

    assertEquals("Tea timer", plan.title)
    assertEquals(400_000L, plan.fireTimeMillis)
    assertTrue(plan.promoted)
    assertTrue(plan.showProgress)
    assertEquals(300, plan.progressMax)
    assertEquals(120, plan.progressElapsed)
  }

  @Test
  fun `plan falls back to unpromoted without progress when promoted notifications are not allowed`() {
    val plan = CountdownNotificationPlanner.plan(
      title = "Tea timer",
      windowStartMillis = 100_000L,
      fireTimeMillis = 400_000L,
      nowMillis = 220_000L,
      sdkInt = 36,
      canPostPromoted = false,
    )

    assertFalse(plan.promoted)
    assertFalse(plan.showProgress)
    assertEquals(300, plan.progressMax)
    assertEquals(120, plan.progressElapsed)
  }

  @Test
  fun `plan falls back to unpromoted without progress below API 36`() {
    val plan = CountdownNotificationPlanner.plan(
      title = "Tea timer",
      windowStartMillis = 100_000L,
      fireTimeMillis = 400_000L,
      nowMillis = 220_000L,
      sdkInt = 35,
      canPostPromoted = true,
    )

    assertFalse(plan.promoted)
    assertFalse(plan.showProgress)
  }

  @Test
  fun `plan hides progress when window duration is zero seconds`() {
    val plan = CountdownNotificationPlanner.plan(
      title = "Instant",
      windowStartMillis = 100_000L,
      fireTimeMillis = 100_500L,
      nowMillis = 100_000L,
      sdkInt = 36,
      canPostPromoted = true,
    )

    assertTrue(plan.promoted)
    assertFalse(plan.showProgress)
    assertEquals(0, plan.progressMax)
    assertEquals(0, plan.progressElapsed)
  }

  @Test
  fun `plan clamps elapsed progress to zero and progressMax bounds`() {
    val beforeWindow = CountdownNotificationPlanner.plan(
      title = "Early",
      windowStartMillis = 100_000L,
      fireTimeMillis = 200_000L,
      nowMillis = 50_000L,
      sdkInt = 36,
      canPostPromoted = true,
    )
    val afterFire = CountdownNotificationPlanner.plan(
      title = "Late",
      windowStartMillis = 100_000L,
      fireTimeMillis = 200_000L,
      nowMillis = 250_000L,
      sdkInt = 36,
      canPostPromoted = true,
    )

    assertEquals(0, beforeWindow.progressElapsed)
    assertEquals(100, afterFire.progressElapsed)
  }
}
