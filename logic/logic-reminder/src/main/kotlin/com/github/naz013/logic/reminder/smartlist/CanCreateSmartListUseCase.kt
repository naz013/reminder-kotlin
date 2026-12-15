package com.github.naz013.logic.reminder.smartlist

import com.github.naz013.platform.BuildInfo
import com.github.naz013.repository.SmartListRepository

class CanCreateSmartListUseCase(
  private val buildInfo: BuildInfo,
  private val smartListRepository: SmartListRepository
) {

  enum class Result { Allowed, LimitReached }

  suspend operator fun invoke(): Result {
    if (buildInfo.isPro) return Result.Allowed
    return if (smartListRepository.getAll().size >= FREE_SMART_LIST_LIMIT) {
      Result.LimitReached
    } else {
      Result.Allowed
    }
  }

  companion object {
    const val FREE_SMART_LIST_LIMIT = 1
  }
}
