package com.elementary.tasks

import android.app.Activity
import android.app.Application.ActivityLifecycleCallbacks
import android.os.Bundle
import com.elementary.tasks.core.os.ContextSwitcher
import com.github.naz013.logic.notificationaction.ForegroundStateTracker
import java.util.concurrent.atomic.AtomicBoolean

class ActivityObserver(
  private val contextSwitcher: ContextSwitcher,
  private val foregroundStateTracker: ForegroundStateTracker,
  private val onFirstActivityCreated: () -> Unit = {},
) : ActivityLifecycleCallbacks {
  private val firstActivityCreated = AtomicBoolean(false)

  override fun onActivityCreated(
    activity: Activity,
    savedInstanceState: Bundle?,
  ) {
    contextSwitcher.switchContext(activity)
    if (firstActivityCreated.compareAndSet(false, true)) {
      onFirstActivityCreated()
    }
  }

  override fun onActivityStarted(activity: Activity) {
  }

  override fun onActivityResumed(activity: Activity) {
    foregroundStateTracker.onResumed()
  }

  override fun onActivityPaused(activity: Activity) {
    foregroundStateTracker.onPaused()
  }

  override fun onActivityStopped(activity: Activity) {
  }

  override fun onActivitySaveInstanceState(
    activity: Activity,
    outState: Bundle,
  ) {
  }

  override fun onActivityDestroyed(activity: Activity) {
  }
}
