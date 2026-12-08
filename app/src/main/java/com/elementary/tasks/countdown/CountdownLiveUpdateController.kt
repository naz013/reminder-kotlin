package com.elementary.tasks.countdown

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.elementary.tasks.R
import com.elementary.tasks.core.utils.Notifier
import com.elementary.tasks.navigation.BottomNavActivity
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.logging.Logger
import com.github.naz013.repository.ReminderV2Repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

internal class CountdownLiveUpdateController(
  private val context: Context,
  private val notifier: Notifier,
  private val reminderV2Repository: ReminderV2Repository,
  private val dispatcherProvider: DispatcherProvider,
  private val notificationFactory: CountdownNotificationFactory = CountdownNotificationFactory(),
  private val nowProvider: () -> Long = { System.currentTimeMillis() },
  private val sdkIntProvider: () -> Int = { Build.VERSION.SDK_INT },
) {
  private val scope = CoroutineScope(SupervisorJob() + dispatcherProvider.io())

  fun show(
    reminder: ReminderV2,
    windowStartMillis: Long,
    fireTimeMillis: Long,
  ) {
    val sdkInt = sdkIntProvider()
    if (sdkInt < CountdownNotificationPlanner.LIVE_UPDATE_SDK) return
    val nowMillis = nowProvider()
    if (fireTimeMillis <= nowMillis) return
    val title = reminder.summary.ifBlank { context.getString(R.string.app_name) }
    val plan =
      CountdownNotificationPlanner.plan(
        title = title,
        windowStartMillis = windowStartMillis,
        fireTimeMillis = fireTimeMillis,
        nowMillis = nowMillis,
        sdkInt = sdkInt,
        canPostPromoted = notifier.canPostPromotedNotifications(),
      )
    val notification =
      notificationFactory.build(
        builder = notifier.getNotificationBuilder(Notifier.CHANNEL_COUNTDOWN_LIVE_UPDATE),
        plan = plan,
        contentIntent = contentPendingIntent(reminder.uniqueId),
        timeoutAfterMillis = (fireTimeMillis - nowMillis).coerceAtLeast(MIN_TIMEOUT_MILLIS),
      )
    Logger.d(TAG, "Posting countdown live update for id=${reminder.uuId}, promoted=${plan.promoted}")
    notifier.notify(NOTIFICATION_TAG, reminder.uniqueId, notification)
  }

  fun showForReminderId(
    reminderId: String,
    windowStartMillis: Long,
    fireTimeMillis: Long,
    onComplete: () -> Unit = {},
  ) {
    if (sdkIntProvider() < CountdownNotificationPlanner.LIVE_UPDATE_SDK) {
      onComplete()
      return
    }
    scope.launch {
      try {
        val reminder = reminderV2Repository.getById(reminderId) ?: return@launch
        if (!reminder.isActive || reminder.isRemoved || !reminder.liveUpdateEnabled) {
          Logger.d(TAG, "Skipping countdown live update for inactive/disabled id=$reminderId")
          return@launch
        }
        if (reminder.recurrence !is RecurrenceRule.Countdown) {
          return@launch
        }
        show(reminder, windowStartMillis, fireTimeMillis)
      } finally {
        onComplete()
      }
    }
  }

  fun cancel(requestCode: Int) {
    notifier.cancel(NOTIFICATION_TAG, requestCode)
  }

  private fun contentPendingIntent(requestCode: Int): PendingIntent {
    val intent =
      Intent(context, BottomNavActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    return PendingIntent.getActivity(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  companion object {
    private const val TAG = "CountdownLiveUpdateController"
    const val NOTIFICATION_TAG = "countdown_live_update"
    private const val MIN_TIMEOUT_MILLIS = 1_000L
  }
}
