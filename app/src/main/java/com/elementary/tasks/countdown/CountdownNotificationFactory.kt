package com.elementary.tasks.countdown

import android.app.Notification
import android.app.PendingIntent
import androidx.core.app.NotificationCompat
import com.github.naz013.ui.common.icon.DrawableCatalog

internal class CountdownNotificationFactory {

  fun build(
    builder: NotificationCompat.Builder,
    plan: CountdownNotificationPlan,
    contentIntent: PendingIntent?,
    timeoutAfterMillis: Long?,
  ): Notification {
    apply(builder, plan, contentIntent, timeoutAfterMillis)
    return builder.build()
  }

  fun apply(
    builder: NotificationCompat.Builder,
    plan: CountdownNotificationPlan,
    contentIntent: PendingIntent?,
    timeoutAfterMillis: Long?,
  ) {
    builder.setContentTitle(plan.title)
    builder.setSmallIcon(DrawableCatalog.Builder.Timer)
    builder.setOngoing(true)
    builder.setOnlyAlertOnce(true)
    builder.priority = NotificationCompat.PRIORITY_LOW
    builder.setShowWhen(true)
    builder.setWhen(plan.fireTimeMillis)
    builder.setUsesChronometer(true)
    builder.setChronometerCountDown(true)
    contentIntent?.let { builder.setContentIntent(it) }
    timeoutAfterMillis?.takeIf { it > 0L }?.let { builder.setTimeoutAfter(it) }
    if (plan.promoted) {
      applyLiveUpdate(builder, plan)
    }
  }

  private fun applyLiveUpdate(
    builder: NotificationCompat.Builder,
    plan: CountdownNotificationPlan,
  ) {
    builder.setRequestPromotedOngoing(true)
    if (plan.showProgress) {
      val style =
        NotificationCompat.ProgressStyle()
          .addProgressSegment(NotificationCompat.ProgressStyle.Segment(plan.progressMax))
          .setProgress(plan.progressElapsed)
      builder.setStyle(style)
    }
  }
}
