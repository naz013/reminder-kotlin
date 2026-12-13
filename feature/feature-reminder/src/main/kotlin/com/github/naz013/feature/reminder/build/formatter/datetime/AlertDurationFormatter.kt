package com.github.naz013.feature.reminder.build.formatter.datetime

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.ui.notification.settings.Formatter
import java.util.Locale

/** Exact, correctly pluralised label for an alert offset, e.g. "7 hours 30 minutes". */
internal class AlertDurationFormatter(
  private val renderUnit: (Locale, Long, DurationUnit) -> String = ::renderWithIcu,
  private val locale: () -> Locale,
) : Formatter<Long>() {
  override fun format(millis: Long): String {
    val currentLocale = locale()
    var rest = millis
    val parts = DurationUnit.entries.mapNotNull { unit ->
      val count = rest / unit.millis
      rest %= unit.millis
      if (count > 0L) renderUnit(currentLocale, count, unit) else null
    }
    return parts
      .ifEmpty { listOf(renderUnit(currentLocale, 0L, DurationUnit.SECOND)) }
      .joinToString(" ")
  }
}

/** Ordered from the largest to the smallest, which [AlertDurationFormatter] relies on. */
internal enum class DurationUnit(val millis: Long) {
  WEEK(DateTimeManager.WEEK),
  DAY(DateTimeManager.DAY),
  HOUR(DateTimeManager.HOUR),
  MINUTE(DateTimeManager.MINUTE),
  SECOND(DateTimeManager.SECOND),
}

private fun renderWithIcu(locale: Locale, count: Long, unit: DurationUnit): String {
  val measureUnit =
    when (unit) {
      DurationUnit.WEEK -> MeasureUnit.WEEK
      DurationUnit.DAY -> MeasureUnit.DAY
      DurationUnit.HOUR -> MeasureUnit.HOUR
      DurationUnit.MINUTE -> MeasureUnit.MINUTE
      DurationUnit.SECOND -> MeasureUnit.SECOND
    }
  return MeasureFormat
    .getInstance(locale, MeasureFormat.FormatWidth.WIDE)
    .format(Measure(count, measureUnit))
}
