package com.github.naz013.feature.reminder.build.bi

import android.content.Context
import com.github.naz013.ui.common.R
import com.github.naz013.ui.group.UiGroupListAdapter
import com.github.naz013.feature.reminder.note.UiNoteListAdapter
import com.github.naz013.logic.reminder.ReminderPreferences
import com.github.naz013.feature.reminder.build.ApplicationBuilderItem
import com.github.naz013.feature.reminder.build.ArrivingCoordinatesBuilderItem
import com.github.naz013.feature.reminder.build.AttachmentsBuilderItem
import com.github.naz013.feature.reminder.build.BeforeTimeBuilderItem
import com.github.naz013.feature.reminder.build.BuilderItem
import com.github.naz013.feature.reminder.build.BypassDndBuilderItem
import com.github.naz013.feature.reminder.build.CategoryBuilderItem
import com.github.naz013.feature.reminder.build.DateBuilderItem
import com.github.naz013.feature.reminder.build.DayOfMonthBuilderItem
import com.github.naz013.feature.reminder.build.DayOfYearBuilderItem
import com.github.naz013.feature.reminder.build.DaysOfWeekBuilderItem
import com.github.naz013.feature.reminder.build.DelayMinutesBuilderItem
import com.github.naz013.feature.reminder.build.DescriptionBuilderItem
import com.github.naz013.feature.reminder.build.EmailBuilderItem
import com.github.naz013.feature.reminder.build.EmailSubjectBuilderItem
import com.github.naz013.feature.reminder.build.GoogleCalendarBuilderItem
import com.github.naz013.feature.reminder.build.GoogleCalendarDurationBuilderItem
import com.github.naz013.feature.reminder.build.GoogleTaskListBuilderItem
import com.github.naz013.feature.reminder.build.GroupBuilderItem
import com.github.naz013.feature.reminder.build.LeavingCoordinatesBuilderItem
import com.github.naz013.feature.reminder.build.LedColorBuilderItem
import com.github.naz013.feature.reminder.build.LocationDelayDateBuilderItem
import com.github.naz013.feature.reminder.build.LocationDelayTimeBuilderItem
import com.github.naz013.feature.reminder.build.LockScreenVisibilityBuilderItem
import com.github.naz013.feature.reminder.build.NoteBuilderItem
import com.github.naz013.feature.reminder.build.OtherParamsBuilderItem
import com.github.naz013.feature.reminder.build.PhoneCallBuilderItem
import com.github.naz013.feature.reminder.build.PriorityBuilderItem
import com.github.naz013.feature.reminder.build.RepeatIntervalBuilderItem
import com.github.naz013.feature.reminder.build.RepeatLimitBuilderItem
import com.github.naz013.feature.reminder.build.RepeatTimeBuilderItem
import com.github.naz013.feature.reminder.build.SmsBuilderItem
import com.github.naz013.feature.reminder.build.SubTasksBuilderItem
import com.github.naz013.feature.reminder.build.SummaryBuilderItem
import com.github.naz013.feature.reminder.build.TimeBuilderItem
import com.github.naz013.feature.reminder.build.TimerBuilderItem
import com.github.naz013.feature.reminder.build.TimerExclusionBuilderItem
import com.github.naz013.feature.reminder.build.VibrationPatternBuilderItem
import com.github.naz013.feature.reminder.build.TimeZoneBuilderItem
import com.github.naz013.feature.reminder.build.WakeScreenBuilderItem
import com.github.naz013.feature.reminder.build.WebAddressBuilderItem
import com.github.naz013.feature.reminder.build.adapter.BiTypeForUiAdapter
import com.github.naz013.feature.reminder.build.formatter.ApplicationFormatter
import com.github.naz013.feature.reminder.build.formatter.AttachmentsFormatter
import com.github.naz013.feature.reminder.build.formatter.BypassDndFormatter
import com.github.naz013.feature.reminder.build.formatter.CalendarDurationFormatter
import com.github.naz013.ui.notification.settings.CategoryFormatter
import com.github.naz013.ui.notification.settings.DelayMinutesFormatter
import com.github.naz013.feature.reminder.build.formatter.LedColorFormatter
import com.github.naz013.ui.notification.settings.LockScreenVisibilityFormatter
import com.github.naz013.feature.reminder.build.formatter.OtherParamsFormatter
import com.github.naz013.ui.notification.settings.PriorityFormatter
import com.github.naz013.feature.reminder.build.formatter.RepeatLimitFormatter
import com.github.naz013.feature.reminder.build.formatter.TimerExclusionFormatter
import com.github.naz013.ui.notification.settings.VibrationPatternFormatter
import com.github.naz013.feature.reminder.build.formatter.WakeScreenFormatter
import com.github.naz013.feature.reminder.build.formatter.datetime.AlertDurationFormatter
import com.github.naz013.feature.reminder.build.formatter.datetime.AlertOffsetsFormatter
import com.github.naz013.feature.reminder.build.formatter.datetime.DateFormatter
import com.github.naz013.feature.reminder.build.formatter.datetime.DayOfMonthFormatter
import com.github.naz013.feature.reminder.build.formatter.datetime.DayOfYearFormatter
import com.github.naz013.feature.reminder.build.formatter.datetime.RepeatIntervalFormatter
import com.github.naz013.feature.reminder.build.formatter.datetime.RepeatTimeFormatter
import com.github.naz013.feature.reminder.build.formatter.datetime.TimeFormatter
import com.github.naz013.feature.reminder.build.formatter.datetime.TimerFormatter
import com.github.naz013.feature.reminder.build.formatter.datetime.WeekdayArrayFormatter
import com.github.naz013.feature.reminder.build.formatter.`object`.NoteFormatter
import com.github.naz013.feature.reminder.build.formatter.`object`.PlaceFormatter
import com.github.naz013.feature.reminder.build.timezone.TimeZoneCatalog
import com.github.naz013.ui.reminder.ShopItemsFormatter
import com.github.naz013.ui.map.DefaultRadiusFormatter
import com.github.naz013.cloudapi.googletasks.GoogleTasksAuthManager
import com.github.naz013.common.ContextProvider
import com.github.naz013.common.PackageManagerWrapper
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.reminder.BiType
import com.github.naz013.logging.Logger
import com.github.naz013.repository.GoogleTaskListRepository
import com.github.naz013.platform.BuildInfo
import com.github.naz013.repository.GroupV2Repository
import com.github.naz013.repository.NoteRepository

internal class BiFactory(
  private val contextProvider: ContextProvider,
  private val biTypeForUiAdapter: BiTypeForUiAdapter,
  private val dateTimeManager: DateTimeManager,
  private val groupV2Repository: GroupV2Repository,
  private val uiGroupListAdapter: UiGroupListAdapter,
  private val googleTaskListRepository: GoogleTaskListRepository,
  private val googleTasksAuthManager: GoogleTasksAuthManager,
  private val packageManagerWrapper: PackageManagerWrapper,
  private val reminderPreferences: ReminderPreferences,
  private val biFactoryICal: BiFactoryICal,
  private val noteRepository: NoteRepository,
  private val uiNoteListAdapter: UiNoteListAdapter,
  private val buildInfo: BuildInfo,
) {
  private val context: Context = contextProvider.themedContext

  suspend fun <V, T : BuilderItem<V>> createWithValue(
    biType: BiType,
    value: V?,
    clazz: Class<T>,
  ): T? =
    createTyped(biType, clazz)
      ?.apply { modifier.update(value) }

  private suspend fun <T : BuilderItem<*>> createTyped(
    biType: BiType,
    clazz: Class<T>,
  ): T? {
    val created = create(biType)
    Logger.d(TAG, "createTyped: created=$created, wanted=$clazz")
    return created.takeIf { it::class.java == clazz } as? T
  }

  suspend fun create(biType: BiType): BuilderItem<*> =
    when (biType) {
      BiType.SUMMARY -> {
        SummaryBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_what_you_want_to_remind_you),
        )
      }

      BiType.DESCRIPTION -> {
        DescriptionBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_write_more_details),
        )
      }

      BiType.DATE -> {
        DateBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_provide_date),
          dateFormatter = DateFormatter(dateTimeManager),
        )
      }

      BiType.TIME -> {
        TimeBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_provide_time),
          timeFormatter = TimeFormatter(dateTimeManager),
        )
      }

      BiType.DAYS_OF_WEEK -> {
        DaysOfWeekBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_repeat_on_selected_days),
          weekdayArrayFormatter = WeekdayArrayFormatter(context),
        )
      }

      BiType.DAY_OF_MONTH -> {
        DayOfMonthBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_repeat_on_selected_day_of_month),
          dayOfMonthFormatter = DayOfMonthFormatter(context),
        )
      }

      BiType.DAY_OF_YEAR -> {
        DayOfYearBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_repeat_on_selected_day_of_year),
          dayOfYearFormatter = DayOfYearFormatter(dateTimeManager),
        )
      }

      BiType.COUNTDOWN_TIMER -> {
        TimerBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_set_countdown_time),
          timerFormatter = TimerFormatter(context),
        )
      }

      BiType.COUNTDOWN_TIMER_EXCLUSION -> {
        TimerExclusionBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description =
            context.getString(
              R.string.builder_add_exclusion_when_do_not_trigger_notification,
            ),
          timerExclusionFormatter = TimerExclusionFormatter(context, dateTimeManager),
        )
      }

      BiType.GROUP -> {
        GroupBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.choose_group),
          groups = groupV2Repository.getAll().map { uiGroupListAdapter.convert(it) },
          defaultGroup =
            groupV2Repository
              .defaultGroup()
              ?.let { uiGroupListAdapter.convert(it) },
        )
      }

      BiType.BEFORE_TIME -> {
        BeforeTimeBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description =
            context.getString(
              R.string.builder_set_how_much_time_before_the_event_should_show_the_notification,
            ),
          alertOffsetsFormatter =
            AlertOffsetsFormatter(
              context,
              AlertDurationFormatter { context.resources.configuration.locales[0] },
            ),
          maxAlerts = AlertOffsetsModifier.maxAlerts(buildInfo.isPro),
        )
      }

      BiType.REPEAT_TIME -> {
        RepeatTimeBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_set_how_often_the_event_should_repeat),
          repeatTimeFormatter = RepeatTimeFormatter(context, dateTimeManager),
        )
      }

      BiType.REPEAT_INTERVAL -> {
        RepeatIntervalBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_set_interval_for_the_repeating),
          repeatIntervalFormatter = RepeatIntervalFormatter(),
        )
      }

      BiType.REPEAT_LIMIT -> {
        RepeatLimitBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_set_number_of_repetitions),
          repeatLimitFormatter = RepeatLimitFormatter(context),
        )
      }

      BiType.PRIORITY -> {
        PriorityBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_set_priority_for_the_notification),
          priorityFormatter = PriorityFormatter(context),
        )
      }

      BiType.LED_COLOR -> {
        LedColorBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_set_led_color_for_the_notification),
          ledColorFormatter = LedColorFormatter(context),
        )
      }

      BiType.CATEGORY -> {
        CategoryBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_set_category_for_the_notification),
          categoryFormatter = CategoryFormatter(context),
        )
      }

      BiType.LOCK_SCREEN_VISIBILITY -> {
        LockScreenVisibilityBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description =
            context.getString(
              R.string.builder_set_lock_screen_visibility_for_the_notification,
            ),
          lockScreenVisibilityFormatter = LockScreenVisibilityFormatter(context),
        )
      }

      BiType.BYPASS_DND -> {
        BypassDndBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description =
            context.getString(
              R.string.builder_set_bypass_do_not_disturb_for_the_notification,
            ),
          bypassDndFormatter = BypassDndFormatter(context),
        )
      }

      BiType.WAKE_SCREEN -> {
        WakeScreenBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_set_wake_screen_for_the_notification),
          wakeScreenFormatter = WakeScreenFormatter(context),
        )
      }

      BiType.VIBRATION_PATTERN -> {
        VibrationPatternBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description =
            context.getString(
              R.string.builder_set_vibration_pattern_for_the_notification,
            ),
          vibrationPatternFormatter = VibrationPatternFormatter(context),
        )
      }

      BiType.DELAY_MINUTES -> {
        DelayMinutesBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_set_delay_for_the_notification),
          delayMinutesFormatter = DelayMinutesFormatter(context),
        )
      }

      BiType.ATTACHMENTS -> {
        AttachmentsBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_add_attachments_to_the_reminder),
          attachmentsFormatter = AttachmentsFormatter(context),
        )
      }

      BiType.PHONE_CALL -> {
        PhoneCallBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_make_a_phone_call_to_the_number),
        )
      }

      BiType.SMS -> {
        SmsBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_send_sms_to_the_number),
        )
      }

      BiType.GOOGLE_TASK_LIST -> {
        GoogleTaskListBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description =
            context.getString(
              R.string.builder_select_google_task_list_where_the_reminder_should_be_added,
            ),
          taskLists = googleTaskListRepository.getAll(),
          googleTasksAuthManager = googleTasksAuthManager,
        )
      }

      BiType.GOOGLE_CALENDAR -> {
        GoogleCalendarBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description =
            context.getString(
              R.string.builder_select_google_calendar_where_the_reminder_should_be_added,
            ),
        )
      }

      BiType.GOOGLE_CALENDAR_DURATION -> {
        GoogleCalendarDurationBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description =
            context.getString(
              R.string.builder_set_duration_for_the_event_in_the_google_calendar,
            ),
          calendarDurationFormatter = CalendarDurationFormatter(context, dateTimeManager),
        )
      }

      BiType.EMAIL -> {
        EmailBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_set_email_action_to_the_reminder),
        )
      }

      BiType.EMAIL_SUBJECT -> {
        EmailSubjectBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_set_subject_for_the_email),
        )
      }

      BiType.LINK -> {
        WebAddressBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_set_open_link_action_to_the_reminder),
        )
      }

      BiType.APPLICATION -> {
        ApplicationBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_set_application_action_to_the_reminder),
          applicationFormatter = ApplicationFormatter(packageManagerWrapper),
        )
      }

      BiType.OTHER_PARAMS -> {
        OtherParamsBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description =
            context.getString(
              R.string.builder_customize_additional_parameters_for_a_reminder,
            ),
          otherParamsFormatter = OtherParamsFormatter(context),
        )
      }

      BiType.SUB_TASKS -> {
        SubTasksBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_add_list_of_subtasks_to_the_reminder),
          shopItemsFormatter = ShopItemsFormatter(context),
          dateTimeManager = dateTimeManager,
        )
      }

      BiType.ARRIVING_COORDINATES -> {
        ArrivingCoordinatesBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_arriving_destination_description),
          placeFormatter =
            PlaceFormatter(
              DefaultRadiusFormatter(
                context = context,
                useMetric = reminderPreferences.useMetric,
              ),
            ),
        )
      }

      BiType.LEAVING_COORDINATES -> {
        LeavingCoordinatesBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_leaving_place_description),
          placeFormatter =
            PlaceFormatter(
              DefaultRadiusFormatter(
                context = context,
                useMetric = reminderPreferences.useMetric,
              ),
            ),
        )
      }

      BiType.LOCATION_DELAY_DATE -> {
        LocationDelayDateBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_delay_date_description),
          dateFormatter = DateFormatter(dateTimeManager),
        )
      }

      BiType.LOCATION_DELAY_TIME -> {
        LocationDelayTimeBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_delay_time_description),
          timeFormatter = TimeFormatter(dateTimeManager),
        )
      }

      BiType.NOTE -> {
        NoteBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_attach_note_to_the_reminder),
          noteFormatter = NoteFormatter(),
          notes =
            noteRepository.getAll(isArchived = false).map {
              uiNoteListAdapter.convert(it)
            },
        )
      }

      BiType.TIME_ZONE -> {
        TimeZoneBuilderItem(
          title = biTypeForUiAdapter.getUiString(biType),
          description = context.getString(R.string.builder_time_zone_description),
          catalog = TimeZoneCatalog(deviceLabel = context.getString(R.string.time_zone_device)),
        )
      }

      else -> {
        if (BiGroup.ICAL.types.contains(biType)) {
          biFactoryICal.create(biType)
        } else {
          throw IllegalArgumentException("Unknown biType: $biType")
        }
      }
    }

  companion object {
    private const val TAG = "BiFactory"
  }
}
