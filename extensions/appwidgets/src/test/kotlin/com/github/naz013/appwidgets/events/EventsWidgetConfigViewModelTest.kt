package com.github.naz013.appwidgets.events

import androidx.compose.ui.graphics.Color
import com.github.naz013.analytics.AnalyticsEventSender
import com.github.naz013.appwidgets.AppWidgetPreferences
import com.github.naz013.appwidgets.AppWidgetUpdater
import com.github.naz013.appwidgets.compose.ComposeResourceProvider
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.repository.SmartListRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EventsWidgetConfigViewModelTest {

  private val dispatcher = UnconfinedTestDispatcher()
  private val dispatcherProvider = mockk<DispatcherProvider>()
  private val prefsProvider = mockk<EventsWidgetPrefsProvider>(relaxed = true)
  private val analyticsEventSender = mockk<AnalyticsEventSender>(relaxed = true)
  private val appWidgetUpdater = mockk<AppWidgetUpdater>(relaxed = true)
  private val appWidgetPreferences = mockk<AppWidgetPreferences>(relaxed = true)
  private val composeResourceProvider = mockk<ComposeResourceProvider>()
  private val smartListRepository = mockk<SmartListRepository>()
  private val palette = listOf(Color.Red, Color.Green, Color.Blue)

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    every { dispatcherProvider.io() } returns dispatcher
    every { prefsProvider.widgetId } returns 7
    every { prefsProvider.getBackground() } returns 0
    every { prefsProvider.getSmartListId() } returns null
    every { composeResourceProvider.getBackgroundColors() } returns palette
    every { composeResourceProvider.bestForegroundColor(any(), any(), any()) } returns Color.White
    coEvery { smartListRepository.getAll() } returns emptyList()
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun smartList(id: String, pinned: Boolean = false, sortOrder: Int = 0) = SmartList(
    id = id,
    name = "List $id",
    pinned = pinned,
    sortOrder = sortOrder
  )

  private fun createViewModel() = EventsWidgetConfigViewModel(
    prefsProvider = prefsProvider,
    analyticsEventSender = analyticsEventSender,
    appWidgetUpdater = appWidgetUpdater,
    appWidgetPreferences = appWidgetPreferences,
    composeResourceProvider = composeResourceProvider,
    dispatcherProvider = dispatcherProvider,
    smartListRepository = smartListRepository
  )

  @Test
  fun `lists smart lists with pinned ones first and then by sort order`() = runTest {
    coEvery { smartListRepository.getAll() } returns listOf(
      smartList("b", sortOrder = 2),
      smartList("a", pinned = true, sortOrder = 5),
      smartList("c", sortOrder = 1)
    )

    val viewModel = createViewModel()

    assertEquals(listOf("a", "c", "b"), viewModel.state.value.smartLists.map { it.id })
    assertEquals("List a", viewModel.state.value.smartLists.first().name)
  }

  @Test
  fun `selects the default option when no smart list was saved`() = runTest {
    coEvery { smartListRepository.getAll() } returns listOf(smartList("a"))

    val viewModel = createViewModel()

    assertNull(viewModel.state.value.selectedSmartListId)
  }

  @Test
  fun `preselects the saved smart list`() = runTest {
    every { prefsProvider.getSmartListId() } returns "a"
    coEvery { smartListRepository.getAll() } returns listOf(smartList("a"), smartList("b"))

    val viewModel = createViewModel()

    assertEquals("a", viewModel.state.value.selectedSmartListId)
  }

  @Test
  fun `falls back to the default option when the saved smart list no longer exists`() = runTest {
    every { prefsProvider.getSmartListId() } returns "deleted"
    coEvery { smartListRepository.getAll() } returns listOf(smartList("a"))

    val viewModel = createViewModel()

    assertNull(viewModel.state.value.selectedSmartListId)
    verify(exactly = 0) { prefsProvider.setSmartListId(any()) }
  }

  @Test
  fun `confirming after selecting a smart list saves its id and refreshes the events widget`() = runTest {
    coEvery { smartListRepository.getAll() } returns listOf(smartList("a"), smartList("b"))
    val viewModel = createViewModel()

    viewModel.onSmartListSelected("b")
    viewModel.onTextSizeDialogConfirm()

    verify(exactly = 1) { prefsProvider.setSmartListId("b") }
    coVerify(exactly = 1) { appWidgetUpdater.updateEventsWidget(7) }
  }

  @Test
  fun `confirming after selecting the default option saves a null smart list id`() = runTest {
    every { prefsProvider.getSmartListId() } returns "a"
    coEvery { smartListRepository.getAll() } returns listOf(smartList("a"))
    val viewModel = createViewModel()

    viewModel.onSmartListSelected(null)
    viewModel.onTextSizeDialogConfirm()

    verify(exactly = 1) { prefsProvider.setSmartListId(null) }
  }
}
