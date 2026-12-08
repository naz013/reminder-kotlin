package com.elementary.tasks.countdown

import android.app.PendingIntent
import androidx.core.app.NotificationCompat
import com.github.naz013.ui.common.icon.DrawableCatalog
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertTrue
import org.junit.Test

class CountdownNotificationFactoryTest {

  private val factory = CountdownNotificationFactory()
  private val builder = mockk<NotificationCompat.Builder>(relaxed = true)
  private val intent = mockk<PendingIntent>()

  private fun plan(
    promoted: Boolean,
    showProgress: Boolean,
    progressMax: Int = 900,
    progressElapsed: Int = 300,
  ) = CountdownNotificationPlan(
    title = "Pasta",
    fireTimeMillis = 900_000L,
    showProgress = showProgress,
    progressMax = progressMax,
    progressElapsed = progressElapsed,
    promoted = promoted,
  )

  @Test
  fun `applies countdown chronometer and base notification fields`() {
    factory.apply(builder, plan(promoted = false, showProgress = false), intent, timeoutAfterMillis = 60_000L)

    verify { builder.setContentTitle("Pasta") }
    verify { builder.setSmallIcon(DrawableCatalog.Builder.Timer) }
    verify { builder.setOngoing(true) }
    verify { builder.setOnlyAlertOnce(true) }
    verify { builder.priority = NotificationCompat.PRIORITY_LOW }
    verify { builder.setShowWhen(true) }
    verify { builder.setWhen(900_000L) }
    verify { builder.setUsesChronometer(true) }
    verify { builder.setChronometerCountDown(true) }
    verify { builder.setContentIntent(intent) }
    verify { builder.setTimeoutAfter(60_000L) }
  }

  @Test
  fun `omits content intent and timeout when null or non-positive`() {
    factory.apply(builder, plan(promoted = false, showProgress = false), contentIntent = null, timeoutAfterMillis = 0L)

    verify(exactly = 0) { builder.setContentIntent(any()) }
    verify(exactly = 0) { builder.setTimeoutAfter(any()) }
  }

  @Test
  fun `requests promoted ongoing and applies ProgressStyle when promoted with progress`() {
    val styleSlot = slot<NotificationCompat.Style>()

    factory.apply(builder, plan(promoted = true, showProgress = true), intent, timeoutAfterMillis = 60_000L)

    verify { builder.setRequestPromotedOngoing(true) }
    verify { builder.setStyle(capture(styleSlot)) }
    assertTrue(styleSlot.captured is NotificationCompat.ProgressStyle)
  }

  @Test
  fun `requests promoted ongoing without style when progress is hidden`() {
    factory.apply(builder, plan(promoted = true, showProgress = false), intent, timeoutAfterMillis = 60_000L)

    verify { builder.setRequestPromotedOngoing(true) }
    verify(exactly = 0) { builder.setStyle(any()) }
  }

  @Test
  fun `skips promoted ongoing and progress style when not promoted`() {
    factory.apply(builder, plan(promoted = false, showProgress = true), intent, timeoutAfterMillis = 60_000L)

    verify(exactly = 0) { builder.setRequestPromotedOngoing(any()) }
    verify(exactly = 0) { builder.setStyle(any()) }
  }
}
