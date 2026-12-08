package com.elementary.tasks.navigation

import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.elementary.tasks.AdsProvider
import com.elementary.tasks.R
import com.github.naz013.feature.birthday.BirthdaysNavKey
import com.github.naz013.feature.calendar.monthview.CalendarNavKey
import com.github.naz013.feature.calendar.preview.GoogleCalendarEventPreviewNavKey
import com.elementary.tasks.core.os.ContextSwitcher
import com.github.naz013.feature.googletask.GoogleTasksNavKey
import com.github.naz013.feature.habit.HabitNavKey
import com.github.naz013.group.GroupsNavKey
import com.elementary.tasks.navigation.nav3.AppNavGraph
import com.github.naz013.feature.note.NotesNavKey
import com.github.naz013.feature.places.PlacesNavKey
import com.github.naz013.feature.pomodoro.PomodoroNavKey
import com.github.naz013.feature.reminder.build.BuildReminderNavKey
import com.github.naz013.feature.reminder.preview.ReminderPreviewNavKey
import com.github.naz013.feature.reminder.quickadd.QuickAddNavKey
import com.github.naz013.feature.routine.RoutineNavKey
import com.github.naz013.feature.settings.SettingsNavKey
import com.github.naz013.feature.settings.export.work.BackupSettingsTask
import com.elementary.tasks.splash.ShortcutDestination
import com.github.naz013.feature.common.android.readParcelable
import com.github.naz013.logging.Logger
import com.github.naz013.navigation.DayViewScreen
import com.github.naz013.navigation.ViewGoogleCalendarEventScreen
import com.github.naz013.navigation.DeepLinkDestination
import com.github.naz013.navigation.EditBirthdayScreen
import com.github.naz013.navigation.EditGoogleTaskScreen
import com.github.naz013.navigation.EditGroupScreen
import com.github.naz013.navigation.EditNoteScreen
import com.github.naz013.navigation.EditPlaceScreen
import com.github.naz013.navigation.EditReminderScreen
import com.github.naz013.navigation.SettingsScreen
import com.github.naz013.navigation.ViewBirthdayScreen
import com.github.naz013.navigation.ViewGoogleTaskScreen
import com.github.naz013.navigation.StartRoutineScreen
import com.github.naz013.navigation.ViewHabitScreen
import com.github.naz013.navigation.ViewNoteScreen
import com.github.naz013.navigation.ViewReminderScreen
import com.github.naz013.platform.BuildInfo
import com.github.naz013.ui.common.compose.BaseAuthActivity
import com.github.naz013.ui.common.compose.composeView
import com.github.naz013.ui.common.compose.foundation.InAppAlertBanner
import com.github.naz013.ui.common.icon.DrawableCatalog
import com.github.naz013.ui.common.login.LoginApi
import com.github.naz013.workapi.NetworkRequirement
import com.github.naz013.workapi.WorkRequest
import com.github.naz013.workapi.WorkScheduler
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

class BottomNavActivity : BaseAuthActivity() {
  private val workScheduler by inject<WorkScheduler>()
  private val contextSwitcher by inject<ContextSwitcher>()
  private val initViewModel by viewModel<BottomNavInitViewModel>()
  private val inAppAlertViewModel by viewModel<InAppAlertViewModel>()
  private val shortcutsViewModel by viewModel<AppShortcutsViewModel>()
  private val buildInfo by inject<BuildInfo>()

  private val shortcutRoutineId: String? by lazy {
    ShortcutDestination.getRoutineId(intent.extras)
  }

  private val adsProvider = AdsProvider()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    contextSwitcher.switchContext(this)

    enableEdgeToEdge()
    Logger.i(TAG, "Starting with action: ${intent.action}")
    Logger.i(TAG, "Starting with data: ${intent.data}")
    Logger.i(TAG, "Starting with extras: ${intent.extras?.keySet()?.toList()}")

    composeView {
      val initState by initViewModel.state.collectAsStateWithLifecycle()
      val readyState = initState as? BottomNavInitState.Ready
      val routineExists by produceState<Boolean?>(initialValue = if (shortcutRoutineId == null) true else null) {
        shortcutRoutineId?.let { value = shortcutsViewModel.isRoutineKnown(it) }
      }

      if (readyState?.requiresLogin == true) {
        LaunchedEffect(Unit) {
          startActivity(LoginApi.authIntent(this@BottomNavActivity, isBack = false))
          finish()
        }
      }

      // Keeps the animated splash on screen through Loading and the brief requiresLogin ->
      // finish() window, then crossfades into AppNavGraph once home is actually ready to show.
      Crossfade(targetState = readyState != null && !readyState.requiresLogin && routineExists != null, label = "bottomNavSplash") { showHome ->
        if (showHome) {
          LaunchedEffect(Unit) {
            enableShortcuts()
          }
          Box {
            AppNavGraph(
              initialKeys = resolveInitialNavKeys(routineExists == true),
              shouldShowOnboarding = readyState?.shouldShowOnboarding == true,
            )
            val alertState by inAppAlertViewModel.state.collectAsStateWithLifecycle()
            InAppAlertBanner(
              modifier = Modifier.align(Alignment.TopCenter),
              state = alertState,
            )
          }
        } else {
          BottomNavSplashScreen()
        }
      }
    }

    adsProvider.showConsentMessage(this)
  }

  private fun enableShortcuts() {
    val shortcutManager = getSystemService(ShortcutManager::class.java) ?: return
    lifecycleScope.launch {
      shortcutsViewModel
        .observeShortcuts(shortcutManager.maxShortcutCountPerActivity)
        .collect { specs ->
          runCatching {
            shortcutManager.dynamicShortcuts = specs.map { createShortcutInfo(it) }
          }.onFailure { Logger.e(TAG, "Failed to set shortcuts", it) }
        }
    }
  }

  private fun createShortcutInfo(spec: AppShortcutSpec): ShortcutInfo {
    val bundle =
      if (spec.routineId != null) {
        ShortcutDestination.createRoutineBundle(spec.routineId)
      } else {
        ShortcutDestination.createBundle(shortcut = spec.type)
      }
    val (shortLabel, longLabel) = shortcutLabels(spec)
    return ShortcutInfo
      .Builder(this, spec.id)
      .setShortLabel(shortLabel)
      .setLongLabel(longLabel)
      .setIcon(Icon.createWithResource(this, shortcutIcon(spec.type)))
      .setIntents(
        arrayOf(
          Intent(Intent.ACTION_MAIN)
            .setClass(this, BottomNavActivity::class.java)
            .putExtras(bundle),
        ),
      ).build()
  }

  private fun shortcutLabels(spec: AppShortcutSpec): Pair<String, String> =
    when (spec.type) {
      ShortcutDestination.Shortcut.Reminder -> getString(R.string.add_reminder_menu).let { it to it }
      ShortcutDestination.Shortcut.Note -> getString(R.string.add_note).let { it to it }
      ShortcutDestination.Shortcut.GoogleTask -> getString(R.string.add_google_task).let { it to it }
      ShortcutDestination.Shortcut.QuickAdd -> getString(R.string.shortcut_quick_add).let { it to it }
      ShortcutDestination.Shortcut.StartFocus -> getString(R.string.shortcut_start_focus).let { it to it }
      ShortcutDestination.Shortcut.Routine -> {
        val title = spec.routineTitle.orEmpty()
        title to getString(R.string.shortcut_start_routine, title)
      }
    }

  private fun shortcutIcon(type: ShortcutDestination.Shortcut): Int =
    when (type) {
      ShortcutDestination.Shortcut.Reminder -> DrawableCatalog.Shortcut.AddReminder
      ShortcutDestination.Shortcut.Note -> DrawableCatalog.Shortcut.AddNote
      ShortcutDestination.Shortcut.GoogleTask -> DrawableCatalog.Shortcut.AddGoogleTask
      ShortcutDestination.Shortcut.QuickAdd -> DrawableCatalog.Shortcut.QuickAdd
      ShortcutDestination.Shortcut.StartFocus -> DrawableCatalog.Shortcut.StartFocus
      ShortcutDestination.Shortcut.Routine -> DrawableCatalog.Shortcut.Routine
    }

  /**
   * Resolves an incoming deep link / app shortcut to typed Nav3 keys, seeded straight into
   * [AppNavGraph]'s initial backstack. Every [com.github.naz013.navigation.DeepLinkDestination] and [com.elementary.tasks.splash.ShortcutDestination] now
   * resolves to a typed `NavKey` here - there is no longer a legacy Fragment graph to fall back to.
   */
  private fun resolveInitialNavKeys(routineExists: Boolean): List<NavKey> {
    if (intent.action == Intent.ACTION_VIEW) {
      intent.setExtrasClassLoader(DeepLinkDestination::class.java.classLoader)
      val deepLinkDestination =
        intent.readParcelable(DeepLinkDestination.KEY, DeepLinkDestination::class.java)
      when (deepLinkDestination) {
        is ViewNoteScreen -> {
          val id = deepLinkDestination.id
          return if (id != null) {
            listOf(NotesNavKey.List, NotesNavKey.Preview(id))
          } else {
            listOf(NotesNavKey.List)
          }
        }

        is EditNoteScreen ->
          return listOf(
            NotesNavKey.List,
            NotesNavKey.Edit(
              id = deepLinkDestination.id,
              fromIntentData = deepLinkDestination.fromIntentData,
              sharedText = deepLinkDestination.sharedText,
              sharedImageUris = deepLinkDestination.sharedImageUris,
            ),
          )

        is EditGroupScreen ->
          return listOf(
            GroupsNavKey.List,
            GroupsNavKey.Edit(id = deepLinkDestination.id ?: "", fromIntentData = deepLinkDestination.fromIntentData),
          )

        is EditPlaceScreen ->
          return listOf(
            PlacesNavKey.List,
            PlacesNavKey.Edit(id = deepLinkDestination.id ?: "", fromIntentData = deepLinkDestination.fromIntentData),
          )

        is EditBirthdayScreen ->
          return listOf(
            BirthdaysNavKey.Edit(
              id = deepLinkDestination.id ?: "",
              fromIntentData = deepLinkDestination.fromIntentData,
            ),
          )

        is ViewBirthdayScreen -> {
          val id = deepLinkDestination.id
          return if (id != null) {
            listOf(BirthdaysNavKey.Preview(id))
          } else {
            listOf(BirthdaysNavKey.Edit())
          }
        }

        is EditGoogleTaskScreen -> {
          return listOf(GoogleTasksNavKey.List, GoogleTasksNavKey.TaskEdit())
        }

        is ViewGoogleTaskScreen -> {
          val id = deepLinkDestination.id
          return if (id != null) {
            listOf(GoogleTasksNavKey.List, GoogleTasksNavKey.TaskPreview(id))
          } else {
            listOf(GoogleTasksNavKey.List)
          }
        }

        is EditReminderScreen ->
          return listOf(
            BuildReminderNavKey.Main(
              fromIntentItem = deepLinkDestination.fromIntentItem,
              deepLinkText = deepLinkDestination.deepLinkText,
              deepLinkSubject = deepLinkDestination.deepLinkSubject,
            ),
          )

        is ViewReminderScreen -> {
          val id = deepLinkDestination.id
          return if (id != null) listOf(ReminderPreviewNavKey.Preview(id)) else emptyList()
        }

        is ViewHabitScreen -> {
          val id = deepLinkDestination.id
          return if (id != null) listOf(HabitNavKey.List, HabitNavKey.Preview(id)) else listOf(HabitNavKey.List)
        }

        is StartRoutineScreen -> {
          val id = deepLinkDestination.id
          return if (id != null) listOf(RoutineNavKey.List, RoutineNavKey.Execute(id)) else listOf(RoutineNavKey.List)
        }

        is DayViewScreen ->
          return listOf(CalendarNavKey.DayAt(deepLinkDestination.dateMillis))

        is ViewGoogleCalendarEventScreen -> {
          val id = deepLinkDestination.id
          return if (id != null) listOf(GoogleCalendarEventPreviewNavKey.Preview(id)) else emptyList()
        }

        is SettingsScreen -> return listOf(SettingsNavKey.Hub)

        else -> return emptyList()
      }
    } else if (ShortcutDestination.hasShortcut(intent.extras)) {
      return ShortcutRouteResolver.resolve(
        shortcut = ShortcutDestination.getShortcut(intent.extras),
        routineId = shortcutRoutineId,
        isPro = buildInfo.isPro,
        routineExists = routineExists,
      )
    }
    return emptyList()
  }

  override fun onDestroy() {
    super.onDestroy()
    workScheduler.enqueue(
      WorkRequest(
        taskKey = BackupSettingsTask.TASK_KEY,
        tag = BackupSettingsTask.TASK_KEY,
        networkRequirement = NetworkRequirement.UNMETERED,
        requiresBatteryNotLow = true,
      ),
    )
  }

  /**
   * [AppNavGraph]'s [androidx.navigation3.ui.NavDisplay] handles back press internally (its own
   * `onBack` pops the outer Nav3 backstack, with predictive-back support built in) whenever there's
   * more than one entry on the stack - this only actually fires once that backstack has bottomed
   * out, so there's nothing left to do but exit.
   */
  override fun handleBackPress(): Boolean {
    finishAffinity()
    return true
  }

  companion object {
    private const val TAG = "BottomNavActivity"
  }
}
