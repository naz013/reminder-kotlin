package com.github.naz013.feature.reminder.build.bi

import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.reminder.v2.withAlertOffsets
import com.github.naz013.ui.notification.settings.Formatter

internal data class UiAlertChip(
  val offset: Long,
  val isSelected: Boolean,
  val isEnabled: Boolean,
)

internal data class UiAlertOffsets(
  val chips: List<UiAlertChip>,
  val selectedCount: Int,
  val maxAlerts: Int,
  val canAdd: Boolean,
  /** The event time alert fires although "At time" is not selected. */
  val isEventTimeImplied: Boolean,
)

/**
 * Pre-event alert offsets in millis, zero standing for the "At time" alert. The limit only blocks
 * adding: a value that already exceeds it (e.g. synced from PRO) is kept until removed by the user.
 */
internal class AlertOffsetsModifier(
  private val formatter: Formatter<List<Long>>,
  private val maxAlerts: Int,
) : DefaultModifier<List<Long>>(DefaultBiStorage()) {

  override fun getUiRepresentation(emptyText: String): String {
    val value = storage.value ?: return emptyText
    return formatter.format(value)
  }

  override fun update(value: List<Long>?) {
    storage.value = value?.filter { it >= 0 }?.distinct()?.sorted()?.takeIf { it.isNotEmpty() }
  }

  override fun putInto(reminder: ReminderV2): ReminderV2 =
    storage.value?.let { reminder.copy(notification = reminder.notification.withAlertOffsets(it)) } ?: reminder

  fun add(offset: Long): Boolean {
    val selected = selected()
    if (offset in selected || selected.size >= maxAlerts) return false
    update(selected + offset)
    return true
  }

  fun toggle(offset: Long) {
    if (offset in selected()) {
      update(selected() - offset)
    } else {
      add(offset)
    }
  }

  fun trimToLimit() {
    update(selected().take(maxAlerts))
  }

  fun label(offset: Long): String = formatter.format(listOf(offset))

  fun uiState(): UiAlertOffsets {
    val selected = selected()
    val canAdd = selected.size < maxAlerts
    val chips = (QUICK_OFFSETS + selected).distinct().map {
      val isSelected = it in selected
      UiAlertChip(offset = it, isSelected = isSelected, isEnabled = isSelected || canAdd)
    }
    return UiAlertOffsets(
      chips = chips,
      selectedCount = selected.size,
      maxAlerts = maxAlerts,
      canAdd = canAdd,
      isEventTimeImplied = AT_TIME !in selected && selected.size >= 2,
    )
  }

  private fun selected(): List<Long> = storage.value.orEmpty()

  companion object {
    const val AT_TIME = 0L
    val QUICK_OFFSETS = listOf(
      AT_TIME,
      10 * DateTimeManager.MINUTE,
      30 * DateTimeManager.MINUTE,
      DateTimeManager.HOUR,
      DateTimeManager.DAY,
    )
    private const val MAX_ALERTS_FREE = 2
    private const val MAX_ALERTS_PRO = 5

    fun maxAlerts(isPro: Boolean): Int = if (isPro) MAX_ALERTS_PRO else MAX_ALERTS_FREE
  }
}
