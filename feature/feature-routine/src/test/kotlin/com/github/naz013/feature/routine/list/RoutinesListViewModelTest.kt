package com.github.naz013.feature.routine.list

import androidx.compose.ui.graphics.Color
import com.github.naz013.common.TextProvider
import com.github.naz013.domain.Tag
import com.github.naz013.domain.TaggedItemType
import com.github.naz013.domain.routine.Routine
import com.github.naz013.logic.routine.RoutineDurationCalculator
import com.github.naz013.logic.routine.usecase.DeleteRoutineUseCase
import com.github.naz013.logic.routine.usecase.RoutineRecurrenceResetUseCase
import com.github.naz013.logic.tag.ToggleTagAssignmentUseCase
import com.github.naz013.repository.RoutineRepository
import com.github.naz013.repository.TagAssignmentRepository
import com.github.naz013.repository.TagRepository
import com.github.naz013.testing.BaseTest
import com.github.naz013.testing.mockDispatcherProvider
import com.github.naz013.ui.routine.UiRoutineListItem
import com.github.naz013.ui.tag.TagChipState
import com.github.naz013.ui.tag.TagChipStateAdapter
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDateTime

class RoutinesListViewModelTest : BaseTest() {
  private val createdAt = LocalDateTime.of(2026, 10, 1, 8, 0)
  private val routines = MutableStateFlow<List<Routine>>(emptyList())
  private val tags = MutableStateFlow<List<Tag>>(emptyList())
  private val attachedTagIds = mutableMapOf<String, MutableSet<String>>()

  private val routineRepository = mockk<RoutineRepository>()
  private val tagRepository = mockk<TagRepository>()
  private val tagAssignmentRepository = mockk<TagAssignmentRepository>()
  private val tagChipStateAdapter = mockk<TagChipStateAdapter>()
  private val recurrenceResetUseCase = mockk<RoutineRecurrenceResetUseCase>()
  private val textProvider = mockk<TextProvider>()
  private val deleteRoutineUseCase = mockk<DeleteRoutineUseCase>(relaxed = true)
  private val toggleTagAssignmentUseCase = mockk<ToggleTagAssignmentUseCase>()

  @Before
  override fun setUp() {
    super.setUp()
    every { routineRepository.observeAll() } returns routines
    every { tagRepository.observeAll() } returns tags
    every { tagChipStateAdapter(any()) } answers {
      val tag = firstArg<Tag>()
      TagChipState(id = tag.id, name = tag.name, color = Color.Unspecified)
    }
    coEvery { recurrenceResetUseCase(any()) } answers { firstArg() }
    every { textProvider.getString(any(), *anyVararg()) } returns "steps"
    every { textProvider.getQuantityString(any(), any()) } returns "deleted"
    coEvery { tagAssignmentRepository.getItemIdsForTag(any(), TaggedItemType.ROUTINE) } answers {
      val tagId = firstArg<String>()
      attachedTagIds.filterValues { tagId in it }.keys.toList()
    }
    coEvery { tagAssignmentRepository.getTagsForItem(any(), TaggedItemType.ROUTINE) } answers {
      attachedTagIds[firstArg<String>()].orEmpty().map { id -> tags.value.first { it.id == id } }
    }
    coEvery { toggleTagAssignmentUseCase(any(), TaggedItemType.ROUTINE, any(), any()) } answers {
      updateAttachment(routineId = firstArg(), tagId = arg(2), isSelected = arg(3))
      Unit
    }
  }

  private fun updateAttachment(routineId: String, tagId: String, isSelected: Boolean) {
    val assigned = attachedTagIds.getOrPut(routineId) { mutableSetOf() }
    if (isSelected) assigned.remove(tagId) else assigned.add(tagId)
  }

  private fun createViewModel() = RoutinesListViewModel(
    dispatcherProvider = mockDispatcherProvider(),
    routineRepository = routineRepository,
    tagRepository = tagRepository,
    tagAssignmentRepository = tagAssignmentRepository,
    tagChipStateAdapter = tagChipStateAdapter,
    routineDurationCalculator = RoutineDurationCalculator(),
    routineRecurrenceResetUseCase = recurrenceResetUseCase,
    textProvider = textProvider,
    deleteRoutineUseCase = deleteRoutineUseCase,
    toggleTagAssignmentUseCase = toggleTagAssignmentUseCase,
  )

  private fun routine(id: String) = Routine(
    id = id,
    title = "Routine $id",
    createdAt = createdAt,
    updatedAt = createdAt,
  )

  private fun tag(id: String) = Tag(id = id, name = "Tag $id", color = 0)

  private fun seedRoutines(vararg ids: String) {
    routines.value = ids.map { routine(it) }
  }

  private suspend fun RoutinesListViewModel.current(): RoutinesListState = state.first()

  private suspend fun RoutinesListViewModel.readyRoutines(): List<UiRoutineListItem> {
    val listState = current().listState
    assertTrue(listState is RoutinesListDisplayState.Ready)
    return (listState as RoutinesListDisplayState.Ready).routines
  }

  private suspend fun RoutinesListViewModel.selectedIds(): Set<String> =
    readyRoutines().filter { it.isSelected }.map { it.id }.toSet()

  private suspend fun RoutinesListViewModel.visibleIds(): List<String> =
    readyRoutines().map { it.id }

  @Test
  fun `long-press selects a routine and reports the selected count`() = runTest {
    seedRoutines("r1", "r2")
    val viewModel = createViewModel()

    viewModel.onRoutineLongClick("r1")

    assertEquals(setOf("r1"), viewModel.selectedIds())
    assertEquals(1, viewModel.current().selectedCount)
  }

  @Test
  fun `tapping a routine while selection is active toggles it instead of opening the preview`() = runTest {
    seedRoutines("r1", "r2")
    val viewModel = createViewModel()
    var event: RoutinesListViewModel.NavigationEvent? = null
    viewModel.navigationEvent.observeForever { event = it.getContentIfNotHandled() }
    viewModel.onRoutineLongClick("r1")

    viewModel.onRoutineClick("r2")

    assertEquals(setOf("r1", "r2"), viewModel.selectedIds())
    assertNull(event)
  }

  @Test
  fun `tapping a routine without an active selection opens its preview`() = runTest {
    seedRoutines("r1")
    val viewModel = createViewModel()
    var event: RoutinesListViewModel.NavigationEvent? = null
    viewModel.navigationEvent.observeForever { event = it.getContentIfNotHandled() }

    viewModel.onRoutineClick("r1")

    assertEquals(RoutinesListViewModel.NavigationEvent.OpenPreview("r1"), event)
  }

  @Test
  fun `deselecting the last routine exits selection so the next tap opens the preview`() = runTest {
    seedRoutines("r1")
    val viewModel = createViewModel()
    var event: RoutinesListViewModel.NavigationEvent? = null
    viewModel.navigationEvent.observeForever { event = it.getContentIfNotHandled() }
    viewModel.onRoutineLongClick("r1")

    viewModel.onRoutineClick("r1")

    assertEquals(0, viewModel.current().selectedCount)
    assertNull(event)
    viewModel.onRoutineClick("r1")
    assertEquals(RoutinesListViewModel.NavigationEvent.OpenPreview("r1"), event)
  }

  @Test
  fun `cancelling the selection clears every selected routine`() = runTest {
    seedRoutines("r1", "r2")
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onRoutineLongClick("r2")

    viewModel.onSelectionCancel()

    assertTrue(viewModel.selectedIds().isEmpty())
    assertEquals(0, viewModel.current().selectedCount)
  }

  @Test
  fun `selection drops routines that the tag filter hides`() = runTest {
    seedRoutines("r1", "r2")
    attachedTagIds["r1"] = mutableSetOf("t1")
    tags.value = listOf(tag("t1"))
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onRoutineLongClick("r2")

    viewModel.onTagSelected("t1")

    assertEquals(listOf("r1"), viewModel.visibleIds())
    assertEquals(setOf("r1"), viewModel.selectedIds())
    assertEquals(1, viewModel.current().selectedCount)
  }

  @Test
  fun `selection drops routines that a search query hides`() = runTest {
    seedRoutines("r1", "r2")
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onRoutineLongClick("r2")

    viewModel.onSearchQueryChange("Routine r2")

    viewModel.state.first { it.selectedCount == 1 }
    assertEquals(listOf("r2"), viewModel.visibleIds())
    assertEquals(setOf("r2"), viewModel.selectedIds())
  }

  @Test
  fun `bulk delete hides the selected routines as pending and clears selection without deleting yet`() = runTest {
    seedRoutines("r1", "r2", "r3")
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onRoutineClick("r2")

    viewModel.onDeleteSelectedClick()

    assertEquals(listOf("r3"), viewModel.visibleIds())
    assertEquals(0, viewModel.current().selectedCount)
    assertEquals(2, viewModel.undoDelete.pendingIds.first().size)
    coVerify(exactly = 0) { deleteRoutineUseCase(any()) }
  }

  @Test
  fun `committing a bulk delete deletes each selected routine`() = runTest {
    seedRoutines("r1", "r2", "r3")
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onRoutineClick("r2")
    viewModel.onDeleteSelectedClick()
    val batchKey = viewModel.undoDelete.undoEvents.first().batchKey

    viewModel.undoDelete.commit(batchKey)

    coVerify(exactly = 1) { deleteRoutineUseCase("r1") }
    coVerify(exactly = 1) { deleteRoutineUseCase("r2") }
    coVerify(exactly = 0) { deleteRoutineUseCase("r3") }
  }

  @Test
  fun `undoing a bulk delete restores the routines and never deletes them`() = runTest {
    seedRoutines("r1", "r2", "r3")
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onRoutineClick("r2")
    viewModel.onDeleteSelectedClick()
    val batchKey = viewModel.undoDelete.undoEvents.first().batchKey

    viewModel.undoDelete.undo(batchKey)

    assertEquals(listOf("r1", "r2", "r3"), viewModel.visibleIds().sorted())
    assertTrue(viewModel.undoDelete.pendingIds.first().isEmpty())
    coVerify(exactly = 0) { deleteRoutineUseCase(any()) }
  }

  @Test
  fun `apply tags with no routine selected does not open the sheet`() = runTest {
    seedRoutines("r1")
    val viewModel = createViewModel()

    viewModel.onApplyTagsSelectedClick()

    assertNull(viewModel.current().applyTagsSelection)
  }

  @Test
  fun `picking a tag in the apply tags sheet adds it and picking it again removes it`() = runTest {
    seedRoutines("r1")
    tags.value = listOf(tag("t1"), tag("t2"))
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onApplyTagsSelectedClick()

    viewModel.onSelectionTagClick("t1")
    viewModel.onSelectionTagClick("t2")
    viewModel.onSelectionTagClick("t1")

    assertEquals(setOf("t2"), viewModel.current().applyTagsSelection)
  }

  @Test
  fun `confirming apply tags attaches every picked tag to every selected routine`() = runTest {
    seedRoutines("r1", "r2", "r3")
    tags.value = listOf(tag("t1"), tag("t2"))
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onRoutineClick("r2")
    viewModel.onApplyTagsSelectedClick()
    viewModel.onSelectionTagClick("t1")
    viewModel.onSelectionTagClick("t2")

    viewModel.onApplyTagsConfirm()

    coVerify(exactly = 1) { toggleTagAssignmentUseCase("r1", TaggedItemType.ROUTINE, "t1", false) }
    coVerify(exactly = 1) { toggleTagAssignmentUseCase("r1", TaggedItemType.ROUTINE, "t2", false) }
    coVerify(exactly = 1) { toggleTagAssignmentUseCase("r2", TaggedItemType.ROUTINE, "t1", false) }
    coVerify(exactly = 1) { toggleTagAssignmentUseCase("r2", TaggedItemType.ROUTINE, "t2", false) }
    coVerify(exactly = 0) { toggleTagAssignmentUseCase(any(), any(), any(), true) }
    coVerify(exactly = 0) { toggleTagAssignmentUseCase("r3", any(), any(), any()) }
  }

  @Test
  fun `apply tags keeps tags a routine already has`() = runTest {
    seedRoutines("r1")
    tags.value = listOf(tag("t1"), tag("t2"))
    attachedTagIds["r1"] = mutableSetOf("t1")
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onApplyTagsSelectedClick()
    viewModel.onSelectionTagClick("t2")

    viewModel.onApplyTagsConfirm()

    coVerify(exactly = 0) { toggleTagAssignmentUseCase("r1", TaggedItemType.ROUTINE, "t1", any()) }
    assertEquals(setOf("t1", "t2"), attachedTagIds["r1"])
  }

  @Test
  fun `routine tag chips refresh after applying tags`() = runTest {
    seedRoutines("r1")
    tags.value = listOf(tag("t1"))
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onApplyTagsSelectedClick()
    viewModel.onSelectionTagClick("t1")

    viewModel.onApplyTagsConfirm()

    val chips = viewModel.current().tagsByRoutineId["r1"].orEmpty()
    assertEquals(listOf("t1"), chips.map { it.id })
  }

  @Test
  fun `confirming apply tags closes the sheet and clears the selection`() = runTest {
    seedRoutines("r1")
    tags.value = listOf(tag("t1"))
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onApplyTagsSelectedClick()
    viewModel.onSelectionTagClick("t1")

    viewModel.onApplyTagsConfirm()

    assertNull(viewModel.current().applyTagsSelection)
    assertEquals(0, viewModel.current().selectedCount)
  }

  @Test
  fun `confirming apply tags without any tag picked changes nothing`() = runTest {
    seedRoutines("r1")
    tags.value = listOf(tag("t1"))
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onApplyTagsSelectedClick()

    viewModel.onApplyTagsConfirm()

    coVerify(exactly = 0) { toggleTagAssignmentUseCase(any(), any(), any(), any()) }
    assertEquals(setOf("r1"), viewModel.selectedIds())
    assertEquals(emptySet<String>(), viewModel.current().applyTagsSelection)
  }

  @Test
  fun `dismissing apply tags closes the sheet and keeps the selection`() = runTest {
    seedRoutines("r1")
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onApplyTagsSelectedClick()

    viewModel.onApplyTagsDismiss()

    assertNull(viewModel.current().applyTagsSelection)
    assertEquals(setOf("r1"), viewModel.selectedIds())
  }

  @Test
  fun `the apply tags sheet closes when the last selected routine is deselected`() = runTest {
    seedRoutines("r1")
    val viewModel = createViewModel()
    viewModel.onRoutineLongClick("r1")
    viewModel.onApplyTagsSelectedClick()
    assertFalse(viewModel.current().applyTagsSelection == null)

    viewModel.onRoutineClick("r1")

    assertNull(viewModel.current().applyTagsSelection)
  }
}
