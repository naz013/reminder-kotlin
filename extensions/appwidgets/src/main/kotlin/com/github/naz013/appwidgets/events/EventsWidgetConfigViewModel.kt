package com.github.naz013.appwidgets.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.naz013.analytics.AnalyticsEventSender
import com.github.naz013.analytics.Widget
import com.github.naz013.analytics.WidgetUsedEvent
import com.github.naz013.appwidgets.AppWidgetPreferences
import com.github.naz013.appwidgets.AppWidgetUpdater
import com.github.naz013.appwidgets.compose.ComposeResourceProvider
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.repository.SmartListRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class EventsWidgetConfigViewModel(
  private val prefsProvider: EventsWidgetPrefsProvider,
  private val analyticsEventSender: AnalyticsEventSender,
  private val appWidgetUpdater: AppWidgetUpdater,
  appWidgetPreferences: AppWidgetPreferences,
  private val composeResourceProvider: ComposeResourceProvider,
  private val dispatcherProvider: DispatcherProvider,
  private val smartListRepository: SmartListRepository,
) : ViewModel() {

  private val _state = MutableStateFlow(
    EventsWidgetConfigState(selectedSmartListId = prefsProvider.getSmartListId())
  )
  val state = _state.asStateFlow()

  private val _saved = Channel<Unit>(Channel.CONFLATED)
  val saved = _saved.receiveAsFlow()

  init {
    _state.update {
      it.copy(
        palette = composeResourceProvider.getBackgroundColors(),
        textSize = prefsProvider.getTextSize().takeIf { it != 0f }?.toInt() ?: 14,
        hapticFeedbackEnabled = appWidgetPreferences.isHapticFeedbackEnabled,
      )
    }
    onBackgroundColorSelected(prefsProvider.getBackground())
    loadSmartLists()
  }

  private fun loadSmartLists() {
    viewModelScope.launch {
      val options = withContext(dispatcherProvider.io()) {
        smartListRepository.getAll()
          .sortedWith(compareByDescending<SmartList> { it.pinned }.thenBy { it.sortOrder })
          .map { UiSmartListWidgetOption(id = it.id, name = it.name) }
      }
      _state.update { current ->
        current.copy(
          smartLists = options,
          selectedSmartListId = current.selectedSmartListId?.takeIf { id -> options.any { it.id == id } }
        )
      }
    }
  }

  fun onSmartListSelected(id: String?) {
    _state.update { it.copy(selectedSmartListId = id) }
  }

  fun onBackgroundColorSelected(index: Int) {
    _state.update {
      it.copy(
        backgroundIndex = index,
        backgroundColor = it.palette[index],
        foregroundColor = composeResourceProvider.bestForegroundColor(it.palette[index]),
      )
    }
  }

  fun onSaveClick() {
    _state.update { it.copy(isTextSizeDialogVisible = true) }
  }

  fun onTextSizeChanged(size: Int) {
    _state.update { it.copy(textSize = size) }
  }

  fun onTextSizeDialogDismiss() {
    _state.update { it.copy(isTextSizeDialogVisible = false) }
  }

  fun onTextSizeDialogConfirm() {
    _state.update { it.copy(isTextSizeDialogVisible = false) }
    viewModelScope.launch {
      prefsProvider.setBackground(state.value.backgroundIndex)
      prefsProvider.setTextSize(state.value.textSize.toFloat())
      prefsProvider.setSmartListId(state.value.selectedSmartListId)

      analyticsEventSender.send(WidgetUsedEvent(Widget.EVENTS))
      appWidgetUpdater.updateEventsWidget(prefsProvider.widgetId)

      _saved.trySend(Unit)
    }
  }
}
