package com.github.naz013.feature.home

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.github.naz013.ui.common.R
import com.github.naz013.feature.home.scheduleview.ScheduleHomeViewModel
import com.github.naz013.ui.common.compose.smartlist.SmartListChipItem
import com.github.naz013.ui.common.icon.DrawableCatalog
import com.github.naz013.ui.tag.TagChipState
import org.threeten.bp.LocalDate
import org.threeten.bp.LocalTime

data class HomeScreenState(
  val greeting: String = "",
  val daySummary: String = "",
  val headerNavigationItems: List<HeaderNavigationItem> = emptyList(),
  val addMenuItems: List<ScheduleHomeViewModel.EventType> = emptyList(),
  val listState: ListState = ListState.Loading,
  val bannerState: BannerState? = null,
  val isRescheduleSheetVisible: Boolean = false,
  val selectedCount: Int = 0,
  val selectionSheet: SelectionSheet? = null,
  val smartListChips: List<SmartListChipItem> = emptyList(),
  val selectedSmartListId: String? = null,
)

sealed interface SelectionSheet {
  data class MoveToGroup(
    val groups: List<GroupOption>,
  ) : SelectionSheet

  data class ApplyTags(
    val tags: List<TagChipState>,
    val selectedTagIds: Set<String> = emptySet(),
  ) : SelectionSheet
}

data class GroupOption(
  val id: String,
  val title: String,
  val color: Color,
)

fun HomeScreenState.withSelectedEvent(selectedEventId: String?): HomeScreenState =
  mapEvents { it.copy(isHighlighted = it.id == selectedEventId) }

/** Multi-select is for reminders only; [selectedCount] counts just the ids still on screen. */
internal fun HomeScreenState.withMultiSelection(selectedIds: Set<String>): HomeScreenState {
  val marked = mapEvents {
    it.copy(isSelected = it.type == HomeEvent.EventType.Reminder && it.id in selectedIds)
  }
  val ready = marked.listState as? ListState.Ready ?: return marked.copy(selectedCount = 0)
  return marked.copy(selectedCount = ready.schedule.events().count { it.isSelected })
}

internal fun TodaySchedule.events(): List<HomeEvent> =
  overdue + allDay + earlierTimed.map { it.event } + upcomingTimed.map { it.event } + anytime

private fun HomeScreenState.mapEvents(transform: (HomeEvent) -> HomeEvent): HomeScreenState {
  val ready = listState as? ListState.Ready ?: return this
  val schedule = ready.schedule
  fun List<TimeSection>.mapSections() = map { it.copy(event = transform(it.event)) }
  return copy(
    listState = ready.copy(
      schedule = schedule.copy(
        earlierTimed = schedule.earlierTimed.mapSections(),
        upcomingTimed = schedule.upcomingTimed.mapSections(),
        allDay = schedule.allDay.map(transform),
        anytime = schedule.anytime.map(transform),
        overdue = schedule.overdue.map(transform),
      ),
    ),
  )
}

data class HeaderNavigationItem(
  val titleRes: Int,
  val iconRes: Int,
  val color: Color,
  val navigationEvent: ScheduleHomeViewModel.ViewModelEvent,
  val subtitle: String,
)

sealed interface ListState {
  data object Loading : ListState

  data class Ready(
    val schedule: TodaySchedule = TodaySchedule(),
  ) : ListState

  data class Empty(
    val kind: EmptyKind = EmptyKind.NothingPlanned,
  ) : ListState
}

/** FirstRun is a brand new user with no content anywhere; NothingPlanned is a clear day. */
enum class EmptyKind(
  @param:StringRes val titleRes: Int,
  @param:StringRes val messageRes: Int?,
) {
  NothingPlanned(R.string.home_empty_today_title, null),
  FirstRun(R.string.home_first_run_title, R.string.home_first_run_message),
  NoSmartListMatches(R.string.home_empty_smart_list_title, null),
}

data class TodaySchedule(
  val earlierTimed: List<TimeSection> = emptyList(),
  val upcomingTimed: List<TimeSection> = emptyList(),
  val allDay: List<HomeEvent> = emptyList(),
  val anytime: List<HomeEvent> = emptyList(),
  val isEarlierExpanded: Boolean = false,
  val overdue: List<HomeEvent> = emptyList(),
  val isOverdueExpanded: Boolean = false,
) {
  val overdueCount: Int get() = overdue.size
  val earlierCount: Int get() = earlierTimed.size
  val showNowMarker: Boolean get() = earlierTimed.isNotEmpty() || upcomingTimed.isNotEmpty()
  val showEarlierHeader: Boolean get() = earlierTimed.isNotEmpty()
}

data class TimeSection(
  val time: String,
  val event: HomeEvent,
)

data class HomeEvent(
  val id: String,
  val text: String?,
  val description: String?,
  val groupName: String?,
  val remaining: String?,
  val color: Color,
  val action: EventAction?,
  val date: LocalDate,
  val time: LocalTime,
  val type: EventType,
  val isHighlighted: Boolean = false,
  val isSelected: Boolean = false,
  val isOverdue: Boolean = false,
  val iconRes: Int = DrawableCatalog.Fluent.Alert,
  val accentColor: Color? = null,
  val badge: String? = null,
) {
  data class EventAction(
    val icon: Int,
    val value: ResolvedEventAction,
  ) {
    companion object IconRes {
      val MakeCall = DrawableCatalog.Fluent.Phone
      val SendSms = DrawableCatalog.Fluent.Send
      val SendEmail = DrawableCatalog.Fluent.Send
      val OpenLink = DrawableCatalog.Fluent.Globe
      val OpenApp = DrawableCatalog.Fluent.Open
    }
  }

  enum class EventType {
    Reminder,
    Birthday,
    CalendarEvent,
    Task,
  }
}

sealed interface BannerState {
  data object Privacy : BannerState

  data object Login : BannerState

  data object WhatsNew : BannerState
}
