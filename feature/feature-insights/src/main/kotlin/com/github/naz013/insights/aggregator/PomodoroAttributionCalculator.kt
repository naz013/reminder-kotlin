package com.github.naz013.insights.aggregator

import com.github.naz013.domain.pomodoro.PomodoroSessionRecord

/** Attributes focus time to linked reminders and to the groups those reminders belong to. */
internal object PomodoroAttributionCalculator {

  data class Attribution(
    val id: String,
    val focusSeconds: Int,
  )

  data class Result(
    val reminders: List<Attribution>,
    val groups: List<Attribution>,
  )

  /**
   * @param groupIdByReminderId group of every reminder that still exists; sessions linked to
   * reminders missing from this map are not attributed.
   */
  fun calculate(
    records: List<PomodoroSessionRecord>,
    groupIdByReminderId: Map<String, String?>,
  ): Result {
    val linked = records.mapNotNull { record ->
      record.linkedReminderId
        ?.takeIf { it in groupIdByReminderId }
        ?.let { it to record.actualFocusSeconds }
    }
    return Result(
      reminders = sum(linked),
      groups = sum(linked.mapNotNull { (id, seconds) -> groupIdByReminderId[id]?.let { it to seconds } }),
    )
  }

  private fun sum(entries: List<Pair<String, Int>>): List<Attribution> = entries
    .groupBy({ it.first }, { it.second })
    .map { (id, seconds) -> Attribution(id, seconds.sum()) }
    .filter { it.focusSeconds > 0 }
    .sortedByDescending { it.focusSeconds }
}
