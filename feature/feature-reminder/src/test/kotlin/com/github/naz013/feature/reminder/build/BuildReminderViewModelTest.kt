package com.github.naz013.feature.reminder.build

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModelStore
import com.github.naz013.testing.BaseTest
import com.github.naz013.ui.common.R
import com.github.naz013.feature.reminder.preset.UiPresetListAdapter
import com.github.naz013.feature.reminder.preset.UiPresetList
import com.github.naz013.logic.reminder.ReminderPreferences
import com.github.naz013.testing.mockDispatcherProvider
import com.github.naz013.feature.reminder.analytics.ReminderAnalyticsTracker
import com.github.naz013.feature.reminder.IsSimpleTodoReminderUseCase
import com.github.naz013.feature.reminder.build.adapter.BuilderErrorToTextAdapter
import com.github.naz013.feature.reminder.build.bi.BiFactory
import com.github.naz013.feature.reminder.build.bi.BiFilter
import com.github.naz013.feature.reminder.build.bi.constraint.PermissionConstraint
import com.github.naz013.feature.reminder.build.logic.BuilderItemsLogic
import com.github.naz013.feature.reminder.build.logic.UiBuilderItemsAdapter
import com.github.naz013.feature.reminder.build.logic.UiSelectorItemsAdapter
import com.github.naz013.feature.reminder.build.logic.builderstate.BuilderErrorFinder
import com.github.naz013.feature.reminder.build.logic.builderstate.ReminderPrediction
import com.github.naz013.feature.reminder.build.logic.builderstate.ReminderPredictionCalculator
import com.github.naz013.feature.reminder.build.preset.BuilderItemsToBuilderPresetAdapter
import com.github.naz013.feature.reminder.build.preset.BuilderPresetToBiAdapter
import com.github.naz013.feature.reminder.build.preset.RecurParamsToBiAdapter
import com.github.naz013.feature.reminder.build.quickstart.FindGroupUseCase
import com.github.naz013.feature.reminder.build.quickstart.QuickStartItemsProvider
import com.github.naz013.feature.reminder.build.quickstart.QuickStartOption
import com.github.naz013.feature.reminder.build.reminder.BiToReminderAdapter
import com.github.naz013.feature.reminder.build.reminder.ReminderToBiDecomposer
import com.github.naz013.feature.reminder.build.reminder.validation.PermissionValidator
import com.github.naz013.feature.reminder.build.selectordialog.SelectorDialogDataHolder
import com.github.naz013.logic.reminder.usecase.ResumeReminderUseCase
import com.github.naz013.feature.reminder.todo.TodoSeedHolder
import com.github.naz013.logic.reminder.usecase.MoveReminderToArchiveUseCase
import com.github.naz013.analytics.AnalyticsEventSender
import com.github.naz013.analytics.PresetAction
import com.github.naz013.analytics.PresetUsed
import com.github.naz013.appwidgets.AppWidgetUpdater
import com.github.naz013.cloudapi.dropbox.DropboxAuthManager
import com.github.naz013.cloudapi.googledrive.GoogleDriveAuthManager
import com.github.naz013.common.TextProvider
import com.github.naz013.platform.BuildInfo
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.domain.PresetType
import com.github.naz013.domain.RecurPreset
import com.github.naz013.domain.reminder.BiType
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderSchedule
import com.github.naz013.domain.reminder.v2.ReminderV2
import com.github.naz013.featureflags.FeatureFlags
import com.github.naz013.icalendar.ICalendarApi
import com.github.naz013.logic.reminder.usecase.ActivateReminderUseCase
import com.github.naz013.logic.reminder.usecase.FindStartAfterCandidatesUseCase
import com.github.naz013.logic.reminder.usecase.ResolveChainedStartUseCase
import com.github.naz013.logic.reminder.usecase.DeleteReminderUseCase
import com.github.naz013.logic.reminder.usecase.PauseReminderUseCase
import com.github.naz013.logic.schedule.ScheduleBackgroundWorkUseCase
import com.github.naz013.logic.tag.ToggleTagAssignmentUseCase
import com.github.naz013.navigation.intent.IntentDataReader
import com.github.naz013.repository.PlaceRepository
import com.github.naz013.repository.RecurPresetRepository
import com.github.naz013.repository.ReminderV2Repository
import com.github.naz013.repository.TagAssignmentRepository
import com.github.naz013.repository.TagRepository
import com.github.naz013.ui.tag.TagChipState
import com.github.naz013.ui.tag.TagChipStateAdapter
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDateTime

class BuildReminderViewModelTest : BaseTest() {
  private val placeRepository = mockk<PlaceRepository>(relaxed = true)
  private val analyticsEventSender = mockk<AnalyticsEventSender>(relaxed = true)
  private val reminderAnalyticsTracker = mockk<ReminderAnalyticsTracker>(relaxed = true)
  private val biFactory = mockk<BiFactory>()
  private val builderItemsLogic = mockk<BuilderItemsLogic>(relaxed = true)
  private val buildInfo = mockk<BuildInfo>(relaxed = true)
  private val selectorDialogDataHolder = SelectorDialogDataHolder(buildInfo)
  private val uiBuilderItemsAdapter = mockk<UiBuilderItemsAdapter>(relaxed = true)
  private val uiSelectorItemsAdapter = mockk<UiSelectorItemsAdapter>(relaxed = true)
  private val biToReminderAdapter = mockk<BiToReminderAdapter>()
  private val permissionValidator = mockk<PermissionValidator>()
  private val reminderToBiDecomposer = mockk<ReminderToBiDecomposer>()
  private val reminderV2Repository = mockk<ReminderV2Repository>()
  private val biFilter = mockk<BiFilter>()
  private val uiPresetListAdapter = mockk<UiPresetListAdapter>(relaxed = true)
  private val recurPresetRepository = mockk<RecurPresetRepository>(relaxed = true)
  private val iCalendarApi = mockk<ICalendarApi>(relaxed = true)
  private val recurParamsToBiAdapter = mockk<RecurParamsToBiAdapter>(relaxed = true)
  private val builderPresetToBiAdapter = mockk<BuilderPresetToBiAdapter>()
  private val reminderPredictionCalculator = mockk<ReminderPredictionCalculator>(relaxed = true)
  private val appWidgetUpdater = mockk<AppWidgetUpdater>(relaxed = true)
  private val builderItemsToBuilderPresetAdapter = mockk<BuilderItemsToBuilderPresetAdapter>(relaxed = true)
  private val dateTimeManager = mockk<DateTimeManager>(relaxed = true)
  private val intentDataReader = mockk<IntentDataReader>(relaxed = true)
  private val builderErrorFinder = mockk<BuilderErrorFinder>(relaxed = true)
  private val builderErrorToTextAdapter = mockk<BuilderErrorToTextAdapter>(relaxed = true)
  private val reminderPreferences = mockk<ReminderPreferences>(relaxed = true)
  private val deleteReminderUseCase = mockk<DeleteReminderUseCase>(relaxed = true)
  private val moveReminderToArchiveUseCase = mockk<MoveReminderToArchiveUseCase>(relaxed = true)
  private val scheduleBackgroundWorkUseCase = mockk<ScheduleBackgroundWorkUseCase>(relaxed = true)
  private val activateReminderUseCase = mockk<ActivateReminderUseCase>(relaxed = true)
  private val pauseReminderUseCase = mockk<PauseReminderUseCase>(relaxed = true)
  private val resumeReminderUseCase = mockk<ResumeReminderUseCase>(relaxed = true)
  private val textProvider = mockk<TextProvider>(relaxed = true)
  private val featureFlags = mockk<FeatureFlags>(relaxed = true)
  private val quickStartItemsProvider = mockk<QuickStartItemsProvider>()
  private val tagRepository = mockk<TagRepository>()
  private val tagAssignmentRepository = mockk<TagAssignmentRepository>()
  private val toggleTagAssignmentUseCase = mockk<ToggleTagAssignmentUseCase>()
  private val tagChipStateAdapter = mockk<TagChipStateAdapter>()
  private val findGroupUseCase = mockk<FindGroupUseCase>(relaxed = true)
  private val todoSeedHolder = TodoSeedHolder()
  private val isSimpleTodoReminderUseCase = mockk<IsSimpleTodoReminderUseCase>()
  private val googleDriveAuthManager = mockk<GoogleDriveAuthManager>()
  private val dropboxAuthManager = mockk<DropboxAuthManager>()
  private val findStartAfterCandidatesUseCase = mockk<FindStartAfterCandidatesUseCase>()
  private val resolveChainedStartUseCase = mockk<ResolveChainedStartUseCase>()
  private val sharedTextReminderParser = mockk<SharedTextReminderParser>()

  @Before
  override fun setUp() {
    super.setUp()
    every { googleDriveAuthManager.isAuthorized() } returns true
    every { dropboxAuthManager.isAuthorized() } returns false
    every { reminderPreferences.is24HourFormat } returns true
    every { tagRepository.observeAll() } returns flowOf(emptyList())
    every { tagAssignmentRepository.observeTagsForItem(any(), any()) } returns flowOf(emptyList())
    coEvery { biFactory.create(any()) } returns summaryItem()
    every { biFilter(any()) } returns true
    coEvery { recurPresetRepository.getAllByType(any()) } returns emptyList()
    // Falls back to reminder.toReminderV2() when there's no V2 row (which is what happens by
    // default here); its output is non-deterministic when the V1 fixture has no explicit
    // startTime (falls back to LocalDateTime.now()), so reminderToBiDecomposer stubs below match
    // on any() rather than an exact value.
    coEvery { reminderV2Repository.getById(any()) } returns null
    every { isSimpleTodoReminderUseCase(any()) } returns false
    coEvery { resolveChainedStartUseCase.wouldCreateCycle(any(), any()) } returns false
    every { builderItemsLogic.getUsed() } returns emptyList()
    every { builderItemsLogic.getAvailable() } returns listOf(summaryItem())
    // updateSelector() -> updateBuilderState() runs after almost every action; default it to a
    // harmless success so individual tests only need to override it when they care.
    every { permissionValidator(any()) } returns PermissionValidator.Result.Success
    every { biToReminderAdapter(any(), any(), any()) } returns
      BiToReminderAdapter.BuildResult.Success(reminderV2Fixture())
  }

  private fun reminderV2Fixture(uuId: String = "v2") =
    ReminderV2(uuId = uuId, schedule = ReminderSchedule(startDateTime = LocalDateTime.now()))

  private fun summaryItem(title: String = "s") = SummaryBuilderItem(title = title, description = null)

  private fun groupItem() =
    GroupBuilderItem(title = "g", description = null, groups = emptyList(), defaultGroup = null)

  private fun createViewModel(
    initialId: String = "",
    fromIntentItem: Boolean = false,
    deepLinkDateTimeType: BuildReminderNavKey.Main.DateTimeType? = null,
    deepLinkDateTimeMillis: Long? = null,
    deepLinkTodo: Boolean = false,
    deepLinkText: String? = null,
    deepLinkSubject: String? = null,
    seedFromTodoEdit: Boolean = false,
    isEditingExtend: Boolean = false,
    deepLinkQuickAdd: BuildReminderNavKey.Main.QuickAddDeepLink? = null,
    sdkIntProvider: () -> Int = { 35 },
    canPostPromotedProvider: () -> Boolean = { false },
  ): BuildReminderViewModel =
    BuildReminderViewModel(
      navKey = BuildReminderNavKey.Main(
        id = initialId,
        fromIntentItem = fromIntentItem,
        deepLinkDateTimeType = deepLinkDateTimeType,
        deepLinkDateTimeMillis = deepLinkDateTimeMillis,
        deepLinkTodo = deepLinkTodo,
        deepLinkText = deepLinkText,
        deepLinkSubject = deepLinkSubject,
        seedFromTodoEdit = seedFromTodoEdit,
        isEditingExtend = isEditingExtend,
        deepLinkQuickAdd = deepLinkQuickAdd,
      ),
      dispatcherProvider = mockDispatcherProvider(),
      placeRepository = placeRepository,
      analyticsEventSender = analyticsEventSender,
      reminderAnalyticsTracker = reminderAnalyticsTracker,
      biFactory = biFactory,
      builderItemsLogic = builderItemsLogic,
      selectorDialogDataHolder = selectorDialogDataHolder,
      uiBuilderItemsAdapter = uiBuilderItemsAdapter,
      uiSelectorItemsAdapter = uiSelectorItemsAdapter,
      biToReminderAdapter = biToReminderAdapter,
      permissionValidator = permissionValidator,
      reminderToBiDecomposer = reminderToBiDecomposer,
      reminderV2Repository = reminderV2Repository,
      biFilter = biFilter,
      uiPresetListAdapter = uiPresetListAdapter,
      recurPresetRepository = recurPresetRepository,
      iCalendarApi = iCalendarApi,
      recurParamsToBiAdapter = recurParamsToBiAdapter,
      builderPresetToBiAdapter = builderPresetToBiAdapter,
      reminderPredictionCalculator = reminderPredictionCalculator,
      appWidgetUpdater = appWidgetUpdater,
      builderItemsToBuilderPresetAdapter = builderItemsToBuilderPresetAdapter,
      dateTimeManager = dateTimeManager,
      intentDataReader = intentDataReader,
      builderErrorFinder = builderErrorFinder,
      builderErrorToTextAdapter = builderErrorToTextAdapter,
      reminderPreferences = reminderPreferences,
      deleteReminderUseCase = deleteReminderUseCase,
      moveReminderToArchiveUseCase = moveReminderToArchiveUseCase,
      scheduleBackgroundWorkUseCase = scheduleBackgroundWorkUseCase,
      activateReminderUseCase = activateReminderUseCase,
      pauseReminderUseCase = pauseReminderUseCase,
      resumeReminderUseCase = resumeReminderUseCase,
      textProvider = textProvider,
      featureFlags = featureFlags,
      buildInfo = buildInfo,
      quickStartItemsProvider = quickStartItemsProvider,
      tagRepository = tagRepository,
      tagAssignmentRepository = tagAssignmentRepository,
      toggleTagAssignmentUseCase = toggleTagAssignmentUseCase,
      tagChipStateAdapter = tagChipStateAdapter,
      findGroupUseCase = findGroupUseCase,
      todoSeedHolder = todoSeedHolder,
      isSimpleTodoReminderUseCase = isSimpleTodoReminderUseCase,
      googleDriveAuthManager = googleDriveAuthManager,
      dropboxAuthManager = dropboxAuthManager,
      findStartAfterCandidatesUseCase = findStartAfterCandidatesUseCase,
      resolveChainedStartUseCase = resolveChainedStartUseCase,
      sharedTextReminderParser = sharedTextReminderParser,
      sdkIntProvider = sdkIntProvider,
      canPostPromotedProvider = canPostPromotedProvider,
    )

  @Test
  fun `init loads is24HourFormat from prefs`() {
    every { reminderPreferences.is24HourFormat } returns false

    val viewModel = createViewModel()

    assertEquals(false, viewModel.state.value.is24HourFormat)
  }

  @Test
  fun `init starts analytics tracking and initializes the available builder items`() {
    createViewModel()

    verify(exactly = 1) { reminderAnalyticsTracker.startTracking() }
    verify(exactly = 1) { builderItemsLogic.setAllAvailable(any()) }
  }

  @Test
  fun `init loads presets and recur presets into the selector data holder`() {
    val preset = mockk<UiPresetList>(relaxed = true)
    coEvery { recurPresetRepository.getAllByType(PresetType.BUILDER) } returns
      listOf(mockk(relaxed = true))
    every { uiPresetListAdapter.create(any()) } returns preset

    createViewModel()

    assertEquals(listOf(preset), selectorDialogDataHolder.presets)
  }

  @Test
  fun `init with an id deep link edits the existing reminder`() {
    val reminder = reminderV2Fixture(uuId = "42")
    coEvery { reminderV2Repository.getById("42") } returns reminder
    coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())

    val viewModel = createViewModel(initialId = "42")

    assertEquals(false, viewModel.state.value.isRemoved)
    assertEquals(true, viewModel.state.value.canRemove)
    assertEquals(false, viewModel.state.value.isLoadingForEdit)
    verify { builderItemsLogic.setAll(listOf(summaryItem())) }
    coVerify(exactly = 1) { pauseReminderUseCase(match { it.uuId == "42" }) }
  }

  @Test
  fun `init with an id deep link for a simple todo redirects instead of editing`() {
    val reminder = reminderV2Fixture(uuId = "42")
    coEvery { reminderV2Repository.getById("42") } returns reminder
    every { isSimpleTodoReminderUseCase(reminder) } returns true

    val viewModel = createViewModel(initialId = "42")

    assertEquals(
      BuildReminderViewModel.ViewModelEvent.RedirectToTodoEdit("42"),
      viewModel.event.value?.peekContent(),
    )
    coVerify(exactly = 0) { pauseReminderUseCase(any()) }
    verify(exactly = 0) { builderItemsLogic.setAll(any()) }
    // Deliberately left true - the screen is being replaced by the redirect, so it should never
    // fall through to rendering the empty-state illustration while that navigation completes.
    assertEquals(true, viewModel.state.value.isLoadingForEdit)
  }

  @Test
  fun `init with an unknown id deep link clears the loading flag instead of leaving it stuck`() {
    coEvery { reminderV2Repository.getById("missing") } returns null

    val viewModel = createViewModel(initialId = "missing")

    assertEquals(false, viewModel.state.value.isLoadingForEdit)
  }

  @Test
  fun `a brand-new reminder with no id never shows the edit-loading state`() {
    val viewModel = createViewModel()

    assertEquals(false, viewModel.state.value.isLoadingForEdit)
  }

  @Test
  fun `init with a seedFromTodoEdit deep link seeds builder items from the pending seed and clears it`() {
    val seed = reminderV2Fixture(uuId = "todo-1")
    todoSeedHolder.pendingSeed = seed
    coEvery { reminderToBiDecomposer(seed) } returns listOf(summaryItem(), groupItem())

    val viewModel = createViewModel(initialId = "todo-1", seedFromTodoEdit = true)

    verify { builderItemsLogic.setAll(listOf(summaryItem(), groupItem())) }
    assertNull(todoSeedHolder.pendingSeed)
    assertEquals(false, viewModel.state.value.canRemove)
    // seedFromTodoEdit is a different deep-link branch than plain id-editing, so it must never be
    // mistaken for isEditingById and get stuck showing the edit-loading state.
    assertEquals(false, viewModel.state.value.isLoadingForEdit)
    coVerify(exactly = 0) { pauseReminderUseCase(any()) }
  }

  @Test
  fun `init with a seedFromTodoEdit deep link but no pending seed leaves builder items untouched`() {
    todoSeedHolder.pendingSeed = null

    createViewModel(initialId = "todo-1", seedFromTodoEdit = true)

    verify(exactly = 0) { builderItemsLogic.setAll(any()) }
  }

  @Test
  fun `init with seedFromTodoEdit and isEditingExtend pauses the seed and sets canRemove`() {
    val seed = reminderV2Fixture(uuId = "todo-1")
    todoSeedHolder.pendingSeed = seed
    coEvery { reminderToBiDecomposer(seed) } returns listOf(summaryItem())

    val viewModel = createViewModel(initialId = "todo-1", seedFromTodoEdit = true, isEditingExtend = true)

    coVerify(exactly = 1) { pauseReminderUseCase(match { it.uuId == "todo-1" }) }
    assertEquals(true, viewModel.state.value.canRemove)
    assertEquals(false, viewModel.state.value.isRemoved)
  }

  @Test
  fun `init with an unknown id deep link leaves state at its defaults`() {
    coEvery { reminderV2Repository.getById("missing") } returns null

    val viewModel = createViewModel(initialId = "missing")

    assertEquals(false, viewModel.state.value.canRemove)
    coVerify(exactly = 0) { pauseReminderUseCase(any()) }
  }

  @Test
  fun `init with a quick-add deep link decomposes the recognized schedule into builder items`() {
    val quickAdd =
      BuildReminderNavKey.Main.QuickAddDeepLink(
        startDateTimeMillis = 1000L,
        recurrenceType = BuildReminderNavKey.Main.QuickAddDeepLink.RecurrenceType.MONTHLY,
        interval = 1,
        dayOfMonth = 1,
      )
    val localDateTime = LocalDateTime.of(2025, 1, 1, 9, 0)
    every { dateTimeManager.fromMillis(1000L) } returns localDateTime
    every { dateTimeManager.localToUtc(localDateTime) } returns localDateTime
    val seedReminder = slot<ReminderV2>()
    coEvery { reminderToBiDecomposer(capture(seedReminder)) } returns listOf(summaryItem())

    createViewModel(deepLinkQuickAdd = quickAdd)

    assertEquals(RecurrenceRule.Monthly(dayOfMonth = 1, repeatInterval = 1), seedReminder.captured.recurrence)
    assertEquals(localDateTime, seedReminder.captured.schedule.startDateTime)
    verify { builderItemsLogic.setAll(listOf(summaryItem())) }
  }

  @Test
  fun `init with a quick-add deep link and accompanying text also seeds the title`() {
    val quickAdd = BuildReminderNavKey.Main.QuickAddDeepLink(startDateTimeMillis = 1000L)
    val localDateTime = LocalDateTime.of(2025, 1, 7, 9, 0)
    every { dateTimeManager.fromMillis(1000L) } returns localDateTime
    every { dateTimeManager.localToUtc(localDateTime) } returns localDateTime
    coEvery { reminderToBiDecomposer(any()) } returns emptyList()

    createViewModel(deepLinkQuickAdd = quickAdd, deepLinkText = "pay rent")

    verify { builderItemsLogic.addNew(match { it is SummaryBuilderItem }) }
  }

  @Test
  fun `init with a text deep link seeds schedule, recurrence, summary, and link builder items`() {
    val localDateTime = LocalDateTime.of(2025, 6, 2, 10, 0)
    val utcDateTime = LocalDateTime.of(2025, 6, 2, 8, 0)
    val recurrence = RecurrenceRule.Daily(repeatInterval = 1)
    every {
      sharedTextReminderParser.parse(
        text = "Read article https://example.com/a tomorrow at 10am",
        subject = "Article",
        now = any(),
      )
    } returns
      ParsedSharedText(
        summary = "Article",
        linkUrl = "https://example.com/a",
        startDateTime = localDateTime,
        recurrence = recurrence,
      )
    every { dateTimeManager.localToUtc(localDateTime) } returns utcDateTime
    val seedReminder = slot<ReminderV2>()
    val decomposed = listOf(groupItem())
    coEvery { reminderToBiDecomposer(capture(seedReminder)) } returns decomposed
    val linkItem = WebAddressBuilderItem(title = "Link", description = null).apply {
      modifier.update("https://example.com/a")
    }
    coEvery {
      biFactory.createWithValue(BiType.LINK, "https://example.com/a", WebAddressBuilderItem::class.java)
    } returns linkItem

    createViewModel(
      deepLinkText = "Read article https://example.com/a tomorrow at 10am",
      deepLinkSubject = "Article",
    )

    assertEquals(recurrence, seedReminder.captured.recurrence)
    assertEquals(utcDateTime, seedReminder.captured.schedule.startDateTime)
    assertEquals(utcDateTime, seedReminder.captured.schedule.eventDateTime)
    verify { builderItemsLogic.setAll(decomposed) }
    verify {
      builderItemsLogic.addNew(
        match { it is SummaryBuilderItem && it.modifier.getValue() == "Article" },
      )
    }
    verify { builderItemsLogic.addNew(linkItem) }
  }

  @Test
  fun `init with a subject-only deep link parses empty text with subject and seeds summary`() {
    every {
      sharedTextReminderParser.parse(text = "", subject = "Call mom", now = any())
    } returns
      ParsedSharedText(
        summary = "Call mom",
        linkUrl = null,
        startDateTime = null,
        recurrence = null,
      )

    createViewModel(deepLinkText = null, deepLinkSubject = "Call mom")

    coVerify(exactly = 0) { reminderToBiDecomposer(any()) }
    verify {
      builderItemsLogic.addNew(
        match { it is SummaryBuilderItem && it.modifier.getValue() == "Call mom" },
      )
    }
    coVerify(exactly = 0) { biFactory.createWithValue(BiType.LINK, any(), WebAddressBuilderItem::class.java) }
  }

  @Test
  fun `init with a plain text deep link without url or schedule seeds only summary`() {
    every {
      sharedTextReminderParser.parse(text = "Buy milk", subject = null, now = any())
    } returns
      ParsedSharedText(
        summary = "Buy milk",
        linkUrl = null,
        startDateTime = null,
        recurrence = null,
      )

    createViewModel(deepLinkText = "Buy milk", deepLinkSubject = null)

    coVerify(exactly = 0) { reminderToBiDecomposer(any()) }
    verify {
      builderItemsLogic.addNew(
        match { it is SummaryBuilderItem && it.modifier.getValue() == "Buy milk" },
      )
    }
    coVerify(exactly = 0) { biFactory.createWithValue(BiType.LINK, any(), WebAddressBuilderItem::class.java) }
  }

  @Test
  fun `init with a text deep link that parses to blank summary adds an empty summary item`() {
    every {
      sharedTextReminderParser.parse(text = "   ", subject = null, now = any())
    } returns
      ParsedSharedText(
        summary = "",
        linkUrl = null,
        startDateTime = null,
        recurrence = null,
      )

    createViewModel(deepLinkText = "   ", deepLinkSubject = null)

    verify {
      builderItemsLogic.addNew(
        match { it is SummaryBuilderItem && it.modifier.getValue() == "" },
      )
    }
  }

  @Test
  fun `onReportAnIssueClicked posts ShowReviewDialog with the report-an-issue title`() {
    every { textProvider.getString(R.string.report_an_issue) } returns "Report an issue"
    every { buildInfo.isPro } returns true
    val viewModel = createViewModel()

    viewModel.onReportAnIssueClicked()

    val event = viewModel.event.value?.peekContent()
    assertTrue(event is BuildReminderViewModel.ViewModelEvent.ShowReviewDialog)
    assertEquals("Report an issue", (event as BuildReminderViewModel.ViewModelEvent.ShowReviewDialog).title)
  }

  @Test
  fun `onConfigurationChanged refreshes the available and used builder item lists`() =
    runTest {
      val viewModel = createViewModel()

      viewModel.onConfigurationChanged()

      verify(atLeast = 2) { builderItemsLogic.setAllAvailable(any()) }
      verify(atLeast = 1) { builderItemsLogic.setAll(any()) }
    }

  @Test
  fun `onSaveAsPresetChange updates the checked flag`() {
    val viewModel = createViewModel()

    viewModel.onSaveAsPresetChange(true)

    assertEquals(true, viewModel.state.value.saveAsPresetChecked)
  }

  @Test
  fun `onPresetNameChange updates the preset name`() {
    val viewModel = createViewModel()

    viewModel.onPresetNameChange("My preset")

    assertEquals("My preset", viewModel.state.value.presetName)
  }

  @Test
  fun `onEditDialogDismissed clears the editing item`() {
    val viewModel = createViewModel()
    viewModel.onItemEditedClicked(0, summaryItem())

    viewModel.onEditDialogDismissed()

    assertNull(viewModel.state.value.editingItem)
  }

  @Test
  fun `saveReminder does not save and shows a message when a builder item is invalid`() =
    runTest {
      val invalid = mockk<BuilderItem<Any>>(relaxed = true)
      every { invalid.modifier.isCorrect() } returns false
      every { builderItemsLogic.getUsed() } returns listOf(invalid)
      val viewModel = createViewModel()

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 0) { activateReminderUseCase(any(), any()) }
      assertEquals(
        BuildReminderViewModel.ViewModelEvent.ShowMessage(R.string.builder_error_create_reminder),
        viewModel.event.value?.peekContent(),
      )
    }

  @Test
  fun `saveReminder asks for permissions when validation fails`() =
    runTest {
      every { permissionValidator(any()) } returns PermissionValidator.Result.Failure(listOf("perm.X"))
      val viewModel = createViewModel()

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 0) { activateReminderUseCase(any(), any()) }
      assertEquals(
        BuildReminderViewModel.ViewModelEvent.AskPermissions(listOf("perm.X")),
        viewModel.event.value?.peekContent(),
      )
    }

  @Test
  fun `saveReminder does not add a group item when the builder list has none`() =
    runTest {
      every { builderItemsLogic.getUsed() } returns listOf(summaryItem())
      every { builderItemsLogic.getAvailable() } returns listOf(groupItem())
      val viewModel = createViewModel()

      viewModel.saveReminder(newId = false)

      verify {
        biToReminderAdapter(any(), match { items -> items.none { it is GroupBuilderItem } }, any())
      }
    }

  @Test
  fun `saveReminder activates the reminder and posts MoveBack on success`() =
    runTest {
      val built = reminderV2Fixture(uuId = "new")
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Success(built)
      val viewModel = createViewModel()

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) { activateReminderUseCase(match { it.uuId == "new" }, startAnyway = true) }
      assertEquals(BuildReminderViewModel.ViewModelEvent.MoveBack, viewModel.event.value?.peekContent())
    }

  @Test
  fun `saveReminder with newId regenerates the uuId instead of reusing the built one`() =
    runTest {
      val built = reminderV2Fixture(uuId = "duplicate-source-id")
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Success(built)
      val viewModel = createViewModel()

      viewModel.saveReminder(newId = true)

      coVerify(exactly = 1) {
        activateReminderUseCase(match { it.uuId.isNotEmpty() && it.uuId != "duplicate-source-id" }, startAnyway = true)
      }
    }

  @Test
  fun `saveReminder without newId keeps the built uuId`() =
    runTest {
      val built = reminderV2Fixture(uuId = "kept-id")
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Success(built)
      val viewModel = createViewModel()

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) { activateReminderUseCase(match { it.uuId == "kept-id" }, startAnyway = true) }
    }

  @Test
  fun `saveReminder saves a preset when the checkbox is checked and named`() =
    runTest {
      val viewModel = createViewModel()
      viewModel.onSaveAsPresetChange(true)
      viewModel.onPresetNameChange("My preset")

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) { recurPresetRepository.save(match { it.name == "My preset" }) }
      coVerify(exactly = 1) { scheduleBackgroundWorkUseCase(any(), any(), any(), any()) }
      verify { analyticsEventSender.send(PresetUsed(PresetAction.CREATE)) }
    }

  @Test
  fun `saveReminder does not save a preset when the checkbox is unchecked`() =
    runTest {
      val viewModel = createViewModel()
      viewModel.onPresetNameChange("My preset")

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 0) { recurPresetRepository.save(any()) }
    }

  @Test
  fun `a brand-new reminder allows setting offline-only`() {
    val viewModel = createViewModel()

    assertEquals(true, viewModel.state.value.canSetOfflineOnly)
  }

  @Test
  fun `a brand-new reminder does not allow setting offline-only when no cloud storage is logged in`() {
    every { googleDriveAuthManager.isAuthorized() } returns false
    every { dropboxAuthManager.isAuthorized() } returns false

    val viewModel = createViewModel()

    assertEquals(false, viewModel.state.value.canSetOfflineOnly)
  }

  @Test
  fun `editing an existing reminder never allows setting offline-only`() {
    val reminder = reminderV2Fixture(uuId = "42")
    coEvery { reminderV2Repository.getById("42") } returns reminder
    coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())

    val viewModel = createViewModel(initialId = "42")

    assertEquals(false, viewModel.state.value.canSetOfflineOnly)
  }

  @Test
  fun `refreshCloudLoginState reflects a logout that happened while this screen stayed alive`() {
    val viewModel = createViewModel()
    assertEquals(true, viewModel.state.value.canSetOfflineOnly)

    every { googleDriveAuthManager.isAuthorized() } returns false
    every { dropboxAuthManager.isAuthorized() } returns false
    viewModel.refreshCloudLoginState()

    assertEquals(false, viewModel.state.value.canSetOfflineOnly)
  }

  @Test
  fun `refreshCloudLoginState is a no-op while editing an existing reminder`() {
    val reminder = reminderV2Fixture(uuId = "42")
    coEvery { reminderV2Repository.getById("42") } returns reminder
    coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())
    val viewModel = createViewModel(initialId = "42")

    viewModel.refreshCloudLoginState()

    assertEquals(false, viewModel.state.value.canSetOfflineOnly)
  }

  @Test
  fun `saveReminder applies offlineOnly to a brand-new reminder when checked`() =
    runTest {
      val built = reminderV2Fixture(uuId = "new")
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Success(built)
      val viewModel = createViewModel()
      viewModel.onOfflineOnlyChange(true)

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) { activateReminderUseCase(match { it.offlineOnly }, startAnyway = true) }
    }

  @Test
  fun `saveReminder never applies offlineOnly when editing an existing reminder`() =
    runTest {
      val reminder = reminderV2Fixture(uuId = "42")
      coEvery { reminderV2Repository.getById("42") } returns reminder
      coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())
      val built = reminderV2Fixture(uuId = "42")
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Success(built)
      val viewModel = createViewModel(initialId = "42")
      // canSetOfflineOnly is false here, but even if offlineOnlyChecked were somehow true,
      // the edit path must never apply it.
      viewModel.onOfflineOnlyChange(true)

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) { activateReminderUseCase(match { !it.offlineOnly }, startAnyway = true) }
    }

  @Test
  fun `saveReminder does not emit an event when the build result is an error`() =
    runTest {
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Error("bad state")
      val viewModel = createViewModel()

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 0) { activateReminderUseCase(any(), any()) }
      assertNull(viewModel.event.value?.peekContent())
    }

  @Test
  fun `saveReminder shows the review dialog after the fourth created reminder`() =
    runTest {
      every { reminderPreferences.reviewDialogShown } returns false
      every { reminderPreferences.remindersCreatedCount } returns 3
      val viewModel = createViewModel()

      viewModel.saveReminder(newId = false)

      verify { reminderPreferences.remindersCreatedCount = 4 }
      verify { reminderPreferences.reviewDialogShown = true }
      verify { textProvider.getString(R.string.share_your_experience) }
    }

  @Test
  fun `saveReminder does not show the review dialog before the fourth reminder`() =
    runTest {
      every { reminderPreferences.reviewDialogShown } returns false
      every { reminderPreferences.remindersCreatedCount } returns 1
      val viewModel = createViewModel()

      viewModel.saveReminder(newId = false)

      verify(exactly = 0) { reminderPreferences.reviewDialogShown = true }
    }

  @Test
  fun `saveReminder does not close the screen when the review dialog is shown`() =
    runTest {
      every { reminderPreferences.reviewDialogShown } returns false
      every { reminderPreferences.remindersCreatedCount } returns 3
      val viewModel = createViewModel()

      viewModel.saveReminder(newId = false)

      assertEquals(
        BuildReminderViewModel.ViewModelEvent.ShowReviewDialog::class,
        viewModel.event.value?.peekContent()?.let { it::class },
      )
    }

  @Test
  fun `onReviewDialogDismissed closes the screen after the review dialog was shown`() =
    runTest {
      every { reminderPreferences.reviewDialogShown } returns false
      every { reminderPreferences.remindersCreatedCount } returns 3
      val viewModel = createViewModel()
      viewModel.saveReminder(newId = false)

      viewModel.onReviewDialogDismissed()

      assertEquals(BuildReminderViewModel.ViewModelEvent.MoveBack, viewModel.event.value?.peekContent())
    }

  @Test
  fun `onPermissionsGranted retries saving with the previously requested newId flag`() =
    runTest {
      every { permissionValidator(any()) } returns PermissionValidator.Result.Failure(listOf("perm.X"))
      val viewModel = createViewModel()
      viewModel.saveReminder(newId = true)
      every { permissionValidator(any()) } returns PermissionValidator.Result.Success

      viewModel.onPermissionsGranted()

      coVerify(exactly = 1) { activateReminderUseCase(any(), any()) }
    }

  @Test
  fun `onPresetSelected with a builder preset applies it and sends analytics`() =
    runTest {
      val preset =
        RecurPreset(
          recurObject = "",
          name = "Preset",
          type = PresetType.BUILDER,
          createdAt = LocalDateTime.now(),
          useCount = 1,
          description = null,
          recurItemsToAdd = null,
        )
      coEvery { recurPresetRepository.getById("p1") } returns preset
      coEvery { builderPresetToBiAdapter(preset) } returns listOf(summaryItem())
      val viewModel = createViewModel()

      viewModel.onPresetSelected(mockk<UiPresetList>(relaxed = true).also { every { it.id } returns "p1" })

      verify { builderItemsLogic.setAll(listOf(summaryItem())) }
      verify { analyticsEventSender.send(PresetUsed(PresetAction.USE_BUILDER)) }
    }

  @Test
  fun `onPresetSelected does nothing when the preset id is not found`() =
    runTest {
      coEvery { recurPresetRepository.getById("missing") } returns null
      val viewModel = createViewModel()

      viewModel.onPresetSelected(mockk<UiPresetList>(relaxed = true).also { every { it.id } returns "missing" })

      verify(exactly = 0) { analyticsEventSender.send(any<PresetUsed>()) }
    }

  @Test
  fun `onQuickStartSelected populates the builder list with the option's items`() =
    runTest {
      val items = listOf(summaryItem(), groupItem())
      coEvery { quickStartItemsProvider.itemsFor(QuickStartOption.EVERY_WEEKDAY) } returns items
      val viewModel = createViewModel()

      viewModel.onQuickStartSelected(QuickStartOption.EVERY_WEEKDAY)

      verify { builderItemsLogic.setAll(items) }
    }

  @Test
  fun `onQuickStartSelected replaces whatever was previously in the builder list`() =
    runTest {
      coEvery { quickStartItemsProvider.itemsFor(QuickStartOption.ONE_TIME) } returns listOf(summaryItem())
      coEvery { quickStartItemsProvider.itemsFor(QuickStartOption.SHOPPING_LIST) } returns listOf(groupItem())
      val viewModel = createViewModel()

      viewModel.onQuickStartSelected(QuickStartOption.ONE_TIME)
      viewModel.onQuickStartSelected(QuickStartOption.SHOPPING_LIST)

      verify { builderItemsLogic.setAll(listOf(groupItem())) }
    }

  @Test
  fun `onItemEditedClicked without permission constraints opens the editor directly`() {
    val item = summaryItem()
    val viewModel = createViewModel()

    viewModel.onItemEditedClicked(0, item)

    assertEquals(0 to item, viewModel.state.value.editingItem)
  }

  @Test
  fun `onItemEditedClicked with a granted permission constraint opens the editor directly`() {
    val item = mockk<BuilderItem<Any>>(relaxed = true)
    every { item.constraints } returns listOf(mockk<PermissionConstraint>(relaxed = true))
    every { permissionValidator(listOf(item)) } returns PermissionValidator.Result.Success
    val viewModel = createViewModel()

    viewModel.onItemEditedClicked(1, item)

    assertEquals(1 to item, viewModel.state.value.editingItem)
  }

  @Test
  fun `onItemEditedClicked with a denied permission constraint asks for edit permissions instead`() {
    val item = mockk<BuilderItem<Any>>(relaxed = true)
    every { item.constraints } returns listOf(mockk<PermissionConstraint>(relaxed = true))
    every { permissionValidator(listOf(item)) } returns PermissionValidator.Result.Failure(listOf("perm.Y"))
    val viewModel = createViewModel()

    viewModel.onItemEditedClicked(1, item)

    assertNull(viewModel.state.value.editingItem)
    assertEquals(
      BuildReminderViewModel.ViewModelEvent.AskEditPermissions(listOf("perm.Y")),
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onEditPermissionsGranted retries the pending item edit`() =
    runTest {
      val item = mockk<BuilderItem<Any>>(relaxed = true)
      every { item.constraints } returns listOf(mockk<PermissionConstraint>(relaxed = true))
      every { permissionValidator(listOf(item)) } returns PermissionValidator.Result.Failure(listOf("perm.Y"))
      val viewModel = createViewModel()
      viewModel.onItemEditedClicked(2, item)
      every { permissionValidator(listOf(item)) } returns PermissionValidator.Result.Success

      viewModel.onEditPermissionsGranted()

      assertEquals(2 to item, viewModel.state.value.editingItem)
    }

  @Test
  fun `addItem adds the item, opens its editor, and refreshes the selector`() =
    runTest {
      val item = summaryItem()
      every { builderItemsLogic.getUsed() } returns listOf(item)
      val viewModel = createViewModel()

      viewModel.addItem(item)

      verify(exactly = 1) { builderItemsLogic.addNew(item) }
      assertEquals(0 to item, viewModel.state.value.editingItem)
    }

  @Test
  fun `removeItem clears, updates, and removes the item from the builder`() =
    runTest {
      val item = summaryItem()
      val viewModel = createViewModel()

      viewModel.removeItem(3, item)

      verify(exactly = 1) { builderItemsLogic.update(3, item) }
      verify(exactly = 1) { builderItemsLogic.remove(3) }
    }

  @Test
  fun `updateValue updates the item in the builder`() =
    runTest {
      val item = summaryItem()
      val viewModel = createViewModel()

      viewModel.updateValue(4, item)

      verify(exactly = 1) { builderItemsLogic.update(4, item) }
    }

  @Test
  fun `updateValue marks canSave false and shows a failed prediction when the builder becomes invalid`() =
    runTest {
      val invalid = mockk<BuilderItem<Any>>(relaxed = true)
      every { invalid.modifier.isCorrect() } returns false
      val viewModel = createViewModel()
      // Seed a prior success so a stale value would otherwise still read as valid.
      primeCanSaveTrue(viewModel)
      every { builderItemsLogic.getUsed() } returns listOf(invalid)

      viewModel.updateValue(0, invalid)

      assertEquals(false, viewModel.state.value.canSave)
      assertEquals(false, viewModel.state.value.canSaveAsPreset)
      assertTrue(viewModel.state.value.prediction is ReminderPrediction.FailedPrediction)
    }

  @Test
  fun `updateValue marks canSave false and shows a permissions message when a permission is missing`() =
    runTest {
      val item = summaryItem()
      every { builderItemsLogic.getUsed() } returns listOf(item)
      every { permissionValidator(any()) } returns PermissionValidator.Result.Failure(listOf("perm.X"))
      val viewModel = createViewModel()

      viewModel.updateValue(0, item)

      assertEquals(false, viewModel.state.value.canSave)
      assertTrue(viewModel.state.value.prediction is ReminderPrediction.FailedPrediction)
    }

  /** Drives one successful [BuildReminderViewModel.updateValue] round-trip so `canSave` starts
   *  true, matching what a previously-valid builder would look like before a field breaks it. */
  private fun primeCanSaveTrue(viewModel: BuildReminderViewModel) {
    val valid = summaryItem()
    every { builderItemsLogic.getUsed() } returns listOf(valid)
    viewModel.updateValue(0, valid)
    assertEquals(true, viewModel.state.value.canSave)
  }

  @Test
  fun `moveToTrash posts MoveBack immediately when there is no original reminder`() {
    val viewModel = createViewModel()

    viewModel.moveToTrash()

    assertEquals(BuildReminderViewModel.ViewModelEvent.MoveBack, viewModel.event.value?.peekContent())
    coVerify(exactly = 0) { moveReminderToArchiveUseCase(any()) }
  }

  @Test
  fun `moveToTrash archives the original reminder when one was loaded for edit`() =
    runTest {
      val reminder = reminderV2Fixture(uuId = "42")
      coEvery { reminderV2Repository.getById("42") } returns reminder
      coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())
      val viewModel = createViewModel(initialId = "42")

      viewModel.moveToTrash()

      coVerify(exactly = 1) { moveReminderToArchiveUseCase("42") }
      assertEquals(BuildReminderViewModel.ViewModelEvent.MoveBack, viewModel.event.value?.peekContent())
    }

  @Test
  fun `deleteReminder posts MoveBack immediately when there is no original reminder`() {
    val viewModel = createViewModel()

    viewModel.deleteReminder(showMessage = true)

    assertEquals(BuildReminderViewModel.ViewModelEvent.MoveBack, viewModel.event.value?.peekContent())
    coVerify(exactly = 0) { deleteReminderUseCase(any()) }
  }

  @Test
  fun `deleteReminder deletes and posts MoveBack when showMessage is true`() =
    runTest {
      val reminder = reminderV2Fixture(uuId = "42")
      coEvery { reminderV2Repository.getById("42") } returns reminder
      coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())
      val viewModel = createViewModel(initialId = "42")

      viewModel.deleteReminder(showMessage = true)

      coVerify(exactly = 1) { deleteReminderUseCase(reminder) }
      assertEquals(BuildReminderViewModel.ViewModelEvent.MoveBack, viewModel.event.value?.peekContent())
    }

  @Test
  fun `deleteReminder does not emit an event when showMessage is false`() =
    runTest {
      val reminder = reminderV2Fixture(uuId = "42")
      coEvery { reminderV2Repository.getById("42") } returns reminder
      coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())
      val viewModel = createViewModel(initialId = "42")

      viewModel.deleteReminder(showMessage = false)

      coVerify(exactly = 1) { deleteReminderUseCase(reminder) }
      assertNull(viewModel.event.value?.peekContent())
    }

  @Test
  fun `onCleared always refreshes widgets and clears the selector items`() {
    val viewModel = createViewModel()
    selectorDialogDataHolder.selectorBuilderItems = listOf(mockk(relaxed = true))
    todoSeedHolder.pendingSeed = reminderV2Fixture()
    val store = ViewModelStore()
    store.put("build", viewModel)

    store.clear()

    verify(exactly = 1) { appWidgetUpdater.updateAllWidgets() }
    verify(exactly = 1) { appWidgetUpdater.updateCalendarWidget() }
    assertEquals(emptyList<Any>(), selectorDialogDataHolder.selectorBuilderItems)
    assertNull(todoSeedHolder.pendingSeed)
  }

  @Test
  fun `onCleared resumes the reminder when it was paused and not saving`() {
    val reminder = reminderV2Fixture(uuId = "42")
    coEvery { reminderV2Repository.getById("42") } returns reminder
    coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())
    val viewModel = createViewModel(initialId = "42")
    val store = ViewModelStore()
    store.put("build", viewModel)

    store.clear()

    coVerify(exactly = 1) { resumeReminderUseCase(match { it.uuId == "42" }) }
  }

  @Test
  fun `onCleared does not resume the reminder while a save is in flight`() =
    runTest {
      val reminder = reminderV2Fixture(uuId = "42")
      coEvery { reminderV2Repository.getById("42") } returns reminder
      coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Success(reminderV2Fixture(uuId = "42"))
      val viewModel = createViewModel(initialId = "42")
      viewModel.saveReminder(newId = false)
      val store = ViewModelStore()
      store.put("build", viewModel)

      store.clear()

      coVerify(exactly = 0) { resumeReminderUseCase(any()) }
    }

  @Test
  fun `onTagToggle attaches an unselected tag and schedules an upload of the tag assignments snapshot`() =
    runTest {
      coEvery { toggleTagAssignmentUseCase.invoke(any(), any(), any(), any()) } returns Unit
      val viewModel = createViewModel()

      viewModel.onTagToggle(TagChipState(id = "tag-1", name = "Work", color = Color.Unspecified))

      coVerify { toggleTagAssignmentUseCase.invoke(any(), any(), "tag-1", false) }
    }

  @Test
  fun `onIconSelected stores the chosen icon index in state`() {
    val viewModel = createViewModel()

    viewModel.onIconSelected(4)

    assertEquals(4, viewModel.state.value.iconIndex)
  }

  @Test
  fun `onIconSelected with null clears the chosen icon`() {
    val viewModel = createViewModel()
    viewModel.onIconSelected(4)

    viewModel.onIconSelected(null)

    assertNull(viewModel.state.value.iconIndex)
  }

  @Test
  fun `onColorSelected stores the chosen color index in state`() {
    val viewModel = createViewModel()

    viewModel.onColorSelected(6)

    assertEquals(6, viewModel.state.value.colorIndex)
  }

  @Test
  fun `onColorCleared resets the color index to null without touching the icon`() {
    val viewModel = createViewModel()
    viewModel.onIconSelected(4)
    viewModel.onColorSelected(6)

    viewModel.onColorCleared()

    assertNull(viewModel.state.value.colorIndex)
    assertEquals(4, viewModel.state.value.iconIndex)
  }

  @Test
  fun `saveReminder saves the chosen icon and color indices with a new reminder`() =
    runTest {
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Success(reminderV2Fixture(uuId = "new"))
      val viewModel = createViewModel()
      viewModel.onIconSelected(3)
      viewModel.onColorSelected(7)

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) {
        activateReminderUseCase(match { it.iconIndex == 3 && it.colorIndex == 7 }, startAnyway = true)
      }
    }

  @Test
  fun `saveReminder saves a cleared color as null`() =
    runTest {
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Success(reminderV2Fixture(uuId = "new"))
      val viewModel = createViewModel()
      viewModel.onColorSelected(7)
      viewModel.onColorCleared()

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) { activateReminderUseCase(match { it.colorIndex == null }, startAnyway = true) }
    }

  @Test
  fun `editing an existing reminder loads its icon and color indices into state`() {
    val reminder = reminderV2Fixture(uuId = "42").copy(iconIndex = 1, colorIndex = 2)
    coEvery { reminderV2Repository.getById("42") } returns reminder
    coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())

    val viewModel = createViewModel(initialId = "42")

    assertEquals(1, viewModel.state.value.iconIndex)
    assertEquals(2, viewModel.state.value.colorIndex)
  }

  @Test
  fun `saving an edited reminder keeps the loaded icon and color indices`() =
    runTest {
      val reminder = reminderV2Fixture(uuId = "42").copy(iconIndex = 1, colorIndex = 2)
      coEvery { reminderV2Repository.getById("42") } returns reminder
      coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Success(reminderV2Fixture(uuId = "42"))
      val viewModel = createViewModel(initialId = "42")

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) {
        activateReminderUseCase(match { it.iconIndex == 1 && it.colorIndex == 2 }, startAnyway = true)
      }
    }

  @Test
  fun `extending a todo seed carries its icon and color indices into state`() {
    val seed = reminderV2Fixture(uuId = "todo-1").copy(iconIndex = 5, colorIndex = 9)
    todoSeedHolder.pendingSeed = seed
    coEvery { reminderToBiDecomposer(seed) } returns listOf(summaryItem())

    val viewModel = createViewModel(initialId = "todo-1", seedFromTodoEdit = true, isEditingExtend = true)

    assertEquals(5, viewModel.state.value.iconIndex)
    assertEquals(9, viewModel.state.value.colorIndex)
  }

  @Test
  fun `onStartAfterClick loads candidates for the reminder being built into state`() =
    runTest {
      coEvery { findStartAfterCandidatesUseCase(any()) } returns
        listOf(reminderV2Fixture(uuId = "a").copy(summary = "Take pills"))
      val viewModel = createViewModel()

      viewModel.onStartAfterClick()

      assertEquals(listOf(UiStartAfterCandidate("a", "Take pills")), viewModel.state.value.startAfterCandidates)
    }

  @Test
  fun `onStartAfterSelected stores the predecessor and closes the picker`() {
    val viewModel = createViewModel()

    viewModel.onStartAfterSelected(UiStartAfterCandidate("a", "Take pills"))

    assertEquals("a", viewModel.state.value.startAfterReminderId)
    assertEquals("Take pills", viewModel.state.value.startAfterTitle)
    assertNull(viewModel.state.value.startAfterCandidates)
  }

  @Test
  fun `onStartAfterCleared removes the predecessor`() {
    val viewModel = createViewModel()
    viewModel.onStartAfterSelected(UiStartAfterCandidate("a", "Take pills"))

    viewModel.onStartAfterCleared()

    assertNull(viewModel.state.value.startAfterReminderId)
    assertNull(viewModel.state.value.startAfterTitle)
  }

  @Test
  fun `saveReminder saves the chosen predecessor with the reminder`() =
    runTest {
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Success(reminderV2Fixture(uuId = "new"))
      val viewModel = createViewModel()
      viewModel.onStartAfterSelected(UiStartAfterCandidate("a", "Take pills"))

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) { activateReminderUseCase(match { it.startAfterReminderId == "a" }, startAnyway = true) }
    }

  @Test
  fun `saveReminder shows an error and does not save when the predecessor would create a cycle`() =
    runTest {
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Success(reminderV2Fixture(uuId = "new"))
      coEvery { resolveChainedStartUseCase.wouldCreateCycle("new", "a") } returns true
      val viewModel = createViewModel()
      viewModel.onStartAfterSelected(UiStartAfterCandidate("a", "Take pills"))

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 0) { activateReminderUseCase(any(), any(), any()) }
      assertEquals(
        BuildReminderViewModel.ViewModelEvent.ShowMessage(R.string.builder_error_start_after_cycle),
        viewModel.event.value?.peekContent(),
      )
    }

  @Test
  fun `editing a waiting reminder loads its predecessor title into state`() {
    val waiting = reminderV2Fixture(uuId = "42").copy(startAfterReminderId = "a")
    coEvery { reminderV2Repository.getById("42") } returns waiting
    coEvery { reminderV2Repository.getById("a") } returns reminderV2Fixture(uuId = "a").copy(summary = "Take pills")
    coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())

    val viewModel = createViewModel(initialId = "42")

    assertEquals("a", viewModel.state.value.startAfterReminderId)
    assertEquals("Take pills", viewModel.state.value.startAfterTitle)
  }

  @Test
  fun `editing a reminder whose predecessor is gone starts with no link`() {
    val waiting = reminderV2Fixture(uuId = "42").copy(startAfterReminderId = "gone")
    coEvery { reminderV2Repository.getById("42") } returns waiting
    coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())

    val viewModel = createViewModel(initialId = "42")

    assertNull(viewModel.state.value.startAfterReminderId)
  }

  @Test
  fun `canShowLiveUpdate is true on API 36 when a countdown builder item is present`() {
    val countdownItem = mockk<BuilderItem<*>>(relaxed = true) {
      every { biType } returns BiType.COUNTDOWN_TIMER
    }
    every { builderItemsLogic.getUsed() } returns listOf(countdownItem)

    val viewModel = createViewModel(sdkIntProvider = { 36 })

    assertTrue(viewModel.state.value.canShowLiveUpdate)
  }

  @Test
  fun `canShowLiveUpdate is false on API 35 even when a countdown builder item is present`() {
    val countdownItem = mockk<BuilderItem<*>>(relaxed = true) {
      every { biType } returns BiType.COUNTDOWN_TIMER
    }
    every { builderItemsLogic.getUsed() } returns listOf(countdownItem)

    val viewModel = createViewModel(sdkIntProvider = { 35 })

    assertFalse(viewModel.state.value.canShowLiveUpdate)
  }

  @Test
  fun `canShowLiveUpdate is false on API 36 when no countdown builder item is present`() {
    every { builderItemsLogic.getUsed() } returns listOf(summaryItem())

    val viewModel = createViewModel(sdkIntProvider = { 36 })

    assertFalse(viewModel.state.value.canShowLiveUpdate)
  }

  @Test
  fun `onLiveUpdateChange emits OpenPromotedNotificationSettings on API 36 when promoted notifications are disallowed`() {
    val viewModel = createViewModel(sdkIntProvider = { 36 }, canPostPromotedProvider = { false })

    viewModel.onLiveUpdateChange(true)

    assertTrue(viewModel.state.value.liveUpdateChecked)
    assertEquals(
      BuildReminderViewModel.ViewModelEvent.OpenPromotedNotificationSettings,
      viewModel.event.value?.peekContent(),
    )
  }

  @Test
  fun `onLiveUpdateChange does not emit OpenPromotedNotificationSettings when promoted notifications are already allowed`() {
    val viewModel = createViewModel(sdkIntProvider = { 36 }, canPostPromotedProvider = { true })

    viewModel.onLiveUpdateChange(true)

    assertTrue(viewModel.state.value.liveUpdateChecked)
    assertNull(viewModel.event.value)
  }

  @Test
  fun `onLiveUpdateChange does not emit OpenPromotedNotificationSettings when unchecked`() {
    val viewModel = createViewModel(sdkIntProvider = { 36 }, canPostPromotedProvider = { false })

    viewModel.onLiveUpdateChange(false)

    assertFalse(viewModel.state.value.liveUpdateChecked)
    assertNull(viewModel.event.value)
  }

  @Test
  fun `saveReminder persists liveUpdateEnabled true for countdown reminders`() =
    runTest {
      val countdownV2 = reminderV2Fixture(uuId = "cd-1").copy(
        recurrence = RecurrenceRule.Countdown(after = 600_000L),
      )
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Success(countdownV2)
      val viewModel = createViewModel(sdkIntProvider = { 36 }, canPostPromotedProvider = { true })
      viewModel.onLiveUpdateChange(true)

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) {
        activateReminderUseCase(match { it.liveUpdateEnabled }, startAnyway = true)
      }
    }

  @Test
  fun `saveReminder forces liveUpdateEnabled false for non-countdown reminders`() =
    runTest {
      every { biToReminderAdapter(any(), any(), any()) } returns
        BiToReminderAdapter.BuildResult.Success(reminderV2Fixture(uuId = "once-1"))
      val viewModel = createViewModel(sdkIntProvider = { 36 }, canPostPromotedProvider = { true })
      viewModel.onLiveUpdateChange(true)

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) {
        activateReminderUseCase(match { !it.liveUpdateEnabled }, startAnyway = true)
      }
    }

  @Test
  fun `editing an existing countdown reminder loads its liveUpdateEnabled flag into state`() {
    val reminder = reminderV2Fixture(uuId = "42").copy(
      recurrence = RecurrenceRule.Countdown(after = 600_000L),
      liveUpdateEnabled = true,
    )
    coEvery { reminderV2Repository.getById("42") } returns reminder
    coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())

    val viewModel = createViewModel(initialId = "42", sdkIntProvider = { 36 })

    assertTrue(viewModel.state.value.liveUpdateChecked)
  }

  @Test
  fun `saving an edited weekly reminder keeps its repeat interval`() =
    runTest {
      val weekdaysItem = weekdaysItem()
      val viewModel = editWeeklyReminder(repeatInterval = 2, decomposedInto = weekdaysItem)
      every { builderItemsLogic.getUsed() } returns listOf(weekdaysItem)

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) {
        activateReminderUseCase(
          match { (it.recurrence as RecurrenceRule.Weekly).repeatInterval == 2L },
          startAnyway = true,
        )
      }
    }

  @Test
  fun `replacing the weekdays item drops the edited reminder's repeat interval`() =
    runTest {
      val viewModel = editWeeklyReminder(repeatInterval = 2, decomposedInto = weekdaysItem())
      every { builderItemsLogic.getUsed() } returns listOf(weekdaysItem())

      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) {
        activateReminderUseCase(
          match { (it.recurrence as RecurrenceRule.Weekly).repeatInterval == 1L },
          startAnyway = true,
        )
      }
    }

  private fun weekdaysItem() =
    DaysOfWeekBuilderItem(title = "w", description = null, weekdayArrayFormatter = mockk(relaxed = true))

  private fun editWeeklyReminder(
    repeatInterval: Long,
    decomposedInto: DaysOfWeekBuilderItem,
  ): BuildReminderViewModel {
    val weekdays = listOf(0, 1, 0, 0, 0, 0, 0)
    val reminder =
      reminderV2Fixture(uuId = "42")
        .copy(recurrence = RecurrenceRule.Weekly(weekdays = weekdays, repeatInterval = repeatInterval))
    coEvery { reminderV2Repository.getById("42") } returns reminder
    coEvery { reminderToBiDecomposer(any()) } returns listOf(decomposedInto)
    every { biToReminderAdapter(any(), any(), any()) } returns
      BiToReminderAdapter.BuildResult.Success(reminder.copy(recurrence = RecurrenceRule.Weekly(weekdays)))
    return createViewModel(initialId = "42")
  }

  @Test
  fun `init with an id deep link keeps repeat-from-completion on the edited reminder`() {
    val reminder = ReminderV2(
      uuId = "42",
      recurrence = RecurrenceRule.Daily(repeatInterval = DAY_MILLIS, repeatFromCompletion = true),
      schedule = ReminderSchedule(startDateTime = LocalDateTime.now()),
    )
    coEvery { reminderV2Repository.getById("42") } returns reminder
    coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())

    val viewModel = createViewModel(initialId = "42")

    assertTrue(viewModel.state.value.repeatFromCompletion)
  }

  @Test
  fun `init with an id deep link leaves repeat-from-completion off for a scheduled-date reminder`() {
    val reminder = ReminderV2(
      uuId = "42",
      recurrence = RecurrenceRule.Daily(repeatInterval = DAY_MILLIS),
      schedule = ReminderSchedule(startDateTime = LocalDateTime.now()),
    )
    coEvery { reminderV2Repository.getById("42") } returns reminder
    coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())

    val viewModel = createViewModel(initialId = "42")

    assertFalse(viewModel.state.value.repeatFromCompletion)
  }

  @Test
  fun `init with a quick-add deep link carries repeat-from-completion into the builder state`() {
    val quickAdd =
      BuildReminderNavKey.Main.QuickAddDeepLink(
        startDateTimeMillis = 1000L,
        recurrenceType = BuildReminderNavKey.Main.QuickAddDeepLink.RecurrenceType.DAILY,
        interval = 3 * DAY_MILLIS,
        repeatFromCompletion = true,
      )
    val localDateTime = LocalDateTime.of(2025, 1, 1, 9, 0)
    every { dateTimeManager.fromMillis(1000L) } returns localDateTime
    every { dateTimeManager.localToUtc(localDateTime) } returns localDateTime
    coEvery { reminderToBiDecomposer(any()) } returns listOf(summaryItem())

    val viewModel = createViewModel(deepLinkQuickAdd = quickAdd)

    assertTrue(viewModel.state.value.repeatFromCompletion)
  }

  @Test
  fun `saveReminder marks the saved daily reminder as repeating from completion when the builder selects it`() =
    runTest {
      val built = ReminderV2(
        uuId = "new",
        recurrence = RecurrenceRule.Daily(repeatInterval = DAY_MILLIS),
        schedule = ReminderSchedule(startDateTime = LocalDateTime.now()),
      )
      every { biToReminderAdapter(any(), any(), any()) } returns BiToReminderAdapter.BuildResult.Success(built)
      val viewModel = createViewModel()

      viewModel.onRepeatFromCompletionChange(true)
      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) {
        activateReminderUseCase(
          match { (it.recurrence as? RecurrenceRule.Daily)?.repeatFromCompletion == true },
          startAnyway = true,
        )
      }
    }

  @Test
  fun `saveReminder does not mark a one-time reminder as repeating from completion`() =
    runTest {
      val built = reminderV2Fixture(uuId = "new")
      every { biToReminderAdapter(any(), any(), any()) } returns BiToReminderAdapter.BuildResult.Success(built)
      val viewModel = createViewModel()

      viewModel.onRepeatFromCompletionChange(true)
      viewModel.saveReminder(newId = false)

      coVerify(exactly = 1) {
        activateReminderUseCase(match { it.recurrence == RecurrenceRule.Once }, startAnyway = true)
      }
    }

  private companion object {
    const val DAY_MILLIS = 24 * 60 * 60 * 1000L
  }
}
