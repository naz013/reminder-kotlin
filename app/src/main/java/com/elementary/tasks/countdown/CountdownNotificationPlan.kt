package com.elementary.tasks.countdown

/** Pure description of what a countdown reminder's live update notification should show. */
internal data class CountdownNotificationPlan(
  val title: String,
  val fireTimeMillis: Long,
  val showProgress: Boolean,
  val progressMax: Int,
  val progressElapsed: Int,
  val promoted: Boolean,
)

internal sealed interface CountdownLiveUpdateSchedule {
  /** Live update is not applicable (disabled, non-countdown, API <= 35, or already past). */
  data object None : CountdownLiveUpdateSchedule

  /** Already within the final pre-fire window; post the live update immediately. */
  data class ShowNow(
    val windowStartMillis: Long,
    val fireTimeMillis: Long,
  ) : CountdownLiveUpdateSchedule

  /** Fires beyond the final window; schedule an alarm to start the live update at [triggerAtMillis]. */
  data class ScheduleAt(
    val triggerAtMillis: Long,
    val windowStartMillis: Long,
    val fireTimeMillis: Long,
  ) : CountdownLiveUpdateSchedule
}

internal object CountdownNotificationPlanner {
  const val LIVE_UPDATE_SDK = 36
  const val WINDOW_MILLIS = 15 * 60 * 1_000L
  private const val MILLIS_PER_SECOND = 1_000L

  fun decideSchedule(
    liveUpdateEnabled: Boolean,
    isCountdown: Boolean,
    fireTimeMillis: Long,
    totalDurationMillis: Long,
    nowMillis: Long,
    sdkInt: Int,
  ): CountdownLiveUpdateSchedule {
    if (!liveUpdateEnabled || !isCountdown || sdkInt < LIVE_UPDATE_SDK) {
      return CountdownLiveUpdateSchedule.None
    }
    if (fireTimeMillis <= nowMillis) {
      return CountdownLiveUpdateSchedule.None
    }
    val effectiveWindow =
      if (totalDurationMillis in 1 until WINDOW_MILLIS) {
        totalDurationMillis
      } else {
        WINDOW_MILLIS
      }
    val triggerAtMillis = fireTimeMillis - WINDOW_MILLIS
    return if (nowMillis >= triggerAtMillis) {
      CountdownLiveUpdateSchedule.ShowNow(
        windowStartMillis = (fireTimeMillis - effectiveWindow).coerceAtLeast(0L),
        fireTimeMillis = fireTimeMillis,
      )
    } else {
      CountdownLiveUpdateSchedule.ScheduleAt(
        triggerAtMillis = triggerAtMillis,
        windowStartMillis = triggerAtMillis,
        fireTimeMillis = fireTimeMillis,
      )
    }
  }

  fun plan(
    title: String,
    windowStartMillis: Long,
    fireTimeMillis: Long,
    nowMillis: Long,
    sdkInt: Int,
    canPostPromoted: Boolean,
  ): CountdownNotificationPlan {
    val totalSeconds =
      ((fireTimeMillis - windowStartMillis) / MILLIS_PER_SECOND)
        .coerceIn(0L, Int.MAX_VALUE.toLong())
        .toInt()
    val elapsedSeconds =
      ((nowMillis - windowStartMillis) / MILLIS_PER_SECOND)
        .coerceIn(0L, totalSeconds.toLong())
        .toInt()
    val supportsLiveUpdate = sdkInt >= LIVE_UPDATE_SDK && canPostPromoted
    return CountdownNotificationPlan(
      title = title,
      fireTimeMillis = fireTimeMillis,
      showProgress = supportsLiveUpdate && totalSeconds > 0,
      progressMax = totalSeconds,
      progressElapsed = elapsedSeconds,
      promoted = supportsLiveUpdate,
    )
  }
}
