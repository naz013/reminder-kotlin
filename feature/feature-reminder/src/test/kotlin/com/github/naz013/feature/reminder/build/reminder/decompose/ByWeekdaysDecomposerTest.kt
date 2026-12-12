package com.github.naz013.feature.reminder.build.reminder.decompose

import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.reminder.BiType
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.feature.reminder.build.DaysOfWeekBuilderItem
import com.github.naz013.feature.reminder.build.RepeatIntervalBuilderItem
import com.github.naz013.feature.reminder.build.TimeBuilderItem
import com.github.naz013.feature.reminder.build.bi.BiFactory
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.threeten.bp.LocalDateTime
import org.threeten.bp.LocalTime

class ByWeekdaysDecomposerTest {
  private val dateTimeManager = mockk<DateTimeManager> {
    every { utcToLocal(any()) } answers { firstArg() }
  }
  private val intervalItem = mockk<RepeatIntervalBuilderItem>()
  private val biFactory = mockk<BiFactory> {
    coEvery { createWithValue(BiType.TIME, any<LocalTime>(), TimeBuilderItem::class.java) } returns null
    coEvery { createWithValue(BiType.DAYS_OF_WEEK, any<List<Int>>(), DaysOfWeekBuilderItem::class.java) } returns null
    coEvery {
      createWithValue(BiType.REPEAT_INTERVAL, any<Long>(), RepeatIntervalBuilderItem::class.java)
    } returns intervalItem
  }
  private val decomposer = ByWeekdaysDecomposer(dateTimeManager, biFactory)

  @Test
  fun `adds the interval item for a rule that skips weeks`() = runBlocking {
    val items = decomposer(reminder(repeatInterval = 2))

    assertTrue(intervalItem in items)
    coVerify { biFactory.createWithValue(BiType.REPEAT_INTERVAL, 2L, RepeatIntervalBuilderItem::class.java) }
  }

  @Test
  fun `adds no interval item for a weekly rule`() = runBlocking {
    val items = decomposer(reminder(repeatInterval = 1))

    assertTrue(intervalItem !in items)
  }

  private fun reminder(repeatInterval: Long) =
    ReminderV2(
      recurrence = RecurrenceRule.Weekly(weekdays = listOf(0, 1, 0, 0, 0, 0, 0), repeatInterval = repeatInterval),
      schedule = ReminderSchedule(
        startDateTime = LocalDateTime.of(2026, 1, 5, 9, 0),
        eventDateTime = LocalDateTime.of(2026, 1, 5, 9, 0),
      ),
    )
}
