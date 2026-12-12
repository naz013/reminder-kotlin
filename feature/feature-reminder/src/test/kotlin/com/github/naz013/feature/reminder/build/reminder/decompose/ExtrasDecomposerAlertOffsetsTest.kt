package com.github.naz013.feature.reminder.build.reminder.decompose

import com.github.naz013.domain.reminder.BiType
import com.github.naz013.domain.reminder.v2.BuilderSchemeItemV2
import com.github.naz013.domain.reminder.v2.NotificationSettingsOverride
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.reminder.v2.withAlertOffsets
import com.github.naz013.feature.reminder.build.BeforeTimeBuilderItem
import com.github.naz013.feature.reminder.build.BuilderItem
import com.github.naz013.feature.reminder.build.bi.BiFactory
import com.github.naz013.feature.reminder.build.formatter.datetime.AlertOffsetsFormatter
import com.github.naz013.googlecalendar.GoogleCalendarApi
import com.github.naz013.platform.BuildInfo
import com.github.naz013.repository.GoogleTaskListRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDateTime

class ExtrasDecomposerAlertOffsetsTest {
  private val tenMinutes = 10 * 60_000L
  private val thirtyMinutes = 30 * 60_000L

  private lateinit var biFactory: BiFactory
  private lateinit var decomposer: ExtrasDecomposer

  @Before
  fun setUp() {
    biFactory = mockk()
    coEvery {
      biFactory.createWithValue<Any?, BuilderItem<Any?>>(any(), any(), any())
    } answers {
      val type = firstArg<BiType>()
      if (type == BiType.BEFORE_TIME) beforeTimeItem(secondArg()) else null
    }
    decomposer = ExtrasDecomposer(
      biFactory = biFactory,
      googleTaskListRepository = mockk<GoogleTaskListRepository>(relaxed = true),
      googleCalendarApi = mockk<GoogleCalendarApi>(relaxed = true),
      buildInfo = mockk<BuildInfo>(relaxed = true),
    )
  }

  @Test
  fun `restores several saved pre-event alerts into the before time item`() = runBlocking {
    val reminder = reminder(
      notification = NotificationSettingsOverride().withAlertOffsets(listOf(0L, tenMinutes, thirtyMinutes)),
      scheme = listOf(BiType.BEFORE_TIME),
    )

    val restored = restoredAlerts(decomposer(reminder))

    assertEquals(listOf(0L, tenMinutes, thirtyMinutes), restored)
  }

  @Test
  fun `restores a legacy single remind before value as one alert`() = runBlocking {
    val reminder = reminder(
      notification = NotificationSettingsOverride(remindBefore = tenMinutes),
      scheme = emptyList(),
    )

    val restored = restoredAlerts(decomposer(reminder))

    assertEquals(listOf(tenMinutes), restored)
  }

  @Test
  fun `restores at time alone when the builder scheme holds a before time item`() = runBlocking {
    val reminder = reminder(
      notification = NotificationSettingsOverride().withAlertOffsets(listOf(0L)),
      scheme = listOf(BiType.BEFORE_TIME),
    )

    val restored = restoredAlerts(decomposer(reminder))

    assertEquals(listOf(0L), restored)
  }

  @Test
  fun `drops the before time item for a zero remind before when the builder scheme lacks it`() = runBlocking {
    val reminder = reminder(
      notification = NotificationSettingsOverride().withAlertOffsets(listOf(0L)),
      scheme = listOf(BiType.SUMMARY),
    )

    val items = decomposer(reminder)

    assertTrue(items.filterIsInstance<BeforeTimeBuilderItem>().isEmpty())
  }

  @Test
  fun `restores no before time item when the reminder has no pre-event alerts at all`() = runBlocking {
    val reminder = reminder(notification = NotificationSettingsOverride(), scheme = listOf(BiType.BEFORE_TIME))

    val items = decomposer(reminder)

    assertTrue(items.filterIsInstance<BeforeTimeBuilderItem>().isEmpty())
  }

  private fun restoredAlerts(items: List<BuilderItem<*>>): List<Long>? =
    items.filterIsInstance<BeforeTimeBuilderItem>().singleOrNull()?.modifier?.getValue()

  private fun beforeTimeItem(value: Any?): BuilderItem<Any?> {
    val item = BeforeTimeBuilderItem(
      title = "",
      description = null,
      alertOffsetsFormatter = mockk<AlertOffsetsFormatter>(relaxed = true),
      maxAlerts = 5,
    )
    item.modifier.update(value as List<Long>?)
    @Suppress("UNCHECKED_CAST")
    return item as BuilderItem<Any?>
  }

  private fun reminder(notification: NotificationSettingsOverride, scheme: List<BiType>) =
    ReminderV2(
      recurrence = RecurrenceRule.Once,
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 1, 5, 9, 0)),
      notification = notification,
      builderScheme = scheme.mapIndexed { index, type -> BuilderSchemeItemV2(type = type.ordinal, position = index) },
    )
}
