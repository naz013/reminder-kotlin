package com.elementary.tasks.e2e

import android.os.Build
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.elementary.tasks.navigation.BottomNavActivity
import com.github.naz013.domain.Tag
import com.github.naz013.domain.TaggedItemType
import com.github.naz013.domain.reminder.v2.NotificationSettingsOverride
import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.smartlist.SmartListCriteria
import com.github.naz013.domain.smartlist.SmartListDateWindow
import com.github.naz013.domain.smartlist.SmartListSortMode
import com.github.naz013.domain.smartlist.TagMatchMode
import com.github.naz013.domain.sync.SyncState
import com.github.naz013.feature.agenda.smartlist.smartListDeleteConfirmTestTag
import com.github.naz013.feature.agenda.smartlist.smartListDeleteTestTag
import com.github.naz013.feature.agenda.smartlist.smartListMinPriorityTestTag
import com.github.naz013.feature.agenda.smartlist.smartListNameFieldTestTag
import com.github.naz013.feature.agenda.smartlist.smartListSaveTestTag
import com.github.naz013.feature.agenda.smartlist.smartListTagChipTestTag
import com.github.naz013.files.DataConverter
import com.github.naz013.repository.ReminderV2Repository
import com.github.naz013.repository.SmartListRepository
import com.github.naz013.repository.TagAssignmentRepository
import com.github.naz013.repository.TagRepository
import com.github.naz013.repository.testfixtures.testRepositoryModule
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.compose.smartlist.smartListAddChipTestTag
import com.github.naz013.ui.common.compose.smartlist.smartListChipTestTag
import com.github.naz013.ui.common.compose.smartlist.smartListEditButtonTestTag
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.test.KoinTest
import org.koin.test.inject
import org.threeten.bp.ZoneId
import org.threeten.bp.ZoneOffset
import org.threeten.bp.ZonedDateTime

/**
 * Tier-B suite for user-defined smart lists on Home (chip row + editor). Runs on the pro flavor, so
 * the Free-tier list limit never interferes. Reminders are seeded straight through the repositories
 * (due a couple of minutes from now, so they sit in Home's "today" list rather than the collapsed
 * "earlier" group); only the smart-list create/edit/delete flow itself is driven through the UI.
 */
@RunWith(AndroidJUnit4::class)
class CustomSmartListsE2ETest : KoinTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<BottomNavActivity>()

  @get:Rule
  val notificationPermissionRule: TestRule =
    if (Build.VERSION.SDK_INT >= 33) {
      GrantPermissionRule.grant("android.permission.POST_NOTIFICATIONS")
    } else {
      TestRule { base, _ -> base }
    }

  private val reminderV2Repository: ReminderV2Repository by inject()
  private val smartListRepository: SmartListRepository by inject()
  private val tagRepository: TagRepository by inject()
  private val tagAssignmentRepository: TagAssignmentRepository by inject()
  private val dataConverter: DataConverter by inject()

  private val createdReminderIds = mutableListOf<String>()
  private val createdTagIds = mutableListOf<String>()

  @After
  fun cleanUp() {
    runBlocking {
      smartListRepository.deleteAll()
      createdReminderIds.forEach {
        tagAssignmentRepository.detachAll(it, TaggedItemType.REMINDER)
        reminderV2Repository.delete(it)
      }
      createdTagIds.forEach { tagRepository.delete(it) }
    }
    createdReminderIds.clear()
    createdTagIds.clear()
  }

  private fun r(resId: Int): String = composeRule.activity.getString(resId)

  private fun ensureOnHomeScreen() = composeRule.ensureOnHomeScreen(r(R.string.acc_add), r(R.string.accept))

  private fun seedTag(): Tag {
    val tag = Tag(name = "SmartTag ${UUID.randomUUID()}", color = 0xFF3366CC.toInt())
    runBlocking { tagRepository.save(tag) }
    createdTagIds += tag.id
    return tag
  }

  private fun seedReminder(
    summary: String,
    priority: ReminderPriority,
    tag: Tag?,
  ): ReminderV2 {
    val zone = ZoneId.systemDefault()
    val localNow = ZonedDateTime.now(zone)
    val endOfToday = localNow.toLocalDate().atTime(23, 59).atZone(zone)
    val dueLocal = if (localNow.plusMinutes(2).isAfter(endOfToday)) endOfToday else localNow.plusMinutes(2)
    val due = dueLocal.withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
    val reminder = ReminderV2(
      summary = summary,
      schedule = ReminderSchedule(startDateTime = due, eventDateTime = due),
      notification = NotificationSettingsOverride(priority = priority),
    )
    runBlocking {
      reminderV2Repository.save(reminder)
      tag?.let { tagAssignmentRepository.attach(reminder.uuId, TaggedItemType.REMINDER, it.id) }
    }
    createdReminderIds += reminder.uuId
    return reminder
  }

  private fun waitForTag(tag: String, timeoutMillis: Long = 10_000) {
    composeRule.waitUntil(timeoutMillis) {
      composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
  }

  private fun waitForChipCount(chipTag: String, count: Int) {
    waitForTag(chipTag)
    composeRule.waitUntil(timeoutMillis = 10_000) {
      runCatching { composeRule.onNodeWithTag(chipTag).assertTextContains("($count)", substring = true) }.isSuccess
    }
  }

  private fun waitForText(text: String, present: Boolean = true) {
    composeRule.waitUntil(timeoutMillis = 10_000) {
      composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() == present
    }
  }

  private fun scrollAndClickTag(tag: String) {
    waitForTag(tag)
    clickTag(tag)
  }

  private fun clickTag(tag: String) {
    waitForTag(tag)
    val node = composeRule.onNodeWithTag(tag)
    // Top bar actions and dialog buttons have no scrollable parent, so scrolling is best effort.
    runCatching { node.performScrollTo() }
    node.performClick()
    composeRule.waitForIdle()
  }

  private fun awaitSmartList(predicate: (SmartList) -> Boolean): SmartList {
    composeRule.waitUntil(timeoutMillis = 10_000) {
      runBlocking { smartListRepository.getAll().any(predicate) }
    }
    return runBlocking { smartListRepository.getAll().first(predicate) }
  }

  @Test
  fun createSmartList_byTagAndHighPriority_filtersMatchingReminders() {
    val tag = seedTag()
    val suffix = UUID.randomUUID().toString().take(8)
    val matchHigh = seedReminder("Match high $suffix", ReminderPriority.HIGH, tag)
    val matchHighest = seedReminder("Match highest $suffix", ReminderPriority.HIGHEST, tag)
    val lowPriority = seedReminder("Tagged normal $suffix", ReminderPriority.NORMAL, tag)
    val untagged = seedReminder("Untagged high $suffix", ReminderPriority.HIGH, null)
    val listName = "High tagged $suffix"

    ensureOnHomeScreen()
    waitForText(untagged.summary)

    scrollAndClickTag(smartListAddChipTestTag)
    waitForTag(smartListNameFieldTestTag)
    composeRule.onNodeWithTag(smartListNameFieldTestTag).performTextInput(listName)
    scrollAndClickTag(smartListTagChipTestTag(tag.id))
    scrollAndClickTag(smartListMinPriorityTestTag(ReminderPriority.HIGH))
    composeRule.onNodeWithTag(smartListSaveTestTag).performClick()

    val created = awaitSmartList { it.name == listName }
    assertEquals(listOf(tag.id), created.criteria.tagIds)
    assertEquals(ReminderPriority.HIGH, created.criteria.minPriority)

    ensureOnHomeScreen()
    val chipTag = smartListChipTestTag(created.id)
    waitForChipCount(chipTag, 2)

    composeRule.onNodeWithTag(chipTag).performClick()
    waitForText(lowPriority.summary, present = false)
    waitForText(matchHigh.summary)
    waitForText(matchHighest.summary)
    waitForText(untagged.summary, present = false)
  }

  @Test
  fun editAndDeleteSmartList_updatesHomeListAndRoom() {
    val tag = seedTag()
    val suffix = UUID.randomUUID().toString().take(8)
    val high = seedReminder("Edit high $suffix", ReminderPriority.HIGH, tag)
    val highest = seedReminder("Edit highest $suffix", ReminderPriority.HIGHEST, tag)
    val original = SmartList(
      name = "Before edit $suffix",
      criteria = SmartListCriteria(tagIds = listOf(tag.id), minPriority = ReminderPriority.HIGH),
    )
    runBlocking { smartListRepository.save(original) }

    ensureOnHomeScreen()
    val chipTag = smartListChipTestTag(original.id)
    waitForChipCount(chipTag, 2)

    val newName = "After edit $suffix"
    scrollAndClickTag(smartListEditButtonTestTag(original.id))
    waitForTag(smartListNameFieldTestTag)
    composeRule.onNodeWithTag(smartListNameFieldTestTag).performTextReplacement(newName)
    scrollAndClickTag(smartListMinPriorityTestTag(ReminderPriority.HIGHEST))
    composeRule.onNodeWithTag(smartListSaveTestTag).performClick()

    val edited = awaitSmartList { it.id == original.id && it.name == newName }
    assertEquals(ReminderPriority.HIGHEST, edited.criteria.minPriority)
    assertEquals(listOf(tag.id), edited.criteria.tagIds)

    ensureOnHomeScreen()
    waitForChipCount(chipTag, 1)
    composeRule.onNodeWithTag(chipTag).assertTextContains(newName, substring = true)
    composeRule.onNodeWithTag(chipTag).performClick()
    waitForText(high.summary, present = false)
    waitForText(highest.summary)

    scrollAndClickTag(smartListEditButtonTestTag(original.id))
    scrollAndClickTag(smartListDeleteTestTag)
    scrollAndClickTag(smartListDeleteConfirmTestTag)

    composeRule.waitUntil(timeoutMillis = 10_000) {
      runBlocking { smartListRepository.getById(original.id) == null }
    }
    assertNull(runBlocking { smartListRepository.getById(original.id) })

    ensureOnHomeScreen()
    composeRule.waitUntil(timeoutMillis = 10_000) {
      composeRule.onAllNodesWithTag(chipTag).fetchSemanticsNodes().isEmpty()
    }
    waitForText(high.summary)
  }

  @Test
  fun smartList_backupRoundTrip_preservesFilterCriteria() {
    val smartList = SmartList(
      name = "Backup list ${UUID.randomUUID()}",
      icon = "3",
      color = 5,
      sortOrder = 2,
      pinned = true,
      sortMode = SmartListSortMode.PRIORITY,
      criteria = SmartListCriteria(
        groupIds = listOf("group-a", "group-b"),
        tagIds = listOf("tag-a", "tag-b"),
        tagMatchMode = TagMatchMode.ALL,
        minPriority = ReminderPriority.LOW,
        maxPriority = ReminderPriority.HIGHEST,
        dateWindow = SmartListDateWindow.NEXT_7_DAYS,
        hasLocation = true,
        hasChecklist = false,
        snoozedAtLeast = 3,
      ),
      version = 4L,
      syncState = SyncState.Synced,
    )

    val restored = runBlocking {
      val stream = dataConverter.toInputStream(smartList)
      dataConverter.toData(stream) as SmartList
    }

    assertNotNull(restored)
    assertEquals(smartList, restored)
  }

  companion object {
    @JvmStatic
    @BeforeClass
    fun setUpClass() {
      val context = InstrumentationRegistry.getInstrumentation().targetContext
      loadKoinModules(testRepositoryModule(context))
      skipFirstRunSetup()
    }
  }
}
