package com.github.naz013.logic.reminder

import com.github.naz013.logic.reminder.behavior.BehaviorStrategyResolverV2
import com.github.naz013.logic.reminder.occurrence.CalculateReminderOccurrencesUseCase
import com.github.naz013.logic.reminder.occurrence.ReminderOccurrenceCalculatorFactoryV2
import com.github.naz013.logic.reminder.query.ResolveReminderV2NotificationSettingsUseCase
import com.github.naz013.logic.reminder.scheduling.CompletionBasedScheduleCalculator
import com.github.naz013.logic.reminder.scheduling.EventDateTimeCalculatorV2
import com.github.naz013.logic.reminder.chain.ReminderChainValidator
import com.github.naz013.logic.reminder.usecase.ActivateChainedRemindersUseCase
import com.github.naz013.logic.reminder.usecase.ActivateReminderUseCase
import com.github.naz013.logic.reminder.usecase.ResolveChainedStartUseCase
import com.github.naz013.logic.reminder.usecase.CompleteReminderUseCase
import com.github.naz013.logic.reminder.usecase.CompleteRelatedGoogleTaskUseCase
import com.github.naz013.logic.reminder.usecase.DeactivateReminderUseCase
import com.github.naz013.logic.reminder.usecase.DeleteAllReminderUseCase
import com.github.naz013.logic.reminder.usecase.DeleteReminderUseCase
import com.github.naz013.logic.reminder.usecase.FindStartAfterCandidatesUseCase
import com.github.naz013.logic.reminder.usecase.HandleZoneChangeUseCase
import com.github.naz013.logic.reminder.usecase.MoveReminderToArchiveUseCase
import com.github.naz013.logic.reminder.usecase.RescheduleRemindersUseCase
import com.github.naz013.logic.reminder.usecase.ResolveWaitingTitlesUseCase
import com.github.naz013.logic.reminder.usecase.RestoreReminderStatesUseCase
import com.github.naz013.logic.reminder.usecase.PauseReminderUseCase
import com.github.naz013.logic.reminder.usecase.ResumeReminderUseCase
import com.github.naz013.logic.reminder.usecase.SaveOneTimeReminderUseCaseImpl
import com.github.naz013.logic.reminder.usecase.SaveReminderUseCase
import com.github.naz013.logic.reminder.usecase.SkipReminderUseCase
import com.github.naz013.logic.reminder.snooze.SnoozePresetResolver
import com.github.naz013.logic.reminder.usecase.SnoozeReminderToPresetUseCase
import com.github.naz013.logic.reminder.usecase.SnoozeReminderToPresetUseCaseImpl
import com.github.naz013.logic.reminder.usecase.SnoozeReminderUseCase
import com.github.naz013.logic.reminder.usecase.SnoozeReminderUseCaseImpl
import com.github.naz013.logic.reminder.usecase.StartLocationTrackingUseCase
import com.github.naz013.logic.reminder.usecase.StopLocationTrackingUseCase
import com.github.naz013.logic.reminder.usecase.SyncReminderToCloudUseCase
import com.github.naz013.logic.reminder.usecase.TogglePinnedReminderUseCase
import com.github.naz013.logic.reminder.usecase.ToggleReminderStateUseCase
import com.github.naz013.logic.reminder.usecase.UpdatePermanentReminderNotificationUseCase
import com.github.naz013.logic.reminder.usecase.google.SaveReminderToGoogleCalendarUseCase
import com.github.naz013.logic.reminder.usecase.google.SaveReminderToGoogleTasksUseCase
import com.github.naz013.logic.reminder.today.GetTodayScheduleUseCase
import com.github.naz013.logic.reminder.smartlist.CanCreateSmartListUseCase
import com.github.naz013.logic.reminder.smartlist.DeleteSmartListUseCase
import com.github.naz013.logic.reminder.smartlist.GetSmartListRemindersUseCase
import com.github.naz013.logic.reminder.smartlist.ReorderSmartListsUseCase
import com.github.naz013.logic.reminder.smartlist.SaveSmartListUseCase
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.module

val logicReminderModule = module {
  factoryOf(::ScheduleReminderUploadUseCase)
  factoryOf(::BehaviorStrategyResolverV2)
  factoryOf(::ReminderOccurrenceCalculatorFactoryV2)
  factoryOf(::CalculateReminderOccurrencesUseCase)

  factoryOf(::ResolveReminderV2NotificationSettingsUseCase)

  factoryOf(::ActivateReminderUseCase)
  factoryOf(::CompletionBasedScheduleCalculator)
  factoryOf(::ReminderChainValidator)
  factoryOf(::ResolveChainedStartUseCase)
  factoryOf(::ActivateChainedRemindersUseCase)
  factoryOf(::HandleZoneChangeUseCase)
  factoryOf(::FindStartAfterCandidatesUseCase)
  factoryOf(::ResolveWaitingTitlesUseCase)
  factory { SaveReminderUseCase(get(), get(), get(), lazy { get() }, get()) }
  factoryOf(::CompleteRelatedGoogleTaskUseCase)

  factoryOf(::StopLocationTrackingUseCase)
  factoryOf(::StartLocationTrackingUseCase)

  factoryOf(::UpdatePermanentReminderNotificationUseCase)

  factoryOf(::PauseReminderUseCase)
  factoryOf(::DeactivateReminderUseCase)
  factoryOf(::MoveReminderToArchiveUseCase)

  factory { DeleteReminderUseCase(get(), get(), get(), get(), get(), get(), get(), lazy { get() }) }
  factoryOf(::DeleteAllReminderUseCase)

  factoryOf(::SaveReminderToGoogleTasksUseCase)
  factoryOf(::SaveReminderToGoogleCalendarUseCase)

  factory { SaveOneTimeReminderUseCaseImpl(get(), get(), get()) as SaveOneTimeReminderUseCase }

  factoryOf(::ResumeReminderUseCase)
  factoryOf(::CompleteReminderUseCase)
  factoryOf(::SkipReminderUseCase)
  factoryOf(::RescheduleRemindersUseCase)
  factoryOf(::RestoreReminderStatesUseCase)
  factoryOf(::ToggleReminderStateUseCase)
  factoryOf(::TogglePinnedReminderUseCase)
  factoryOf(::SyncReminderToCloudUseCase)
  factory { EventDateTimeCalculatorV2(get(), get()) }
  factoryOf(::GetTodayScheduleUseCase)
  factoryOf(::GetSmartListRemindersUseCase)
  factoryOf(::SaveSmartListUseCase)
  factoryOf(::DeleteSmartListUseCase)
  factoryOf(::ReorderSmartListsUseCase)
  factoryOf(::CanCreateSmartListUseCase)

  factory { SnoozeReminderUseCaseImpl(get(), get(), get(), get(), get(), lazy { get() }) as SnoozeReminderUseCase }
  factory { SnoozePresetResolver() }
  factory { SnoozeReminderToPresetUseCaseImpl(get(), get(), get()) as SnoozeReminderToPresetUseCase }
}
