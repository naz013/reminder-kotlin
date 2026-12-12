package com.github.naz013.feature.reminder.build.reminder

import com.github.naz013.domain.reminder.BiType
import com.github.naz013.domain.reminder.v2.BuilderSchemeItemV2
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.feature.reminder.build.BuilderItem
import com.github.naz013.feature.reminder.build.bi.BiFactory
import com.github.naz013.feature.reminder.build.bi.BiFilter
import com.github.naz013.feature.reminder.build.reminder.decompose.TypeDecomposer
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.threeten.bp.LocalDateTime

class ReminderToBiDecomposerTest {
  private val timeItem = item(BiType.TIME)
  private val weekdaysItem = item(BiType.DAYS_OF_WEEK)
  private val intervalItem = item(BiType.REPEAT_INTERVAL)

  private val typeDecomposer = mockk<TypeDecomposer>()
  private val decomposer = ReminderToBiDecomposer(
    biFactory = mockk<BiFactory>(),
    typeDecomposer = typeDecomposer,
    actionDecomposer = mockk(relaxed = true),
    extrasDecomposer = mockk(relaxed = true),
    groupDecomposer = mockk(relaxed = true),
    biFilter = mockk<BiFilter> { every { this@mockk.invoke(any()) } returns true },
    noteDecomposer = mockk(relaxed = true),
    timeZoneDecomposer = mockk(relaxed = true),
  )

  @Test
  fun `keeps a weekly interval that is missing from the saved layout`() = runBlocking {
    coEvery { typeDecomposer(any()) } returns listOf(timeItem, weekdaysItem, intervalItem)

    val items = decomposer(reminder(scheme = listOf(BiType.DAYS_OF_WEEK, BiType.TIME)))

    assertEquals(listOf(weekdaysItem, timeItem, intervalItem), items)
  }

  @Test
  fun `keeps the saved position of a weekly interval`() = runBlocking {
    coEvery { typeDecomposer(any()) } returns listOf(timeItem, weekdaysItem, intervalItem)

    val items = decomposer(reminder(scheme = listOf(BiType.REPEAT_INTERVAL, BiType.DAYS_OF_WEEK, BiType.TIME)))

    assertEquals(listOf(intervalItem, weekdaysItem, timeItem), items)
  }

  private fun item(type: BiType) = mockk<BuilderItem<*>> { every { biType } returns type }

  private fun reminder(scheme: List<BiType>) =
    ReminderV2(
      recurrence = RecurrenceRule.Weekly(weekdays = listOf(0, 1, 0, 0, 0, 0, 0), repeatInterval = 2),
      schedule = ReminderSchedule(startDateTime = LocalDateTime.of(2026, 1, 5, 9, 0)),
      builderScheme = scheme.mapIndexed { index, type -> BuilderSchemeItemV2(type = type.ordinal, position = index) },
    )
}
