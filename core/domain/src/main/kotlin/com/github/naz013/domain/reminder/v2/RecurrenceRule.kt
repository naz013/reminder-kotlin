package com.github.naz013.domain.reminder.v2

import com.google.gson.annotations.SerializedName
import org.threeten.bp.LocalDateTime

/** Variants are Gson round-tripped directly (see `ReminderV2Mapper`/`files/DataConverterImpl`),
 * so every field needs [SerializedName] - without it R8 is free to strip/rename the constructor
 * and fields, which crashed in production (see the "Failed to invoke constructor" incident). */
sealed class RecurrenceRule {
  data object Once : RecurrenceRule()

  /** Fires once after [after] millis. [repeatInterval] (raw millis, same convention as [Daily])
   * optionally repeats the timer after that; 0 (the default) means fire once and stop. */
  data class Countdown(
    @SerializedName("after")
    val after: Long,
    @SerializedName("repeatInterval")
    val repeatInterval: Long = 0,
    @SerializedName("repeatLimit")
    val repeatLimit: Int = -1
  ) : RecurrenceRule()

  /** Plain "repeat every X" reminder with no calendar-unit meaning. Unlike [Weekly]/[Monthly]/
   * [Yearly]'s [repeatInterval] (a small integer count of that unit), [repeatInterval] here is a
   * raw millisecond duration - it can express sub-day granularity (seconds/minutes/hours), not
   * just whole days, matching how V1's plain by-date repeat picker stores its value. */
  data class Daily(
    @SerializedName("repeatInterval")
    val repeatInterval: Long = 1,
    @SerializedName("repeatLimit")
    val repeatLimit: Int = -1,
    @SerializedName("until")
    val until: LocalDateTime? = null,
    /** Next occurrence counts from the completion moment instead of the scheduled date. */
    @SerializedName("repeatFromCompletion")
    val repeatFromCompletion: Boolean = false
  ) : RecurrenceRule()

  data class Weekly(
    @SerializedName("weekdays")
    val weekdays: List<Int>,
    @SerializedName("repeatInterval")
    val repeatInterval: Long = 1,
    @SerializedName("repeatLimit")
    val repeatLimit: Int = -1,
    @SerializedName("until")
    val until: LocalDateTime? = null,
    /** Next occurrence counts from the completion moment instead of the scheduled date. */
    @SerializedName("repeatFromCompletion")
    val repeatFromCompletion: Boolean = false
  ) : RecurrenceRule()

  data class Monthly(
    @SerializedName("dayOfMonth")
    val dayOfMonth: Int,
    @SerializedName("repeatInterval")
    val repeatInterval: Long = 1,
    @SerializedName("repeatLimit")
    val repeatLimit: Int = -1,
    @SerializedName("until")
    val until: LocalDateTime? = null,
    /** Next occurrence counts from the completion moment instead of the scheduled date. */
    @SerializedName("repeatFromCompletion")
    val repeatFromCompletion: Boolean = false
  ) : RecurrenceRule()

  /** e.g. "every 2nd Tuesday of the month". [weekday] follows the app's 0=Sunday..6=Saturday convention. */
  data class RelativeMonthly(
    @SerializedName("weekday")
    val weekday: Int,
    @SerializedName("ordinal")
    val ordinal: Int,
    @SerializedName("repeatInterval")
    val repeatInterval: Long = 1,
    @SerializedName("repeatLimit")
    val repeatLimit: Int = -1,
    @SerializedName("until")
    val until: LocalDateTime? = null
  ) : RecurrenceRule()

  data class Yearly(
    @SerializedName("dayOfMonth")
    val dayOfMonth: Int,
    @SerializedName("monthOfYear")
    val monthOfYear: Int,
    @SerializedName("repeatInterval")
    val repeatInterval: Long = 1,
    @SerializedName("repeatLimit")
    val repeatLimit: Int = -1,
    @SerializedName("until")
    val until: LocalDateTime? = null,
    /** Next occurrence counts from the completion moment instead of the scheduled date. */
    @SerializedName("repeatFromCompletion")
    val repeatFromCompletion: Boolean = false
  ) : RecurrenceRule()

  data object LocationEnter : RecurrenceRule()

  data object LocationExit : RecurrenceRule()

  /** Escape hatch for anything the structured cases above don't model, e.g. BYSETPOS/BYWEEKNO combinations. */
  data class ICalendar(
    @SerializedName("rrule")
    val rrule: String
  ) : RecurrenceRule()
}

/** Released quick-add versions stored "every N days" as N milliseconds in [RecurrenceRule.Daily].
 * Apply wherever a reminder's rule is read back from storage or a backup. */
fun RecurrenceRule.withRepairedDailyInterval(): RecurrenceRule =
  if (this is RecurrenceRule.Daily && repeatInterval in 1L..999L) {
    copy(repeatInterval = repeatInterval * DAY_MILLIS)
  } else {
    this
  }

private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

/** The repeat-limit count for whichever variant is active, or -1 (V1's "unlimited" convention) for
 * variants that don't carry one ([Once]/[LocationEnter]/[LocationExit]/[ICalendar]). */
fun RecurrenceRule.repeatLimitOrDefault(): Int = when (this) {
  is RecurrenceRule.Daily -> repeatLimit
  is RecurrenceRule.Weekly -> repeatLimit
  is RecurrenceRule.Monthly -> repeatLimit
  is RecurrenceRule.RelativeMonthly -> repeatLimit
  is RecurrenceRule.Yearly -> repeatLimit
  is RecurrenceRule.Countdown -> repeatLimit
  RecurrenceRule.Once,
  RecurrenceRule.LocationEnter,
  RecurrenceRule.LocationExit,
  is RecurrenceRule.ICalendar,
  -> -1
}

/** The recurrence end date for whichever variant carries one, or null for variants that repeat
 * indefinitely or have no calendar-unit semantics ([Once]/[Countdown]/[LocationEnter]/
 * [LocationExit]/[ICalendar] - the latter encodes UNTIL inside its rrule string instead). */
fun RecurrenceRule.untilOrNull(): LocalDateTime? = when (this) {
  is RecurrenceRule.Daily -> until
  is RecurrenceRule.Weekly -> until
  is RecurrenceRule.Monthly -> until
  is RecurrenceRule.RelativeMonthly -> until
  is RecurrenceRule.Yearly -> until
  RecurrenceRule.Once,
  is RecurrenceRule.Countdown,
  RecurrenceRule.LocationEnter,
  RecurrenceRule.LocationExit,
  is RecurrenceRule.ICalendar,
  -> null
}

fun RecurrenceRule.repeatsFromCompletion(): Boolean = when (this) {
  is RecurrenceRule.Daily -> repeatFromCompletion
  is RecurrenceRule.Weekly -> repeatFromCompletion
  is RecurrenceRule.Monthly -> repeatFromCompletion
  is RecurrenceRule.Yearly -> repeatFromCompletion
  else -> false
}

/** Returns the rule unchanged for variants that don't support completion-based repeats. */
fun RecurrenceRule.withRepeatFromCompletion(enabled: Boolean): RecurrenceRule = when (this) {
  is RecurrenceRule.Daily -> copy(repeatFromCompletion = enabled)
  is RecurrenceRule.Weekly -> copy(repeatFromCompletion = enabled)
  is RecurrenceRule.Monthly -> copy(repeatFromCompletion = enabled)
  is RecurrenceRule.Yearly -> copy(repeatFromCompletion = enabled)
  else -> this
}
