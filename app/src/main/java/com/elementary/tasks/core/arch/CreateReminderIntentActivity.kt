package com.elementary.tasks.core.arch

import android.content.Intent
import android.os.Bundle
import com.github.naz013.logging.Logger
import com.github.naz013.navigation.ActivityDestination
import com.github.naz013.navigation.DestinationScreen
import com.github.naz013.navigation.Navigator
import com.github.naz013.ui.common.activity.LightThemedActivity
import org.koin.android.ext.android.inject

class CreateReminderIntentActivity : LightThemedActivity() {
  private val navigator by inject<Navigator>()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val action = intent.action
    val type = intent.type
    Logger.i(TAG, "Incoming intent with action: $action, type: $type")

    val text: String?
    val subject: String?
    when {
      action == Intent.ACTION_SEND && "text/plain" == type -> {
        text = intent.getStringExtra(Intent.EXTRA_TEXT)
        subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
      }
      action == Intent.ACTION_PROCESS_TEXT && "text/plain" == type -> {
        text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        subject = null
      }
      else -> {
        Logger.i(TAG, "Unsupported action")
        finish()
        return
      }
    }

    if (text.isNullOrBlank() && subject.isNullOrBlank()) {
      finish()
      return
    }

    navigator.navigate(
      ActivityDestination(
        screen = DestinationScreen.ReminderCreate,
        extras = Bundle().apply {
          putString(Intent.EXTRA_TEXT, text.orEmpty())
          if (!subject.isNullOrBlank()) {
            putString(Intent.EXTRA_SUBJECT, subject)
          }
        },
        flags = Intent.FLAG_ACTIVITY_NEW_TASK,
        isLoggedIn = true,
        action = Intent.ACTION_VIEW,
      ),
    )
    finish()
  }

  companion object {
    private const val TAG = "CreateReminderIntentActivity"
  }
}
