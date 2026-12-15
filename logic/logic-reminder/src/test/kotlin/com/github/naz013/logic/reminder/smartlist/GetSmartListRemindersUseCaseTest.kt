package com.github.naz013.logic.reminder.smartlist

import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.TagAssignment
import com.github.naz013.domain.TaggedItemType
import com.github.naz013.domain.reminder.v2.GroupV2
import com.github.naz013.domain.reminder.v2.NotificationSettings
import com.github.naz013.domain.reminder.v2.NotificationSettingsOverride
import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.smartlist.SmartListCriteria
import com.github.naz013.domain.smartlist.SmartListDateWindow
import com.github.naz013.domain.smartlist.SmartListSortMode
import com.github.naz013.domain.smartlist.TagMatchMode
import com.github.naz013.repository.GroupV2Repository
import com.github.naz013.repository.ReminderSettingsRepository
import com.github.naz013.repository.ReminderV2Repository
import com.github.naz013.repository.SmartListRepository
import com.github.naz013.repository.TagAssignmentRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDateTime
import java.util.UUID

class GetSmartListRemindersUseCaseTest {

  private val reminderV2Repository = mockk<ReminderV2Repository>()
  private val groupV2Repository = mockk<GroupV2Repository>()
  private val tagAssignmentRepository = mockk<TagAssignmentRepository>()
  private val reminderSettingsRepository = mockk<ReminderSettingsRepository>()
  private val smartListRepository = mockk<SmartListRepository>()
  private val dateTimeManager = mockk<DateTimeManager>()

  private val useCase = GetSmartListRemindersUseCase(
    reminderV2Repository,
    groupV2Repository,
    tagAssignmentRepository,
    reminderSettingsRepository,
    smartListRepository,
    dateTimeManager
  )

  private val now = LocalDateTime.of(2026, 8, 2, 12, 0)

  @Before
  fun setUp() {
    every { reminderSettingsRepository.getNotificationDefaults() } returns NotificationSettings()
    every { dateTimeManager.utcToLocal(any()) } answers { firstArg() }
    coEvery { reminderV2Repository.getAll(active = true, removed = false) } returns emptyList()
    coEvery { groupV2Repository.getAll() } returns emptyList()
    coEvery { tagAssignmentRepository.getAll() } returns emptyList()
  }

  private fun reminder(
    uuId: String = UUID.randomUUID().toString(),
    summary: String = "reminder",
    eventDateTime: LocalDateTime? = now,
    groupId: String? = null,
    notification: NotificationSettingsOverride = NotificationSettingsOverride()
  ) = ReminderV2(
    uuId = uuId,
    summary = summary,
    groupId = groupId,
    schedule = ReminderSchedule(startDateTime = now, eventDateTime = eventDateTime),
    notification = notification
  )

  private fun smartList(
    id: String = "list",
    criteria: SmartListCriteria = SmartListCriteria(),
    sortMode: SmartListSortMode = SmartListSortMode.DATE
  ) = SmartList(id = id, criteria = criteria, sortMode = sortMode)

  private fun givenActiveReminders(vararg reminders: ReminderV2) {
    coEvery { reminderV2Repository.getAll(active = true, removed = false) } returns reminders.toList()
  }

  private fun priority(value: ReminderPriority) = NotificationSettingsOverride(priority = value)

  private fun tagged(reminderId: String, tagId: String) =
    TagAssignment(tagId = tagId, itemId = reminderId, itemType = TaggedItemType.REMINDER)

  @Test
  fun `loads only active and not removed reminders from the repository`() = runTest {
    givenActiveReminders(reminder(uuId = "active"))

    val result = useCase(smartList(), now)

    coVerify(exactly = 1) { reminderV2Repository.getAll(active = true, removed = false) }
    coVerify(exactly = 0) { reminderV2Repository.getAll() }
    assertEquals(listOf("active"), result.reminders.map { it.uuId })
  }

  @Test
  fun `group priority override beats the default priority`() = runTest {
    every { reminderSettingsRepository.getNotificationDefaults() } returns
      NotificationSettings(priority = ReminderPriority.NORMAL)
    coEvery { groupV2Repository.getAll() } returns
      listOf(GroupV2(uuId = "g1", notification = priority(ReminderPriority.HIGH)))
    givenActiveReminders(
      reminder(uuId = "in-group", groupId = "g1"),
      reminder(uuId = "no-group")
    )

    val result = useCase(
      smartList(criteria = SmartListCriteria(minPriority = ReminderPriority.HIGH)),
      now
    )

    assertEquals(listOf("in-group"), result.reminders.map { it.uuId })
  }

  @Test
  fun `reminder priority override beats group priority in both directions`() = runTest {
    coEvery { groupV2Repository.getAll() } returns listOf(
      GroupV2(uuId = "low-group", notification = priority(ReminderPriority.LOW)),
      GroupV2(uuId = "high-group", notification = priority(ReminderPriority.HIGHEST))
    )
    givenActiveReminders(
      reminder(uuId = "raised", groupId = "low-group", notification = priority(ReminderPriority.HIGHEST)),
      reminder(uuId = "lowered", groupId = "high-group", notification = priority(ReminderPriority.LOW))
    )

    val result = useCase(
      smartList(criteria = SmartListCriteria(minPriority = ReminderPriority.HIGHEST)),
      now
    )

    assertEquals(listOf("raised"), result.reminders.map { it.uuId })
  }

  @Test
  fun `tag filter matches reminders through their own uuid`() = runTest {
    coEvery { tagAssignmentRepository.getAll() } returns listOf(tagged("r1", "work"))
    givenActiveReminders(reminder(uuId = "r1"), reminder(uuId = "r2"))

    val result = useCase(
      smartList(criteria = SmartListCriteria(tagIds = listOf("work"))),
      now
    )

    assertEquals(listOf("r1"), result.reminders.map { it.uuId })
  }

  @Test
  fun `tag assignments that are not for reminders are ignored`() = runTest {
    coEvery { tagAssignmentRepository.getAll() } returns listOf(
      TagAssignment(tagId = "home", itemId = "r1", itemType = TaggedItemType.NOTE)
    )
    givenActiveReminders(reminder(uuId = "r1"))

    val result = useCase(
      smartList(criteria = SmartListCriteria(tagIds = listOf("home"))),
      now
    )

    assertTrue(result.reminders.isEmpty())
    assertEquals(0, result.count)
  }

  @Test
  fun `tag ANY match returns reminders that carry at least one listed tag`() = runTest {
    coEvery { tagAssignmentRepository.getAll() } returns listOf(
      tagged("r1", "work"),
      tagged("r1", "home"),
      tagged("r2", "work"),
      tagged("r3", "errands")
    )
    givenActiveReminders(reminder(uuId = "r1"), reminder(uuId = "r2"), reminder(uuId = "r3"))

    val result = useCase(
      smartList(
        criteria = SmartListCriteria(tagIds = listOf("work", "home"), tagMatchMode = TagMatchMode.ANY)
      ),
      now
    )

    assertEquals(listOf("r1", "r2"), result.reminders.map { it.uuId }.sorted())
  }

  @Test
  fun `tag ALL match returns only reminders that carry every listed tag`() = runTest {
    coEvery { tagAssignmentRepository.getAll() } returns listOf(
      tagged("r1", "work"),
      tagged("r1", "home"),
      tagged("r2", "work")
    )
    givenActiveReminders(reminder(uuId = "r1"), reminder(uuId = "r2"))

    val result = useCase(
      smartList(
        criteria = SmartListCriteria(tagIds = listOf("work", "home"), tagMatchMode = TagMatchMode.ALL)
      ),
      now
    )

    assertEquals(listOf("r1"), result.reminders.map { it.uuId })
  }

  @Test
  fun `sorts matched reminders by name case-insensitively`() = runTest {
    givenActiveReminders(
      reminder(uuId = "c", summary = "charlie"),
      reminder(uuId = "a", summary = "Alpha"),
      reminder(uuId = "b", summary = "bravo")
    )

    val result = useCase(smartList(sortMode = SmartListSortMode.NAME), now)

    assertEquals(listOf("a", "b", "c"), result.reminders.map { it.uuId })
  }

  @Test
  fun `sorts by resolved priority with the highest priority first`() = runTest {
    coEvery { groupV2Repository.getAll() } returns
      listOf(GroupV2(uuId = "g1", notification = priority(ReminderPriority.HIGH)))
    givenActiveReminders(
      reminder(uuId = "normal"),
      reminder(uuId = "group-high", groupId = "g1"),
      reminder(uuId = "override-highest", notification = priority(ReminderPriority.HIGHEST))
    )

    val result = useCase(smartList(sortMode = SmartListSortMode.PRIORITY), now)

    assertEquals(listOf("override-highest", "group-high", "normal"), result.reminders.map { it.uuId })
  }

  @Test
  fun `count equals the number of matched reminders`() = runTest {
    givenActiveReminders(
      reminder(uuId = "m1", eventDateTime = now),
      reminder(uuId = "m2", eventDateTime = now.plusDays(1)),
      reminder(uuId = "m3", eventDateTime = null)
    )

    val result = useCase(
      smartList(criteria = SmartListCriteria(dateWindow = SmartListDateWindow.ANY)),
      now
    )

    assertEquals(3, result.count)
    assertEquals(result.reminders.size, result.count)
  }

  @Test
  fun `count reflects only reminders that match the criteria`() = runTest {
    givenActiveReminders(
      reminder(uuId = "overdue", eventDateTime = now.minusHours(1)),
      reminder(uuId = "later", eventDateTime = now.plusDays(3))
    )

    val result = useCase(
      smartList(criteria = SmartListCriteria(dateWindow = SmartListDateWindow.OVERDUE)),
      now
    )

    assertEquals(1, result.count)
    assertEquals(listOf("overdue"), result.reminders.map { it.uuId })
  }

  @Test
  fun `counts loads the repositories once for several smart lists`() = runTest {
    coEvery { tagAssignmentRepository.getAll() } returns listOf(tagged("r1", "work"))
    coEvery { groupV2Repository.getAll() } returns emptyList()
    givenActiveReminders(
      reminder(uuId = "r1", eventDateTime = now.minusHours(1)),
      reminder(uuId = "r2", eventDateTime = now.plusDays(1)),
      reminder(uuId = "r3", eventDateTime = null)
    )
    val lists = listOf(
      smartList(id = "all"),
      smartList(id = "work", criteria = SmartListCriteria(tagIds = listOf("work"))),
      smartList(id = "overdue", criteria = SmartListCriteria(dateWindow = SmartListDateWindow.OVERDUE))
    )

    val counts = useCase.counts(lists, now)

    assertEquals(mapOf("all" to 3, "work" to 1, "overdue" to 1), counts)
    coVerify(exactly = 1) { reminderV2Repository.getAll(active = true, removed = false) }
    coVerify(exactly = 1) { groupV2Repository.getAll() }
    coVerify(exactly = 1) { tagAssignmentRepository.getAll() }
    verify(exactly = 1) { reminderSettingsRepository.getNotificationDefaults() }
  }

  @Test
  fun `counts returns an empty map without loading anything when there are no lists`() = runTest {
    val counts = useCase.counts(emptyList(), now)

    assertTrue(counts.isEmpty())
    coVerify(exactly = 0) { reminderV2Repository.getAll(active = true, removed = false) }
  }

  @Test
  fun `overdue window uses the local event time when the device is not on UTC`() = runTest {
    every { dateTimeManager.utcToLocal(any()) } answers { firstArg<LocalDateTime>().plusHours(5) }
    givenActiveReminders(
      reminder(uuId = "a", eventDateTime = LocalDateTime.of(2026, 8, 2, 6, 0)),
      reminder(uuId = "b", eventDateTime = LocalDateTime.of(2026, 8, 2, 8, 0)),
      reminder(uuId = "c", eventDateTime = LocalDateTime.of(2026, 8, 1, 22, 0)),
      reminder(uuId = "d", eventDateTime = LocalDateTime.of(2026, 8, 2, 20, 0))
    )

    val result = useCase(
      smartList(criteria = SmartListCriteria(dateWindow = SmartListDateWindow.OVERDUE)),
      now
    )

    assertEquals(listOf("a", "c"), result.reminders.map { it.uuId }.sorted())
  }

  @Test
  fun `today window uses the local event date when the device is not on UTC`() = runTest {
    every { dateTimeManager.utcToLocal(any()) } answers { firstArg<LocalDateTime>().plusHours(5) }
    givenActiveReminders(
      reminder(uuId = "a", eventDateTime = LocalDateTime.of(2026, 8, 2, 6, 0)),
      reminder(uuId = "b", eventDateTime = LocalDateTime.of(2026, 8, 2, 8, 0)),
      reminder(uuId = "c", eventDateTime = LocalDateTime.of(2026, 8, 1, 22, 0)),
      reminder(uuId = "d", eventDateTime = LocalDateTime.of(2026, 8, 2, 20, 0))
    )

    val result = useCase(
      smartList(criteria = SmartListCriteria(dateWindow = SmartListDateWindow.TODAY)),
      now
    )

    assertEquals(listOf("a", "b", "c"), result.reminders.map { it.uuId }.sorted())
  }

  @Test
  fun `returned reminders keep their original UTC event date time`() = runTest {
    val utcEvent = LocalDateTime.of(2026, 8, 2, 6, 0)
    every { dateTimeManager.utcToLocal(any()) } answers { firstArg<LocalDateTime>().plusHours(5) }
    givenActiveReminders(reminder(uuId = "a", eventDateTime = utcEvent))

    val result = useCase(smartList(), now)

    assertEquals(utcEvent, result.reminders.single().schedule.eventDateTime)
  }

  @Test
  fun `loads the smart list by id and returns its matches`() = runTest {
    coEvery { smartListRepository.getById("list") } returns smartList(id = "list")
    givenActiveReminders(reminder(uuId = "r1"))

    val result = useCase("list", now)

    assertEquals(listOf("r1"), result?.reminders?.map { it.uuId })
    assertEquals(1, result?.count)
  }

  @Test
  fun `returns null and loads no reminders when the smart list id is unknown`() = runTest {
    coEvery { smartListRepository.getById("missing") } returns null

    val result = useCase("missing", now)

    assertNull(result)
    coVerify(exactly = 0) { reminderV2Repository.getAll(active = true, removed = false) }
  }
}
