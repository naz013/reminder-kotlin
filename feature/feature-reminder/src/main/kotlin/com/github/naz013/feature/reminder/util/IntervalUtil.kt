package com.github.naz013.feature.reminder.util

import com.github.naz013.datecalc.DateTimeManager

internal object IntervalUtil {
  private const val DAY_CHECKED = 1
  private const val REPEAT_CODE_ONCE = 0
  const val INTERVAL_DAY = 1
  private const val INTERVAL_WEEK = INTERVAL_DAY * 7
  private const val INTERVAL_TWO_WEEKS = INTERVAL_WEEK * 2
  private const val INTERVAL_THREE_WEEKS = INTERVAL_WEEK * 3
  private const val INTERVAL_FOUR_WEEKS = INTERVAL_WEEK * 4

  fun getWeekRepeat(
    mon: Boolean,
    tue: Boolean,
    wed: Boolean,
    thu: Boolean,
    fri: Boolean,
    sat: Boolean,
    sun: Boolean,
  ): List<Int> =
    listOf(
      sun.toBit(),
      mon.toBit(),
      tue.toBit(),
      wed.toBit(),
      thu.toBit(),
      fri.toBit(),
      sat.toBit(),
    )

  private fun Boolean.toBit(): Int = if (this) 1 else 0

  fun isWeekday(weekday: List<Int>?): Boolean {
    if (weekday == null) return false
    for (day in weekday) {
      if (day == DAY_CHECKED) {
        return true
      }
    }
    return false
  }

  fun getInterval(
    millis: Long,
    function: (PatternType) -> String,
  ): String? {
    var code = millis
    val tmp = millis / DateTimeManager.MINUTE
    val interval: String?
    when {
      tmp > 1000 -> {
        code /= DateTimeManager.DAY
        interval =
          when (code) {
            REPEAT_CODE_ONCE.toLong() -> null
            INTERVAL_WEEK.toLong() -> String.format(function.invoke(PatternType.WEEKS), 1.toString())
            INTERVAL_TWO_WEEKS.toLong() ->
              String.format(
                function.invoke(PatternType.WEEKS),
                2.toString(),
              )

            INTERVAL_THREE_WEEKS.toLong() ->
              String.format(
                function.invoke(PatternType.WEEKS),
                3.toString(),
              )

            INTERVAL_FOUR_WEEKS.toLong() ->
              String.format(
                function.invoke(PatternType.WEEKS),
                4.toString(),
              )

            else -> String.format(function.invoke(PatternType.DAYS), code.toString())
          }
      }

      tmp > 100 -> return if (code % DateTimeManager.HOUR == 0L) {
        code /= DateTimeManager.HOUR
        String.format(function.invoke(PatternType.HOURS), code.toString())
      } else {
        String.format(function.invoke(PatternType.MINUTES), tmp.toString())
      }

      else -> return if (tmp == 0L) {
        null
      } else {
        String.format(function.invoke(PatternType.MINUTES), tmp.toString())
      }
    }
    return interval
  }

  enum class PatternType {
    SECONDS,
    MINUTES,
    HOURS,
    DAYS,
    WEEKS,
  }
}
