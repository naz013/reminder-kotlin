package com.github.naz013.appwidgets.events

import androidx.compose.ui.unit.sp
import com.github.naz013.appwidgets.AppWidgetPreferences
import com.github.naz013.appwidgets.R
import com.github.naz013.appwidgets.birthdays.UiBirthdayWidgetList
import com.github.naz013.appwidgets.birthdays.UiBirthdayWidgetListAdapter
import com.github.naz013.appwidgets.events.data.DateSorted
import com.github.naz013.appwidgets.events.data.EventsAppWidgetState
import com.github.naz013.appwidgets.events.data.UiReminderWidgetList
import com.github.naz013.appwidgets.events.data.UiReminderWidgetShopList
import com.github.naz013.appwidgets.events.data.UiShopListWidget
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.logging.Logger
import com.github.naz013.logic.reminder.smartlist.GetSmartListRemindersUseCase
import com.github.naz013.repository.BirthdayRepository
import com.github.naz013.repository.ReminderV2Repository
import java.text.SimpleDateFormat
import java.util.GregorianCalendar
import java.util.Locale
import java.util.UUID

internal class EventsAppWidgetViewModel(
  private val prefsProvider: EventsWidgetPrefsProvider,
  private val dateTimeManager: DateTimeManager,
  private val reminderV2Repository: ReminderV2Repository,
  private val birthdayRepository: BirthdayRepository,
  private val uiReminderWidgetListAdapter: UiReminderWidgetListAdapter,
  private val uiBirthdayWidgetListAdapter: UiBirthdayWidgetListAdapter,
  private val appWidgetPreferences: AppWidgetPreferences,
  private val getSmartListRemindersUseCase: GetSmartListRemindersUseCase
) {

  suspend fun getState(): EventsAppWidgetState {
    Logger.d(TAG, "Get state: ${prefsProvider.widgetId}")
    return if (prefsProvider.widgetId <= -2) {
      getPreviewState()
    } else {
      EventsAppWidgetState(
        widgetId = prefsProvider.widgetId,
        backgroundColor = prefsProvider.getBackground(),
        headerText = getCurrentDateFormatted(),
        itemTextSize = prefsProvider.getTextSize().toInt().sp,
        items = getEvents()
      )
    }
  }

  private fun getCurrentDateFormatted(): String {
    val cal = GregorianCalendar()
    val dateFormat = SimpleDateFormat("EEE, dd MMMM yyyy", Locale.getDefault())
    dateFormat.calendar = cal
    return dateFormat.format(cal.time)
  }

  private suspend fun getEvents(): List<DateSorted> {
    val smartListEvents = prefsProvider.getSmartListId()?.let { getSmartListEvents(it) }
    return smartListEvents ?: getAllEvents()
  }

  private suspend fun getSmartListEvents(smartListId: String): List<DateSorted>? {
    return getSmartListRemindersUseCase(smartListId, dateTimeManager.getCurrentDateTime())
      ?.reminders
      ?.map { uiReminderWidgetListAdapter.createV2(it) }
  }

  private suspend fun getAllEvents(): List<DateSorted> {
    val events = reminderV2Repository.getAll(active = true, removed = false)
      .map { uiReminderWidgetListAdapter.createV2(it) }
      .toMutableList()

    if (appWidgetPreferences.isBirthdayInWidgetEnabled) {
      val dateTime = dateTimeManager.getCurrentDateTime()
      birthdayRepository.getByDayMonth(
        dateTime.dayOfMonth,
        dateTime.monthValue - 1
      )
        .map { uiBirthdayWidgetListAdapter.convert(it) }
        .also { events.addAll(it) }
    }

    return events.sortedWith(compareBy { it.millis })
  }

  private fun getPreviewState(): EventsAppWidgetState {
    val backgroundCode = 10
    Logger.d(TAG, "Get state for preview")
    return EventsAppWidgetState(
      widgetId = prefsProvider.widgetId,
      backgroundColor = backgroundCode,
      headerText = getCurrentDateFormatted(),
      itemTextSize = 15.sp,
      items = getPreviewEvents()
    )
  }

  private fun getPreviewEvents(): List<DateSorted> {
    return listOf(
      UiReminderWidgetList(
        uuId = UUID.randomUUID().toString(),
        text = "Call to Person",
        dateTime = getCurrentDateFormatted(),
        millis = System.currentTimeMillis()
      ),
      UiBirthdayWidgetList(
        uuId = UUID.randomUUID().toString(),
        name = "Some Person",
        ageFormattedAndBirthdayDate = "25 years (25 December 2000)",
        millis = System.currentTimeMillis()
      ),
      UiReminderWidgetShopList(
        uuId = UUID.randomUUID().toString(),
        text = "Buy some goods",
        dateTime = null,
        millis = System.currentTimeMillis(),
        items = listOf(
          UiShopListWidget(
            iconRes = R.drawable.ic_fluent_checkbox_unchecked,
            text = "Apples"
          ),
          UiShopListWidget(
            iconRes = R.drawable.ic_fluent_checkbox_checked,
            text = "Butter"
          ),
          UiShopListWidget(
            iconRes = R.drawable.ic_fluent_checkbox_checked,
            text = "Flour"
          ),
          UiShopListWidget(
            iconRes = R.drawable.ic_fluent_checkbox_unchecked,
            text = "Milk"
          )
        )
      )
    )
  }

  companion object {
    private const val TAG = "EventsAppWidgetViewModel"
  }
}
