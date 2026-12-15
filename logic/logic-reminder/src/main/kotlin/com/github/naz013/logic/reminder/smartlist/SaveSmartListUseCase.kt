package com.github.naz013.logic.reminder.smartlist

import com.github.naz013.appwidgets.AppWidgetUpdater
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.files.DataType
import com.github.naz013.logging.Logger
import com.github.naz013.logic.schedule.ScheduleBackgroundWorkUseCase
import com.github.naz013.logic.schedule.WorkType
import com.github.naz013.repository.SmartListRepository

class SaveSmartListUseCase(
  private val smartListRepository: SmartListRepository,
  private val scheduleBackgroundWorkUseCase: ScheduleBackgroundWorkUseCase,
  private val appWidgetUpdater: AppWidgetUpdater
) {
  suspend operator fun invoke(smartList: SmartList): SmartList {
    val toSave = smartList.copy(
      version = smartList.version + 1,
      syncState = SyncState.WaitingForUpload
    )
    smartListRepository.save(toSave)
    scheduleBackgroundWorkUseCase(
      workType = WorkType.Upload,
      dataType = DataType.SMART_LIST,
      id = toSave.id
    )
    appWidgetUpdater.updateEventsWidget()
    Logger.i(TAG, "Saved smart list: ${toSave.id}")
    return toSave
  }

  companion object {
    private const val TAG = "SaveSmartListUseCase"
  }
}
