package com.github.naz013.logic.reminder.smartlist

import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.files.DataType
import com.github.naz013.logging.Logger
import com.github.naz013.logic.schedule.ScheduleBackgroundWorkUseCase
import com.github.naz013.logic.schedule.WorkType
import com.github.naz013.repository.SmartListRepository

class ReorderSmartListsUseCase(
  private val smartListRepository: SmartListRepository,
  private val scheduleBackgroundWorkUseCase: ScheduleBackgroundWorkUseCase
) {

  enum class Direction { UP, DOWN }

  /**
   * Moves the list one step within its pinned/unpinned group and returns the resulting display order.
   * A move at the edge of the group, or of an unknown list, is a no-op.
   */
  suspend operator fun invoke(id: String, direction: Direction): List<SmartList> {
    val ordered = smartListRepository.getAll().sortedForDisplay()
    val index = ordered.indexOfFirst { it.id == id }
    if (index < 0) return ordered
    val targetIndex = if (direction == Direction.UP) index - 1 else index + 1
    val moved = ordered[index]
    val neighbour = ordered.getOrNull(targetIndex)
    if (neighbour == null || neighbour.pinned != moved.pinned) return ordered

    val reordered = ordered.toMutableList().apply {
      this[index] = neighbour
      this[targetIndex] = moved
    }
    val result = reordered.mapIndexed { position, list -> list to position }
    val changed = result
      .filter { (list, position) -> list.sortOrder != position }
      .map { (list, position) ->
        list.copy(
          sortOrder = position,
          version = list.version + 1,
          syncState = SyncState.WaitingForUpload
        )
      }
    if (changed.isEmpty()) return reordered
    smartListRepository.saveAll(changed)
    changed.forEach {
      scheduleBackgroundWorkUseCase(
        workType = WorkType.Upload,
        dataType = DataType.SMART_LIST,
        id = it.id
      )
    }
    Logger.i(TAG, "Reordered smart lists, changed: ${changed.size}")
    val changedById = changed.associateBy { it.id }
    return reordered.map { changedById[it.id] ?: it }
  }

  private fun List<SmartList>.sortedForDisplay(): List<SmartList> {
    return sortedWith(compareByDescending<SmartList> { it.pinned }.thenBy { it.sortOrder })
  }

  companion object {
    private const val TAG = "ReorderSmartListsUseCase"
  }
}
