package com.github.naz013.feature.reminder.build.formatter.datetime

import android.content.Context
import com.github.naz013.feature.reminder.build.bi.AlertOffsetsModifier
import com.github.naz013.ui.common.R
import com.github.naz013.ui.notification.settings.Formatter

internal class AlertOffsetsFormatter(
  private val context: Context,
  private val beforeTimeFormatter: Formatter<Long>,
) : Formatter<List<Long>>() {
  override fun format(offsets: List<Long>): String =
    offsets.joinToString(", ") {
      if (it == AlertOffsetsModifier.AT_TIME) {
        context.getString(R.string.alert_at_time)
      } else {
        beforeTimeFormatter.format(it)
      }
    }
}
