package com.elementary.tasks

import android.app.Activity
import com.elementary.tasks.core.os.ContextSwitcher
import com.github.naz013.logic.notificationaction.ForegroundStateTracker
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityObserverTest {
  private val contextSwitcher = mockk<ContextSwitcher>(relaxed = true)
  private val foregroundStateTracker = mockk<ForegroundStateTracker>(relaxed = true)

  @Test
  fun `invokes onFirstActivityCreated only once across multiple activities`() {
    // Arrange
    var firstActivityCalls = 0
    val observer =
      ActivityObserver(contextSwitcher, foregroundStateTracker) {
        firstActivityCalls++
      }
    val firstActivity = mockk<Activity>(relaxed = true)
    val secondActivity = mockk<Activity>(relaxed = true)

    // Act
    observer.onActivityCreated(firstActivity, null)
    observer.onActivityCreated(secondActivity, null)

    // Assert
    assertEquals(1, firstActivityCalls)
    verify(exactly = 1) { contextSwitcher.switchContext(firstActivity) }
    verify(exactly = 1) { contextSwitcher.switchContext(secondActivity) }
  }

  @Test
  fun `forwards resume and pause lifecycle events to foreground state tracker`() {
    // Arrange
    val observer = ActivityObserver(contextSwitcher, foregroundStateTracker)
    val activity = mockk<Activity>(relaxed = true)

    // Act
    observer.onActivityResumed(activity)
    observer.onActivityPaused(activity)

    // Assert
    verify(exactly = 1) { foregroundStateTracker.onResumed() }
    verify(exactly = 1) { foregroundStateTracker.onPaused() }
  }
}
