package com.github.naz013.logic.reminder.smartlist

import com.github.naz013.appwidgets.AppWidgetUpdater
import com.github.naz013.files.DataType
import com.github.naz013.logging.Logger
import com.github.naz013.logic.schedule.ScheduleBackgroundWorkUseCase
import com.github.naz013.logic.schedule.WorkType
import com.github.naz013.repository.SmartListRepository

class DeleteSmartListUseCase(
  private val smartListRepository: SmartListRepository,
  private val scheduleBackgroundWorkUseCase: ScheduleBackgroundWorkUseCase,
  private val appWidgetUpdater: AppWidgetUpdater
) {
  suspend operator fun invoke(id: String) {
    smartListRepository.delete(id)
    scheduleBackgroundWorkUseCase(
      workType = WorkType.Delete,
      dataType = DataType.SMART_LIST,
      id = id
    )
    appWidgetUpdater.updateEventsWidget()
    Logger.i(TAG, "Deleted smart list with id = $id")
  }

  companion object {
    private const val TAG = "DeleteSmartListUseCase"
  }
}
