package com.github.naz013.feature.reminder.preview

import android.content.Intent
import androidx.core.net.toUri
import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.naz013.ui.common.R
import com.github.naz013.feature.reminder.UiReminderCommonAdapter
import com.github.naz013.feature.reminder.UiReminderPlaceAdapter
import com.github.naz013.ui.group.UiGroupListAdapter
import com.github.naz013.feature.reminder.note.UiNoteListAdapter
import com.github.naz013.ui.reminder.UiReminderType
import com.github.naz013.files.BackupTool
import com.github.naz013.feature.reminder.build.valuedialog.controller.attachments.UriToAttachmentFileAdapter
import com.github.naz013.feature.reminder.preview.data.UiCalendarEventList
import com.github.naz013.logic.reminder.usecase.ToggleReminderStateUseCase
import com.github.naz013.logic.reminder.usecase.TogglePinnedReminderUseCase
import com.github.naz013.logic.reminder.usecase.MoveReminderToArchiveUseCase
import com.github.naz013.common.TextProvider
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.TaggedItemType
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.repeatsFromCompletion
import com.github.naz013.domain.reminder.v2.ReminderAction
import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.feature.common.livedata.Event
import com.github.naz013.feature.common.livedata.emit
import com.github.naz013.feature.common.viewmodel.PendingDeleteCoordinator
import com.github.naz013.feature.common.viewmodel.PendingEntity
import com.github.naz013.feature.common.viewmodel.mutableLiveEventOf
import com.github.naz013.feature.common.viewmodel.stateInWhileSubscribed
import com.github.naz013.cloudapi.dropbox.DropboxAuthManager
import com.github.naz013.cloudapi.googledrive.GoogleDriveAuthManager
import com.github.naz013.googlecalendar.GoogleCalendarApi
import com.github.naz013.logging.Logger
import com.github.naz013.logic.reminder.usecase.ActivateReminderUseCase
import com.github.naz013.logic.reminder.usecase.DeleteReminderUseCase
import com.github.naz013.logic.reminder.usecase.SaveReminderUseCase
import com.github.naz013.logic.reminder.usecase.SyncReminderToCloudUseCase
import com.github.naz013.logic.workflow.WorkflowConfig
import com.github.naz013.repository.CalendarEventRepository
import com.github.naz013.repository.GoogleTaskListRepository
import com.github.naz013.repository.GoogleTaskRepository
import com.github.naz013.repository.GroupV2Repository
import com.github.naz013.repository.NoteRepository
import com.github.naz013.repository.PomodoroSessionRepository
import com.github.naz013.repository.ReminderV2Repository
import com.github.naz013.repository.TagAssignmentRepository
import com.github.naz013.ui.googletask.GoogleTaskItemStateAdapter
import com.github.naz013.ui.tag.TagChipStateAdapter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.threeten.bp.LocalDate
import org.threeten.bp.LocalDateTime
import org.threeten.bp.LocalTime
import java.io.File
import java.util.UUID

internal class PreviewReminderViewModel(
  private val id: String,
  private val reminderV2Repository: ReminderV2Repository,
  private val googleCalendarApi: GoogleCalendarApi,
  private val dispatcherProvider: DispatcherProvider,
  private val uiReminderPlaceAdapter: UiReminderPlaceAdapter,
  private val uiReminderCommonAdapter: UiReminderCommonAdapter,
  private val uiGroupListAdapter: UiGroupListAdapter,
  private val uiNoteListAdapter: UiNoteListAdapter,
  private val googleTaskItemStateAdapter: GoogleTaskItemStateAdapter,
  private val uriToAttachmentFileAdapter: UriToAttachmentFileAdapter,
  private val backupTool: BackupTool,
  private val noteRepository: NoteRepository,
  private val googleTaskRepository: GoogleTaskRepository,
  private val googleTaskListRepository: GoogleTaskListRepository,
  private val calendarEventRepository: CalendarEventRepository,
  private val groupV2Repository: GroupV2Repository,
  private val dateTimeManager: DateTimeManager,
  private val textProvider: TextProvider,
  private val deleteReminderUseCase: DeleteReminderUseCase,
  private val moveReminderToArchiveUseCase: MoveReminderToArchiveUseCase,
  private val activateReminderUseCase: ActivateReminderUseCase,
  private val toggleReminderStateUseCase: ToggleReminderStateUseCase,
  private val togglePinnedReminderUseCase: TogglePinnedReminderUseCase,
  private val saveReminderUseCase: SaveReminderUseCase,
  private val tagAssignmentRepository: TagAssignmentRepository,
  private val tagChipStateAdapter: TagChipStateAdapter,
  private val syncReminderToCloudUseCase: SyncReminderToCloudUseCase,
  private val googleDriveAuthManager: GoogleDriveAuthManager,
  private val dropboxAuthManager: DropboxAuthManager,
  private val workflowConfig: WorkflowConfig,
  private val pomodoroSessionRepository: PomodoroSessionRepository,
  private val pendingDeleteCoordinator: PendingDeleteCoordinator,
) : ViewModel() {

  private val _state = MutableStateFlow(PreviewReminderState())
  val state = _state.stateInWhileSubscribed(PreviewReminderState())

  val event: LiveData<Event<ViewModelEvent>> field = mutableLiveEventOf()

  // Cached from the last load() rather than kept in PreviewReminderState, which only carries
  // already-formatted UI data - the click handler needs the raw action to resolve the call/sms/
  // app/link intent, same as GetActiveEventsForTheDayUseCase does for the Home screen.
  private var reminderAction: ReminderAction = ReminderAction.None

  init {
    // Reloads on any write to this reminder's row, including from the notification action
    // buttons' BroadcastReceiver, which has no other way to reach this screen.
    viewModelScope.launch(dispatcherProvider.default()) {
      reminderV2Repository.observeById(id).collect { load() }
    }
    viewModelScope.launch(dispatcherProvider.default()) {
      tagAssignmentRepository.observeTagsForItem(id, TaggedItemType.REMINDER)
        .map { tags -> tags.map { tagChipStateAdapter(it) } }
        .collect { tagChips ->
          _state.update { it.copy(tags = tagChips) }
        }
    }
  }

  fun onCopyClicked() {
    viewModelScope.launch(dispatcherProvider.default()) {
      var time = LocalTime.of(0, 0)
      val list = mutableListOf<LocalTime>()
      val times = mutableListOf<String>()
      var isRunning = true
      do {
        if (time.hour == 23 && time.minute == 30) {
          isRunning = false
        } else {
          list.add(time)
          times.add(dateTimeManager.getTime(time))
          time = time.plusMinutes(30)
        }
      } while (isRunning)

      withContext(dispatcherProvider.main()) {
        event.emit(
          ViewModelEvent.ShowCopyTimeDialog(
            times = list,
            titles = times,
          )
        )
      }
    }
  }

  fun onTargetActionClick() {
    when (val action = reminderAction) {
      is ReminderAction.Call -> event.emit(ViewModelEvent.MakeCall(action.target))
      is ReminderAction.Sms -> event.emit(ViewModelEvent.SendSms(action.target, action.subject))
      is ReminderAction.App -> event.emit(ViewModelEvent.OpenApp(action.target))
      is ReminderAction.Link -> event.emit(ViewModelEvent.OpenLink(action.target))
      is ReminderAction.Email, ReminderAction.Shopping, ReminderAction.None -> Unit
    }
  }

  fun onOpenCalendarClicked(id: Long) {
    if (id <= 0L) return
    val uri = "content://com.android.calendar/events/$id".toUri()
    val intent = Intent(Intent.ACTION_VIEW, uri)
    event.emit(ViewModelEvent.OpenCalendar(intent, textProvider.getString(R.string.calendar)))
  }

  fun onToggleClick() {
    viewModelScope.launch(dispatcherProvider.main()) {
      val reminder = withContext(dispatcherProvider.io()) {
        reminderV2Repository.getById(id)
      } ?: run {
        event.emit(ViewModelEvent.ShowError(textProvider.getString(R.string.error_reminder_not_found)))
        event.emit(ViewModelEvent.MoveBack)
        return@launch
      }
      if (reminder.isRemoved) {
        event.emit(
          ViewModelEvent.ShowError(textProvider.getString(R.string.error_reminder_is_already_removed_edit_it_first))
        )
        return@launch
      }
      Logger.i(TAG, "Toggling reminder, id: ${reminder.uuId}")
      val result = withContext(dispatcherProvider.io()) {
        toggleReminderStateUseCase(reminder)
      }
      if (!result.success) {
        event.emit(ViewModelEvent.ShowError(textProvider.getString(R.string.reminder_is_outdated)))
      }
    }
  }

  fun onSyncToCloudClick() {
    viewModelScope.launch(dispatcherProvider.main()) {
      val reminder = withContext(dispatcherProvider.io()) {
        reminderV2Repository.getById(id)
      } ?: return@launch
      Logger.i(TAG, "Syncing reminder to cloud, id: ${reminder.uuId}")
      withContext(dispatcherProvider.io()) {
        syncReminderToCloudUseCase(reminder)
      }
    }
  }

  fun onPinToggleClick() {
    viewModelScope.launch(dispatcherProvider.main()) {
      val reminder = withContext(dispatcherProvider.io()) {
        reminderV2Repository.getById(id)
      } ?: return@launch
      Logger.i(TAG, "Toggling pinned state, id: ${reminder.uuId}")
      withContext(dispatcherProvider.io()) {
        togglePinnedReminderUseCase(reminder)
      }
    }
  }

  fun onSubTaskRemoved(subTaskId: String) {
    viewModelScope.launch(dispatcherProvider.main()) {
      val reminder = withContext(dispatcherProvider.io()) {
        reminderV2Repository.getById(id)
      } ?: return@launch
      val subTasks = withContext(dispatcherProvider.default()) {
        reminder.shoppingItems.toMutableList().let { list ->
          val index = list.indexOfFirst { subtask -> subtask.uuId == subTaskId }
          if (index != -1) {
            list.removeAt(index)
            Logger.i(TAG, "Subtask removed, at index: $index, id: $subTaskId")
          }
          list
        }

      }
      saveReminder(reminder.copy(shoppingItems = subTasks.toList()))
    }
  }

  fun onSubTaskChecked(subTaskId: String) {
    viewModelScope.launch(dispatcherProvider.default()) {
      val reminder = reminderV2Repository.getById(id) ?: return@launch
      val subTasks = reminder.shoppingItems
      val index = subTasks.indexOfFirst { it.uuId == subTaskId }
      if (index != -1) {
        val updated = subTasks.toMutableList()
        updated[index] = updated[index].copy(isChecked = !updated[index].isChecked)
        saveReminder(reminder.copy(shoppingItems = updated.toList()))
      }
    }
  }

  fun deleteEvent(eventItem: UiCalendarEventList) {
    Logger.i(TAG, "Deleting calendar event, id: ${eventItem.id}")
    viewModelScope.launch(dispatcherProvider.default()) {
      if (eventItem.localId.isNotBlank()) {
        calendarEventRepository.delete(eventItem.localId)
      }
      googleCalendarApi.deleteEvent(eventItem.id)
      load()
    }
  }

  fun copyReminder(time: LocalTime) {
    Logger.i(TAG, "Copying reminder, id: $id, time: $time")
    viewModelScope.launch(dispatcherProvider.io()) {
      val reminder = reminderV2Repository.getById(id) ?: return@launch

      val date =
        reminder.schedule.eventDateTime?.let { dateTimeManager.utcToLocal(it) }?.toLocalDate()
          ?: LocalDate.now()
      var dateTime = LocalDateTime.of(date, time)

      while (dateTime < LocalDateTime.now()) {
        dateTime = dateTime.plusDays(1)
      }
      val eventDateTime = dateTimeManager.localToUtc(dateTime)

      val newItem =
        reminder.copy(
          uuId = UUID.randomUUID().toString(),
          summary = textProvider.getText(R.string.copy_of, reminder.summary),
          schedule = ReminderSchedule(startDateTime = eventDateTime, eventDateTime = eventDateTime),
        )
      activateReminderUseCase(newItem)
    }
  }

  fun onDeleteClick() {
    if (_state.value.canDelete) {
      deleteReminder()
    } else {
      _state.update { it.copy(showDeleteConfirm = true) }
    }
  }

  fun onDeleteDismiss() {
    _state.update { it.copy(showDeleteConfirm = false) }
  }

  fun onDeleteConfirmed() {
    _state.update { it.copy(showDeleteConfirm = false) }
    moveToTrash()
  }

  fun shareReminder() {
    viewModelScope.launch(dispatcherProvider.io()) {
      val reminder = reminderV2Repository.getById(id) ?: return@launch
      val file = backupTool.reminderToFile(reminder) ?: return@launch
      Logger.i(TAG, "Sharing reminder ${file.name}")
      withContext(dispatcherProvider.main()) {
        event.emit(
          ViewModelEvent.ShareData(
            file = file,
            title = reminder.summary,
          )
        )
      }
    }
  }

  private fun deleteReminder() {
    if (id in pendingDeleteCoordinator.pendingIds(PendingEntity.REMINDER).value) return
    Logger.i(TAG, "Deleting reminder, id: $id")
    pendingDeleteCoordinator.markPending(
      type = PendingEntity.REMINDER,
      id = id,
      message = textProvider.getText(R.string.reminder_deleted),
    ) {
      reminderV2Repository.getById(id)?.also {
        deleteReminderUseCase(it)
        Logger.i(TAG, "Deleted reminder: $id")
      } ?: Logger.e(TAG, "Cannot delete reminder with id = $id. Not found.")
    }
    event.emit(ViewModelEvent.Deleted(id))
  }

  private fun moveToTrash() {
    Logger.i(TAG, "Moving reminder to trash, id: $id")
    viewModelScope.launch(dispatcherProvider.io()) {
      moveReminderToArchiveUseCase(id)
      withContext(dispatcherProvider.main()) {
        event.emit(ViewModelEvent.MoveBack)
      }
    }
  }

  private fun saveReminder(reminder: ReminderV2) {
    Logger.i(TAG, "Saving reminder, id: ${reminder.uuId}")
    viewModelScope.launch(dispatcherProvider.io()) {
      saveReminderUseCase(reminder)
    }
  }

  private suspend fun loadWaitingForText(reminder: ReminderV2): String? {
    val predecessorId = reminder.startAfterReminderId ?: return null
    val predecessor = reminderV2Repository.getById(predecessorId)?.takeUnless { it.isRemoved } ?: return null
    return textProvider.getString(R.string.reminder_waiting_for, predecessor.summary)
  }

  private fun load() {
    viewModelScope.launch(dispatcherProvider.default()) {
      val reminder = withContext(dispatcherProvider.io()) {
        reminderV2Repository.getById(id)
      } ?: return@launch
      if (id in pendingDeleteCoordinator.pendingIds(PendingEntity.REMINDER).value) return@launch
      val reminderGroup = withContext(dispatcherProvider.io()) {
        reminder.groupId?.let { groupV2Repository.getById(it) }
      }

      reminderAction = reminder.action

      val waitingForText = withContext(dispatcherProvider.io()) { loadWaitingForText(reminder) }
      val status = uiReminderCommonAdapter.getReminderStatus(reminder.isActive, reminder.isRemoved)
      val due = uiReminderCommonAdapter.getDueV2(reminder)
      val target = uiReminderCommonAdapter.getTargetV2(reminder)
      val repeatLimitInfo = uiReminderCommonAdapter.getRepeatLimitInfoV2(reminder)
      val repeatUntilText = uiReminderCommonAdapter.getRepeatUntilV2(reminder.recurrence)
      val triggeredCountText = uiReminderCommonAdapter.getTriggeredCountTextV2(reminder)
      val snoozedCountText = uiReminderCommonAdapter.getSnoozedCountTextV2(reminder)
      val group = reminderGroup?.let { uiGroupListAdapter.convert(it) }
      val places = reminder.places.map { uiReminderPlaceAdapter.create(it) }
      val attachments = reminder.attachmentFiles.map { uriToAttachmentFileAdapter(it.toUri()) }
      val subTasks =
        if (reminder.action is ReminderAction.Shopping) {
          reminder.shoppingItems
            .filterNot { it.isDeleted }
            .sortedByDescending { !it.isChecked }
            .map { UiPreviewSubTask(id = it.uuId, text = it.summary, isChecked = it.isChecked) }
        } else {
          emptyList()
        }

      withContext(dispatcherProvider.main()) {
        _state.update {
          it.copy(
            id = reminder.uuId,
            isLoading = false,
            status = status,
            summary = reminder.summary,
            description = reminder.description?.takeIf { d -> d.isNotEmpty() },
            dueDateTime = due.formattedDateTime?.let { listOfNotNull(it, due.zoneLabel).joinToString(separator = " · ") },
            before = due.before.takeIf { waitingForText == null },
            repeat = due.repeat,
            repeatFromText = textProvider.getText(R.string.repeat_from_completion_badge)
              .takeIf { _ -> reminder.recurrence.repeatsFromCompletion() },
            repeatLimitText = repeatLimitInfo?.text,
            isRepeatLimitReached = repeatLimitInfo?.isLimitReached ?: false,
            repeatUntilText = repeatUntilText,
            triggeredCountText = triggeredCountText,
            snoozedCountText = snoozedCountText,
            remaining = due.remaining.takeIf { waitingForText == null },
            waitingForText = waitingForText,
            groupTitle = group?.title,
            priorityTitle =
              uiReminderCommonAdapter.getPriorityTitle(
                (reminder.notification.priority ?: ReminderPriority.NORMAL).ordinal,
              ),
            target = target,
            targetType = targetTypeV2(reminder.action),
            rawTarget = rawTargetV2(reminder.action),
            attachments = attachments,
            subTasks = subTasks,
            places = places,
            placesHeader = placesHeaderV2(reminder.recurrence, places.size),
            canCopy = canCopyV2(reminder.recurrence),
            canDelete = reminder.isRemoved,
            isPinned = reminder.isPinned,
            isCritical = reminder.isCritical,
            showSyncToCloud = reminder.offlineOnly &&
              (googleDriveAuthManager.isAuthorized() || dropboxAuthManager.isAuthorized()),
            isOfflineOnly = reminder.offlineOnly,
            workflowRulesVisible = workflowConfig.isEnabled,
          )
        }
      }

      withContext(dispatcherProvider.io()) {
        noteRepository.getById(reminder.noteId)
      }?.let { note ->
        withContext(dispatcherProvider.main()) {
          _state.update { it.copy(note = uiNoteListAdapter.convert(note)) }
        }
      }

      withContext(dispatcherProvider.io()) {
        googleTaskRepository.getByReminderId(reminder.uuId)
      }?.let { googleTask ->
        val list = withContext(dispatcherProvider.io()) {
          googleTaskListRepository.getById(googleTask.listId)
        }
        withContext(dispatcherProvider.main()) {
          _state.update { it.copy(googleTask = googleTaskItemStateAdapter.convert(googleTask, list)) }
        }
      }

      val focusedSeconds = withContext(dispatcherProvider.io()) {
        pomodoroSessionRepository.getTotalFocusSecondsByReminderId(reminder.uuId)
      }
      withContext(dispatcherProvider.main()) {
        _state.update {
          it.copy(focusedMinutesTotal = (focusedSeconds / SECONDS_PER_MINUTE).takeIf { minutes -> minutes > 0 })
        }
      }

      val events = withContext(dispatcherProvider.io()) {
        googleCalendarApi.loadEvents(reminder.uuId)
      }
      if (events.isNotEmpty()) {
        val calendarsMap = googleCalendarApi.getCalendarsList().associateBy { it.id }
        val calendarEvents =
          events.map { item ->
            UiCalendarEventList(
              id = item.id,
              localId = item.localId,
              title = item.title,
              description = item.description,
              calendarName = calendarsMap[item.calendarId]?.name,
              dateStartFormatted = dateTimeManager.getFullDateTime(item.dtStart).takeIf { item.dtStart != 0L },
              dateEndFormatted = dateTimeManager.getFullDateTime(item.dtEnd).takeIf { item.dtEnd != 0L },
            )
          }
        withContext(dispatcherProvider.main()) {
          _state.update { it.copy(calendarEvents = calendarEvents) }
        }
      }
    }
  }

  private fun placesHeaderV2(
    recurrence: RecurrenceRule,
    placesCount: Int,
  ): String =
    when (placesCount) {
      0 -> ""
      1 if recurrence is RecurrenceRule.LocationEnter ->
        textProvider.getText(R.string.builder_arriving_destination)

      1 -> textProvider.getText(R.string.builder_leaving_place)
      else -> textProvider.getText(R.string.places)
    }

  private fun canCopyV2(recurrence: RecurrenceRule): Boolean =
    recurrence is RecurrenceRule.Once || recurrence is RecurrenceRule.Daily

  private fun targetTypeV2(action: ReminderAction): UiReminderType? =
    when (action) {
      is ReminderAction.Call -> UiReminderType(UiReminderType.Base.DATE, UiReminderType.Kind.CALL)
      is ReminderAction.Sms -> UiReminderType(UiReminderType.Base.DATE, UiReminderType.Kind.SMS)
      is ReminderAction.Link -> UiReminderType(UiReminderType.Base.DATE, UiReminderType.Kind.LINK)
      is ReminderAction.App -> UiReminderType(UiReminderType.Base.DATE, UiReminderType.Kind.APP)
      is ReminderAction.Email -> UiReminderType(UiReminderType.Base.DATE, UiReminderType.Kind.EMAIL)
      ReminderAction.Shopping, ReminderAction.None -> null
    }

  private fun rawTargetV2(action: ReminderAction): String =
    when (action) {
      is ReminderAction.Call -> action.target
      is ReminderAction.Sms -> action.target
      is ReminderAction.Link -> action.target
      is ReminderAction.App -> action.target
      is ReminderAction.Email -> action.target
      ReminderAction.Shopping, ReminderAction.None -> ""
    }

  sealed interface ViewModelEvent {
    data object MoveBack : ViewModelEvent

    data class Deleted(val id: String) : ViewModelEvent

    data class ShowError(
      val message: String
    ) : ViewModelEvent

    data class ShareData(
      val file: File,
      val title: String,
    ) : ViewModelEvent

    data class OpenCalendar(
      val intent: Intent,
      val title: String,
    ) : ViewModelEvent

    data class ShowCopyTimeDialog(
      val times: List<LocalTime>,
      val titles: List<String>,
    ) : ViewModelEvent

    data class MakeCall(
      val target: String,
    ) : ViewModelEvent

    data class SendSms(
      val target: String,
      val message: String,
    ) : ViewModelEvent

    data class OpenApp(
      val target: String,
    ) : ViewModelEvent

    data class OpenLink(
      val target: String,
    ) : ViewModelEvent
  }

  companion object {
    private const val TAG = "PreviewReminderViewModel"
    private const val SECONDS_PER_MINUTE = 60
  }
}
