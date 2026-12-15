package com.github.naz013.feature.agenda.smartlist

import com.github.naz013.domain.Tag
import com.github.naz013.domain.reminder.v2.GroupV2
import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.smartlist.SmartListCriteria
import com.github.naz013.domain.smartlist.SmartListDateWindow
import com.github.naz013.domain.smartlist.SmartListSortMode
import com.github.naz013.domain.smartlist.TagMatchMode
import com.github.naz013.logic.reminder.smartlist.CanCreateSmartListUseCase
import com.github.naz013.logic.reminder.smartlist.DeleteSmartListUseCase
import com.github.naz013.logic.reminder.smartlist.ReorderSmartListsUseCase
import com.github.naz013.logic.reminder.smartlist.SaveSmartListUseCase
import com.github.naz013.repository.GroupV2Repository
import com.github.naz013.repository.SmartListRepository
import com.github.naz013.repository.TagRepository
import com.github.naz013.testing.BaseTest
import com.github.naz013.testing.mockDispatcherProvider
import com.github.naz013.ui.common.preferences.AppPreferences
import io.mockk.CapturingSlot
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SmartListEditViewModelTest : BaseTest() {

  private val smartListRepository = mockk<SmartListRepository>()
  private val groupV2Repository = mockk<GroupV2Repository>()
  private val tagRepository = mockk<TagRepository>()
  private val saveSmartListUseCase = mockk<SaveSmartListUseCase>()
  private val deleteSmartListUseCase = mockk<DeleteSmartListUseCase>()
  private val reorderSmartListsUseCase = mockk<ReorderSmartListsUseCase>()
  private val appPreferences = mockk<AppPreferences>()
  private val canCreateSmartListUseCase = mockk<CanCreateSmartListUseCase>()

  @Before
  override fun setUp() {
    super.setUp()
    every { appPreferences.hapticsEnabled } returns true
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.Allowed
    coEvery { groupV2Repository.getAll() } returns emptyList<GroupV2>()
    coEvery { tagRepository.getAll() } returns emptyList<Tag>()
    coEvery { smartListRepository.getAll() } returns emptyList()
    coEvery { smartListRepository.getById(any()) } returns null
    coEvery { saveSmartListUseCase(any()) } answers { firstArg() }
    coEvery { deleteSmartListUseCase(any()) } just runs
    coEvery { reorderSmartListsUseCase(any(), any()) } returns emptyList()
  }

  private fun createViewModel(id: String? = null): SmartListEditViewModel =
    SmartListEditViewModel(
      id = id,
      dispatcherProvider = mockDispatcherProvider(),
      smartListRepository = smartListRepository,
      groupV2Repository = groupV2Repository,
      tagRepository = tagRepository,
      saveSmartListUseCase = saveSmartListUseCase,
      deleteSmartListUseCase = deleteSmartListUseCase,
      reorderSmartListsUseCase = reorderSmartListsUseCase,
      appPreferences = appPreferences,
      canCreateSmartListUseCase = canCreateSmartListUseCase,
    )

  private fun captureSavedSmartList(): CapturingSlot<SmartList> {
    val saved = slot<SmartList>()
    coEvery { saveSmartListUseCase(capture(saved)) } answers { firstArg() }
    return saved
  }

  @Test
  fun `onSaveClick with a blank name sets the name error`() = runTest {
    val viewModel = createViewModel()
    viewModel.onNameChanged("   ")

    viewModel.onSaveClick()

    assertTrue(viewModel.state.value.nameError)
  }

  @Test
  fun `onSaveClick with a blank name does not save the smart list`() = runTest {
    val viewModel = createViewModel()
    viewModel.onNameChanged("")

    viewModel.onSaveClick()

    coVerify(exactly = 0) { saveSmartListUseCase(any()) }
    assertNull(viewModel.navigationEvent.value)
  }

  @Test
  fun `onNameChanged clears the name error after a failed save`() = runTest {
    val viewModel = createViewModel()
    viewModel.onSaveClick()

    viewModel.onNameChanged("Work")

    assertFalse(viewModel.state.value.nameError)
  }

  @Test
  fun `new smart list gets sort order zero when no lists exist`() = runTest {
    val saved = captureSavedSmartList()
    val viewModel = createViewModel()
    viewModel.onNameChanged("Work")

    viewModel.onSaveClick()

    assertEquals(0, saved.captured.sortOrder)
  }

  @Test
  fun `new smart list gets sort order one above the highest existing sort order`() = runTest {
    coEvery { smartListRepository.getAll() } returns listOf(
      SmartList(id = "a", sortOrder = 0),
      SmartList(id = "b", sortOrder = 5),
      SmartList(id = "c", sortOrder = 2),
    )
    val saved = captureSavedSmartList()
    val viewModel = createViewModel()
    viewModel.onNameChanged("Work")

    viewModel.onSaveClick()

    assertEquals(6, saved.captured.sortOrder)
  }

  @Test
  fun `editing an existing smart list keeps its sort order and version`() = runTest {
    val existing = SmartList(id = "1", name = "Work", sortOrder = 4, version = 7L)
    coEvery { smartListRepository.getById("1") } returns existing
    val saved = captureSavedSmartList()
    val viewModel = createViewModel(id = "1")

    viewModel.onSaveClick()

    assertEquals("1", saved.captured.id)
    assertEquals(4, saved.captured.sortOrder)
    assertEquals(7L, saved.captured.version)
  }

  @Test
  fun `loading an existing smart list populates the edit state from it`() = runTest {
    val existing = SmartList(
      id = "1",
      name = "Work",
      pinned = true,
      sortMode = SmartListSortMode.PRIORITY,
      criteria = SmartListCriteria(
        tagIds = listOf("t1"),
        tagMatchMode = TagMatchMode.ALL,
        snoozedAtLeast = 3,
      ),
    )
    coEvery { smartListRepository.getById("1") } returns existing

    val viewModel = createViewModel(id = "1")

    assertEquals("Work", viewModel.state.value.name)
    assertTrue(viewModel.state.value.pinned)
    assertEquals(SmartListSortMode.PRIORITY, viewModel.state.value.sortMode)
    assertEquals(setOf("t1"), viewModel.state.value.selectedTagIds)
    assertEquals("3", viewModel.state.value.snoozedAtLeast)
    assertTrue(viewModel.state.value.canDelete)
  }

  @Test
  fun `selecting a min priority above the max moves the max up to match`() = runTest {
    val viewModel = createViewModel()
    viewModel.onMaxPrioritySelected(ReminderPriority.LOW)

    viewModel.onMinPrioritySelected(ReminderPriority.HIGHEST)

    assertEquals(ReminderPriority.HIGHEST, viewModel.state.value.minPriority)
    assertEquals(ReminderPriority.HIGHEST, viewModel.state.value.maxPriority)
  }

  @Test
  fun `selecting a max priority below the min moves the min down to match`() = runTest {
    val viewModel = createViewModel()
    viewModel.onMinPrioritySelected(ReminderPriority.HIGH)

    viewModel.onMaxPrioritySelected(ReminderPriority.LOW)

    assertEquals(ReminderPriority.LOW, viewModel.state.value.maxPriority)
    assertEquals(ReminderPriority.LOW, viewModel.state.value.minPriority)
  }

  @Test
  fun `selecting a min priority within the max keeps the max unchanged`() = runTest {
    val viewModel = createViewModel()
    viewModel.onMaxPrioritySelected(ReminderPriority.HIGHEST)

    viewModel.onMinPrioritySelected(ReminderPriority.NORMAL)

    assertEquals(ReminderPriority.NORMAL, viewModel.state.value.minPriority)
    assertEquals(ReminderPriority.HIGHEST, viewModel.state.value.maxPriority)
  }

  @Test
  fun `snoozedAtLeast keeps only digits and caps the input at three digits`() = runTest {
    val viewModel = createViewModel()

    viewModel.onSnoozedAtLeastChanged("a1b2c3d4")

    assertEquals("123", viewModel.state.value.snoozedAtLeast)
  }

  @Test
  fun `snoozedAtLeast is saved as a parsed number when digits are entered`() = runTest {
    val saved = captureSavedSmartList()
    val viewModel = createViewModel()
    viewModel.onNameChanged("Work")
    viewModel.onSnoozedAtLeastChanged("12")

    viewModel.onSaveClick()

    assertEquals(12, saved.captured.criteria.snoozedAtLeast)
  }

  @Test
  fun `snoozedAtLeast is saved as null when the field is blank`() = runTest {
    val saved = captureSavedSmartList()
    val viewModel = createViewModel()
    viewModel.onNameChanged("Work")
    viewModel.onSnoozedAtLeastChanged("")

    viewModel.onSaveClick()

    assertNull(saved.captured.criteria.snoozedAtLeast)
  }

  @Test
  fun `snoozedAtLeast is saved as null when the value is zero`() = runTest {
    val saved = captureSavedSmartList()
    val viewModel = createViewModel()
    viewModel.onNameChanged("Work")
    viewModel.onSnoozedAtLeastChanged("0")

    viewModel.onSaveClick()

    assertNull(saved.captured.criteria.snoozedAtLeast)
  }

  @Test
  fun `onDeleteClick only shows the confirmation without deleting`() = runTest {
    val viewModel = createViewModel(id = "1")

    viewModel.onDeleteClick()

    assertTrue(viewModel.state.value.isDeleteConfirmationVisible)
    coVerify(exactly = 0) { deleteSmartListUseCase(any()) }
    assertNull(viewModel.navigationEvent.value)
  }

  @Test
  fun `onDeleteDismissed hides the confirmation without deleting or navigating`() = runTest {
    val viewModel = createViewModel(id = "1")
    viewModel.onDeleteClick()

    viewModel.onDeleteDismissed()

    assertFalse(viewModel.state.value.isDeleteConfirmationVisible)
    coVerify(exactly = 0) { deleteSmartListUseCase(any()) }
    assertNull(viewModel.navigationEvent.value)
  }

  @Test
  fun `onDeleteConfirmed deletes the smart list and emits Deleted with its id`() = runTest {
    val viewModel = createViewModel(id = "1")
    viewModel.onDeleteClick()

    viewModel.onDeleteConfirmed()

    coVerify(exactly = 1) { deleteSmartListUseCase("1") }
    assertFalse(viewModel.state.value.isDeleteConfirmationVisible)
    assertEquals(
      SmartListEditViewModel.NavigationEvent.Deleted("1"),
      viewModel.navigationEvent.value?.peekContent(),
    )
  }

  @Test
  fun `onDeleteConfirmed does nothing for a smart list that was never saved`() = runTest {
    val viewModel = createViewModel(id = null)

    viewModel.onDeleteConfirmed()

    coVerify(exactly = 0) { deleteSmartListUseCase(any()) }
    assertNull(viewModel.navigationEvent.value)
  }

  @Test
  fun `criteria selections are persisted in the saved smart list`() = runTest {
    coEvery { groupV2Repository.getAll() } returns listOf(GroupV2(uuId = "g1", title = "Home"))
    coEvery { tagRepository.getAll() } returns listOf(Tag(id = "t1", name = "Urgent", color = 0))
    val saved = captureSavedSmartList()
    val viewModel = createViewModel()
    viewModel.onNameChanged("Errands")
    viewModel.onGroupToggled("g1")
    viewModel.onTagToggled("t1")
    viewModel.onTagMatchModeSelected(TagMatchMode.ALL)
    viewModel.onHasLocationSelected(true)
    viewModel.onHasChecklistSelected(false)
    viewModel.onDateWindowSelected(SmartListDateWindow.NEXT_7_DAYS)
    viewModel.onSortModeSelected(SmartListSortMode.NAME)
    viewModel.onPinnedChanged(true)

    viewModel.onSaveClick()

    assertEquals("Errands", saved.captured.name)
    assertTrue(saved.captured.pinned)
    assertEquals(SmartListSortMode.NAME, saved.captured.sortMode)
    assertEquals(listOf("g1"), saved.captured.criteria.groupIds)
    assertEquals(listOf("t1"), saved.captured.criteria.tagIds)
    assertEquals(TagMatchMode.ALL, saved.captured.criteria.tagMatchMode)
    assertEquals(true, saved.captured.criteria.hasLocation)
    assertEquals(false, saved.captured.criteria.hasChecklist)
    assertEquals(SmartListDateWindow.NEXT_7_DAYS, saved.captured.criteria.dateWindow)
  }

  @Test
  fun `toggling a tag twice removes it from the saved criteria`() = runTest {
    val saved = captureSavedSmartList()
    val viewModel = createViewModel()
    viewModel.onNameChanged("Errands")
    viewModel.onTagToggled("t1")
    viewModel.onTagToggled("t1")

    viewModel.onSaveClick()

    assertTrue(saved.captured.criteria.tagIds.isEmpty())
  }

  @Test
  fun `priority selections are persisted in the saved smart list criteria`() = runTest {
    val saved = captureSavedSmartList()
    val viewModel = createViewModel()
    viewModel.onNameChanged("Urgent")
    viewModel.onMaxPrioritySelected(ReminderPriority.HIGH)
    viewModel.onMinPrioritySelected(ReminderPriority.LOW)

    viewModel.onSaveClick()

    assertEquals(ReminderPriority.LOW, saved.captured.criteria.minPriority)
    assertEquals(ReminderPriority.HIGH, saved.captured.criteria.maxPriority)
  }

  @Test
  fun `onMoveUp reorders the smart list upward`() = runTest {
    val viewModel = createViewModel(id = "2")

    viewModel.onMoveUp()

    coVerify(exactly = 1) { reorderSmartListsUseCase("2", ReorderSmartListsUseCase.Direction.UP) }
  }

  @Test
  fun `onMoveDown reorders the smart list downward`() = runTest {
    val viewModel = createViewModel(id = "2")

    viewModel.onMoveDown()

    coVerify(exactly = 1) { reorderSmartListsUseCase("2", ReorderSmartListsUseCase.Direction.DOWN) }
  }

  @Test
  fun `moving a smart list that was never saved does nothing`() = runTest {
    val viewModel = createViewModel(id = null)

    viewModel.onMoveUp()
    viewModel.onMoveDown()

    coVerify(exactly = 0) { reorderSmartListsUseCase(any(), any()) }
  }

  @Test
  fun `first list in its group cannot move up but can move down`() = runTest {
    val first = SmartList(id = "a", sortOrder = 0)
    stubPersistedLists(first, SmartList(id = "b", sortOrder = 1))

    val viewModel = createViewModel(id = "a")

    assertFalse(viewModel.state.value.canMoveUp)
    assertTrue(viewModel.state.value.canMoveDown)
  }

  @Test
  fun `last list in its group can move up but cannot move down`() = runTest {
    val last = SmartList(id = "b", sortOrder = 1)
    stubPersistedLists(SmartList(id = "a", sortOrder = 0), last)

    val viewModel = createViewModel(id = "b")

    assertTrue(viewModel.state.value.canMoveUp)
    assertFalse(viewModel.state.value.canMoveDown)
  }

  @Test
  fun `move flags ignore lists from the other pinned group`() = runTest {
    val pinned = SmartList(id = "p", sortOrder = 0, pinned = true)
    val free = SmartList(id = "f", sortOrder = 1)
    stubPersistedLists(pinned, free)

    val viewModel = createViewModel(id = "f")

    assertFalse(viewModel.state.value.canMoveUp)
    assertFalse(viewModel.state.value.canMoveDown)
  }

  @Test
  fun `move flags are recomputed from the persisted order after a move`() = runTest {
    val a = SmartList(id = "a", sortOrder = 0)
    val b = SmartList(id = "b", sortOrder = 1)
    stubPersistedLists(a, b)
    val viewModel = createViewModel(id = "b")
    assertTrue(viewModel.state.value.canMoveUp)

    val movedB = b.copy(sortOrder = 0, version = 1L)
    coEvery { smartListRepository.getAll() } returns listOf(a.copy(sortOrder = 1), movedB)
    coEvery { smartListRepository.getById("b") } returns movedB
    viewModel.onMoveUp()

    assertFalse(viewModel.state.value.canMoveUp)
    assertTrue(viewModel.state.value.canMoveDown)
  }

  @Test
  fun `saving after a move keeps the persisted sort order and version`() = runTest {
    val a = SmartList(id = "a", sortOrder = 0)
    val b = SmartList(id = "b", name = "Work", sortOrder = 1, version = 3L)
    stubPersistedLists(a, b)
    val saved = captureSavedSmartList()
    val viewModel = createViewModel(id = "b")
    coEvery { smartListRepository.getById("b") } returns b.copy(sortOrder = 0, version = 4L)
    viewModel.onMoveUp()

    viewModel.onSaveClick()

    assertEquals(0, saved.captured.sortOrder)
    assertEquals(4L, saved.captured.version)
  }

  @Test
  fun `unsaved form edits are kept when a move reloads the smart list`() = runTest {
    val a = SmartList(id = "a", sortOrder = 0)
    val b = SmartList(id = "b", name = "Work", sortOrder = 1)
    stubPersistedLists(a, b)
    val viewModel = createViewModel(id = "b")
    viewModel.onNameChanged("Errands")
    viewModel.onSortModeSelected(SmartListSortMode.NAME)
    coEvery { smartListRepository.getById("b") } returns b.copy(sortOrder = 0, version = 1L)

    viewModel.onMoveUp()

    assertEquals("Errands", viewModel.state.value.name)
    assertEquals(SmartListSortMode.NAME, viewModel.state.value.sortMode)
  }

  @Test
  fun `saving a new smart list at the free limit does not save it`() = runTest {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.LimitReached
    val viewModel = createViewModel(id = null)
    viewModel.onNameChanged("Work")

    viewModel.onSaveClick()

    coVerify(exactly = 0) { saveSmartListUseCase(any()) }
  }

  @Test
  fun `saving a new smart list at the free limit opens the Pro screen`() = runTest {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.LimitReached
    val viewModel = createViewModel(id = null)
    viewModel.onNameChanged("Work")

    viewModel.onSaveClick()

    assertEquals(
      SmartListEditViewModel.NavigationEvent.OpenProVersion,
      viewModel.navigationEvent.value?.peekContent(),
    )
  }

  @Test
  fun `saving a new smart list at the free limit leaves the form state unchanged`() = runTest {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.LimitReached
    val viewModel = createViewModel(id = null)
    viewModel.onNameChanged("Work")
    viewModel.onSnoozedAtLeastChanged("5")
    val stateBefore = viewModel.state.value

    viewModel.onSaveClick()

    assertEquals(stateBefore, viewModel.state.value)
  }

  @Test
  fun `saving a new smart list under the free limit saves it and goes back`() = runTest {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.Allowed
    val saved = captureSavedSmartList()
    val viewModel = createViewModel(id = null)
    viewModel.onNameChanged("Work")

    viewModel.onSaveClick()

    assertEquals("Work", saved.captured.name)
    assertEquals(
      SmartListEditViewModel.NavigationEvent.Back,
      viewModel.navigationEvent.value?.peekContent(),
    )
  }

  @Test
  fun `saving an existing smart list at the free limit still saves it`() = runTest {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.LimitReached
    coEvery { smartListRepository.getById("1") } returns SmartList(id = "1", name = "Work", version = 2L)
    val saved = captureSavedSmartList()
    val viewModel = createViewModel(id = "1")
    viewModel.onNameChanged("Work edited")

    viewModel.onSaveClick()

    assertEquals("1", saved.captured.id)
    assertEquals(
      SmartListEditViewModel.NavigationEvent.Back,
      viewModel.navigationEvent.value?.peekContent(),
    )
  }

  @Test
  fun `saving an existing smart list at the free limit never opens the Pro screen`() = runTest {
    coEvery { canCreateSmartListUseCase() } returns CanCreateSmartListUseCase.Result.LimitReached
    coEvery { smartListRepository.getById("1") } returns SmartList(id = "1", name = "Work")
    val viewModel = createViewModel(id = "1")

    viewModel.onSaveClick()

    assertFalse(viewModel.navigationEvent.value?.peekContent() == SmartListEditViewModel.NavigationEvent.OpenProVersion)
  }

  private fun stubPersistedLists(vararg lists: SmartList) {
    coEvery { smartListRepository.getAll() } returns lists.toList()
    lists.forEach { list ->
      coEvery { smartListRepository.getById(list.id) } returns list
    }
  }
}
