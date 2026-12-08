# Feature Proposals & Competitive Gap Analysis

> **Scope:** Actionable feature proposals to expand **Reminder**'s functionality and close gaps relative to leading Play Store and App Store productivity apps.
> **Hard constraint:** Every proposal is **100% local / on-device** (or uses existing client-side Android APIs and user-owned cloud storage). Nothing here requires a backend server, custom API endpoints, or user accounts.

---

## 1. Competitive Landscape & Reminder's Positioning

Reminder already has an unusually deep local-first feature set compared to most Android reminder apps: rich scheduling (`Once`, `Daily`, `Weekly`, `Monthly`, `RelativeMonthly`, `Yearly`, `Countdown`, `ICalendar` RRULE, fixed/floating time zones), GPS location triggers, chained reminders, critical DND-bypassing alarms, cross-entity tags, local workflow automation, routines with a guided focus runner, habits, Pomodoro, Markdown/versioned notes, birthdays, Wear OS, Gemini AppFunctions, and AES-256-GCM local encrypted backups.

Comparing Reminder against top Play Store and App Store apps (**TickTick**, **Todoist**, **Apple Reminders**, **Microsoft To Do**, **Things 3**, **Due**, **Tasks.org**, **Structured**, **Any.do**, **HabitNow**, **BZ Reminder**, **Alarmed**) highlights where Reminder already leads and where clear, server-free gaps remain:

| Competitor | Platform | Standout Local-Capable Strengths | Gap in Reminder Today |
|---|---|---|---|
| **Tasks.org** | Android | Repeat-after-completion, Tasker inbound intents, custom saved filters, local-first backups | No completion-based recurrence, no custom Smart Lists, no scheduled local backup |
| **TickTick** | Android / iOS | Eisenhower Matrix, custom Smart Lists, multiple alerts per task, Pomodoro + white noise + task linking, Countdown milestones | Single `remindBefore`, no Matrix view, Pomodoro isn't linked to reminders or ambient audio, no Countdown tracker |
| **Apple Reminders** | iOS | Auto-categorized grocery lists, inline subtasks, Urgent full-screen alarm, Smart Lists, Recently Deleted bin | Recurring `shoppingItems` don't auto-reset, no grocery sections, no Trash/Recycle Bin |
| **Due** | iOS | Relentless auto-snooze, 12 customizable one-tap quick-reschedule presets | Snooze presets are less frictionless; no quick-reschedule grid on alerts/swipes |
| **Microsoft To Do / Any.do** | Android / iOS | "My Day" fresh daily focus list, "Moment" morning review & overdue triage | Smart Lists show overdue items, but there is no guided daily planning / bulk overdue triage ritual |
| **Structured** | iOS / Android | Visual time-blocking with task duration, "Replan" overdue helper, routine schedule alerts | `TimelineScreen` exists, but reminders have no estimated duration or drag-to-time-block from an inbox; routines have no scheduled trigger notifications |
| **Things 3** | iOS | "This Evening" bucket, repeating task templates, effortless keyboard/gesture capture | No "This Evening" split, no reusable Reminder/Checklist templates |
| **HabitNow / Loop** | Android | Specific-weekday habits, Quit/avoidance habits, Streak Freeze / Skip Day | `Habit` only supports `DAILY`/`WEEKLY`, has no quit mode, no streak freeze, and no tags |

---

## 2. Prioritized Feature Proposals

### Theme 1: Core Reminder Scheduling & Alerts

#### 1. Repeat-After-Completion Recurrence ("Every! X Days")
- **Inspired by:** Tasks.org, Todoist (`every!`), Things 3, TickTick.
- **Current gap:** Every `RecurrenceRule` variant (`Daily`, `Weekly`, `Monthly`, `RelativeMonthly`, `Yearly`, `ICalendar`) computes the next occurrence strictly from the *scheduled* `eventDateTime`. For real-life chores (water plants, change air filter, haircut, take car for service, pay variable bills), completing a task 3 days late immediately schedules the next one too soon.
- **Proposed local-only design:**
  - Add a recurrence mode flag (e.g., `repeatFromCompletion: Boolean = false`) on `RecurrenceRule.Daily` / `Weekly` / `Monthly` / `Yearly` (or a dedicated `AfterCompletion(intervalMillis / unit)` variant).
  - When completing a reminder (`CompleteReminderUseCase`), compute the next `eventDateTime` from `now` instead of the prior `eventDateTime`, preserving the user's preferred wall-clock time-of-day if configured.
  - Extend `logic-quickadd` NLP to parse phrases like `"every 3 days after completion"` or `"every! 2 weeks"`.
- **Modules & backup impact:** `core:domain` (`RecurrenceRule`), `logic:logic-reminder` (strategies & `CompleteReminderUseCase`), `feature:feature-reminder`, `logic:logic-quickadd`. Requires `@SerializedName` with default `false` so existing Room rows and `*Json` backups remain 100% backward-compatible.
- **Effort:** Medium | **Impact:** High

#### 2. Multiple Alerts per Reminder
- **Inspired by:** TickTick, Apple Reminders, Google Calendar.
- **Current gap:** `NotificationSettings.remindBefore: Long` supports only a single pre-reminder offset. Users cannot set both *"1 day before"* and *"30 minutes before"* and *"at event time"* on important appointments, flights, or bills.
- **Proposed local-only design:**
  - Add `additionalAlerts: List<Long>` (offset millis before `eventDateTime`, capped e.g. at 5) alongside the existing `remindBefore` (or migrate to a list with backward-compatible fallback).
  - Schedule sequential `AlarmManager` alarms via `JobScheduler` (scheduling the next pending alert offset on fire, avoiding extra alarm slots).
  - Provide quick chips in the builder: *At time*, *10m before*, *30m before*, *1h before*, *1 day before*, *Custom*.
- **Modules & backup impact:** `core:domain` (`ReminderV2` / `NotificationSettings`), `data:repository`, `data:files-api` + `data:files` (`DataConverterImpl`), `logic:logic-reminder`, `app` (`JobScheduler`), `feature:feature-reminder`.
- **Effort:** Medium | **Impact:** High

#### 3. Smart Snooze Extensions (Weekend/Next-Week Presets, List Quick-Reschedule & Wear OS)
- **Inspired by:** Due (12 quick-access times), TickTick, Gmail.
- **Already implemented:** `SnoozePresetType` (`MINUTES_15`, `HOUR_1`, `HOURS_3`, `THIS_EVENING`, `TOMORROW_MORNING`), `SnoozePresetResolver`, `SnoozePickerScreen` / `SnoozePickerActivity`, and `SnoozePresetsSettingsScreen` (custom Morning/Evening times) already exist in `logic:logic-reminder` and `feature:feature-reminder`.
- **Remaining gap:** No `THIS_WEEKEND` / `NEXT_WEEK` presets, and `SnoozePicker` is not yet exposed as a one-tap quick-reschedule action from Home/Agenda list swipes or Wear OS.
- **Proposed local-only design:**
  - Extend `SnoozePresetType` and `SnoozePresetsSettingsScreen` with `THIS_WEEKEND` and `NEXT_WEEK` presets plus computed target-time previews on chips.
  - Surface `SnoozePicker` directly from Home/Agenda reminder swipes/overflow menus and Wear OS quick actions.
- **Modules & backup impact:** `logic:logic-reminder`, `feature:feature-reminder`, `feature:feature-home`, `feature:feature-agenda`, `wear:wear-app`.
- **Effort:** Small | **Impact:** Medium-High

#### 4. Recurring Checklist Auto-Reset & Smart Grocery Sections
- **Inspired by:** Apple Reminders (Groceries list type), TickTick.
- **Current gap:** `docs/routines.md` §1 explicitly notes that `ReminderV2.shoppingItems: List<ShopItemV2>` keeps `isChecked = true` across recurring occurrences, forcing users to manually uncheck every item on repeating shopping/packing reminders. Items are also a flat list with no section grouping.
- **Proposed local-only design:**
  - Add an opt-in **"Reset checklist on repeat"** toggle on reminders with `shoppingItems` (`resetChecklistOnRepeat: Boolean = false`); `CompleteReminderUseCase` unchecks all items when advancing to the next occurrence.
  - Add optional **sections** (e.g., `section: String?` on `ShopItemV2`) plus a lightweight offline keyword dictionary (bundled local JSON/resource) to auto-group common grocery items (*Produce, Dairy, Bakery, Pantry, Household*) with local learning when the user moves an item to another section.
- **Modules & backup impact:** `core:domain` (`ReminderV2`, `ShopItemV2`), `data:repository`, `data:files-api` + `data:files`, `logic:logic-reminder`, `feature:feature-reminder`.
- **Effort:** Medium | **Impact:** Medium-High

#### 5. Reusable Reminder & Checklist Templates (Blueprints)
- **Inspired by:** Todoist, TickTick, Apple Reminders, Things 3.
- **Current gap:** The app has `RecurPreset` (for RRULEs) and `WorkflowTemplate`, but no way to save a full reminder configuration (title, group, tags, priority, critical mode, notification override, location, and pre-filled `shoppingItems` checklist) as a reusable template (e.g., *"Travel Packing List"*, *"Doctor Visit"*, *"Weekly Grocery Run"*).
- **Proposed local-only design:**
  - Add a `ReminderTemplate` domain model (or flag/table reusing `ReminderV2` fields) accessible from the FAB / Builder overflow menu ("Save as template" / "New from template").
  - Include 6–8 curated built-in offline templates (Packing, Weekly Review, Medication, Bill Payment, Grocery Run, Trip Prep).
- **Modules & backup impact:** `core:domain`, `data:repository-api` + `data:repository`, `data:files-api` + `data:files` (optional backup), `feature:feature-reminder`.
- **Effort:** Medium | **Impact:** Medium

---

### Theme 2: Daily Planning, Triage & Prioritization Views

#### 6. Overdue Triage ("Replan") & "This Evening" Daily Split
- **Inspired by:** Microsoft To Do ("My Day"), Any.do ("Moment"), Structured ("Replan"), Things 3 ("This Evening").
- **Already implemented:** `data:digest` (`DailyDigestTask`) already delivers a scheduled morning digest notification.
- **Remaining gap:** Overdue reminders still accumulate in lists without a dedicated bulk triage flow, and Home/Agenda do not split daytime tasks from *"This Evening"*.
- **Proposed local-only design:**
  - **Overdue Triage Sheet ("Replan"):** One-tap banner on Home/Agenda whenever overdue reminders exist, letting users swipe or tap per-item (`Today`, `This Evening`, `Tomorrow`, `Next Week`, `Complete`, `Archive`) or **"Move all overdue to Today"**.
  - **Deep-link from Daily Digest:** Tapping the morning digest opens the Daily Planning / Triage view directly when overdue items exist.
  - **"This Evening" bucket:** Optional split on Home/Agenda for tasks scheduled at or after the user's configured evening hour (`SnoozePresetsSettings` evening time).
- **Modules & backup impact:** `feature:feature-home`, `feature:feature-agenda`, `logic:logic-reminder`, `data:digest`, `core:preferences`. No schema change required.
- **Effort:** Medium | **Impact:** High

#### 7. Interactive Eisenhower Matrix Enhancements (Cross-Quadrant Move & Custom Threshold)
- **Inspired by:** TickTick.
- **Already implemented:** A read-oriented Eisenhower Matrix (`EisenhowerQuadrant`: `DO_FIRST`, `SCHEDULE`, `DELEGATE`, `SOMEDAY`; `MatrixClassifier`) already exists inside `feature:feature-agenda` (`AgendaScreen.kt`).
- **Remaining gap:** Users cannot drag/move reminders between quadrants to automatically update `priority` and/or `eventDateTime`, nor customize the urgency window threshold (e.g., Today vs. Within 2 days vs. Within 7 days).
- **Proposed local-only design:**
  - Add drag-and-drop or quick-move actions between quadrants that mutate `priority` and/or `eventDateTime` locally via `SaveReminderUseCase`.
  - Add a Matrix settings sheet to customize the urgency window threshold and toggle quadrant full-screen expansion.
- **Modules & backup impact:** `feature:feature-agenda`, `logic:logic-reminder`, `core:preferences`. Zero schema or backup changes.
- **Effort:** Small | **Impact:** Medium-High

#### 8. Custom Smart Lists (User-Defined Saved Filters)
- **Inspired by:** TickTick, Apple Reminders, Todoist, Tasks.org.
- **Current gap:** Home/Agenda only expose 4 hardcoded Smart Lists (*Today, Overdue, This week, No group*). Power users with many groups, tags, priorities, and locations cannot save views like *"High priority work this week"*, *"Location reminders"*, *"Snoozed 2+ times"*, or *"Untagged items"*.
- **Proposed local-only design:**
  - Add a `SmartList` domain model storing a name, icon, color, and structured filter criteria (groups, tags with ANY/ALL match, priority range, date window, has-location, has-checklist, snooze count threshold, sort order).
  - Evaluate filters locally via Room queries or in-memory Flow combinators in `logic:logic-reminder`.
  - Allow pinning custom Smart Lists onto the Home screen and selecting them as a source in the existing Reminders home-screen widget.
- **Modules & backup impact:** `core:domain`, `data:repository-api` + `data:repository`, `data:files-api` + `data:files` (backup/sync), `feature:feature-home`, `feature:feature-agenda`, `extensions:appwidgets`.
- **Effort:** Medium | **Impact:** High

#### 9. Timeline Time-Blocking (Duration + Unscheduled Inbox Drag-to-Schedule)
- **Inspired by:** Structured, TickTick.
- **Current gap:** `feature:feature-calendar` already has `TimelineScreen` and displays Google Calendar events alongside reminders, which is a huge head start. However, reminders have no estimated duration (outside `CalendarExportSettings.duration`), so they render as point-in-time pins rather than visual time blocks, and users cannot drag unscheduled/overdue tasks onto open slots on the timeline.
- **Proposed local-only design:**
  - Add an optional `estimatedDurationMinutes: Int?` field on `ReminderV2` (e.g., 15m, 30m, 1h, 2h) so reminders render as proportional blocks on `TimelineScreen` alongside Google Calendar events and scheduled Routines.
  - Add a collapsible **"Unscheduled / Overdue" drawer** on `TimelineScreen` (and side-by-side pane on tablets per `docs/adaptive-layouts.md`) allowing tap-or-drag placement onto an empty hour slot to immediately schedule the reminder.
- **Modules & backup impact:** `core:domain` (`ReminderV2`), `data:repository`, `data:files-api` + `data:files`, `feature:feature-calendar`, `feature:feature-reminder`.
- **Effort:** Large | **Impact:** High

#### 10. Event Countdown & Milestone Tracker
- **Inspired by:** TickTick Countdown, Pretty Progress.
- **Current gap:** Birthdays track annual recurring dates, and `RecurrenceRule.Countdown` is a short-term timer ("fire in 20 minutes"), but there is no dedicated **"Days until / Days since"** milestone tracker for exams, vacations, weddings, lease renewals, or sobriety/anniversary milestones.
- **Proposed local-only design:**
  - Support marking any date-based reminder as a **Countdown milestone** (or a lightweight `CountdownEvent` entity with target date, icon, color, and optional pre-alerts like 30d/7d/1d before).
  - Show a dedicated "X days left" / "X days since" card style and a **Countdown Home Screen & Lock Screen Widget** in `extensions:appwidgets`.
- **Modules & backup impact:** `core:domain`, `feature:feature-reminder` (or `feature:feature-countdown`), `extensions:appwidgets`.
- **Effort:** Small-Medium | **Impact:** Medium

---

### Theme 3: Focus, Habits & Routines Depth

#### 11. Pomodoro Task Linking & Built-in Ambient White Noise
- **Inspired by:** TickTick (Focus + White Noise), Forest.
- **Current gap:** `feature:feature-pomodoro` runs standalone work/break timers and records total focus time to Insights, but users cannot attach a Pomodoro session to a specific reminder/task (to see *"Focused 50m on Tax Return"* and mark it done when the timer ends), nor play ambient focus sounds while concentrating.
- **Proposed local-only design:**
  - **Task linking:** Add an optional `reminderId: String?` picker on `PomodoroScreen` (and a *"Start Focus"* action in `ReminderPreviewScreen`). When a session finishes, offer one-tap *"Complete reminder"* and attribute focus minutes to that reminder's group/tags in Insights.
  - **Offline ambient soundscape:** Bundle 4–6 small seamlessly looping Ogg/Opus tracks (Rain, Brown Noise, Lo-fi Static, Forest, Cafe) or synthesize white/pink/brown noise programmatically via `AudioTrack` (zero APK size bloat!) with a volume toggle on `PomodoroScreen` and `RoutineExecutionScreen`.
- **Modules & backup impact:** `feature:feature-pomodoro`, `feature:feature-insights`, `feature:feature-reminder`, `feature:feature-routine`. Programmatic noise synthesis adds ~0 KB to the APK.
- **Effort:** Small-Medium | **Impact:** Medium-High

#### 12. Scheduled Routine Notifications (Start & Step Alerts)
- **Inspired by:** Structured, HabitNow, Fabulous.
- **Current gap:** As documented in `docs/routines.md` §2, `Routine.reminderId` was removed and scheduled routines currently reset silently at day boundaries with **no notification prompting the user to start the routine** at its scheduled time.
- **Proposed local-only design:**
  - Add an optional `notificationTime: LocalTime?` (and `notifyBeforeMinutes`) directly on `Routine`, scheduled via the existing `AlarmManager` / `WorkScheduler` pipeline.
  - Firing notification includes a direct **"Start Routine"** action button that launches `RoutineExecutionScreen` immediately, plus **"Snooze 15m"** and **"Skip Today"**.
- **Modules & backup impact:** `core:domain` (`Routine`), `data:repository`, `data:files-api` + `data:files`, `logic:logic-routine`, `feature:feature-routine`, `app` (`JobScheduler`).
- **Effort:** Medium | **Impact:** High (closes an explicit gap in shipped Routines)

#### 13. Habit Tracker Depth: Quit Habits, Specific Weekdays, Streak Freeze & Tags
- **Inspired by:** HabitNow, Loop Habit Tracker, Streaks (iOS).
- **Current gap:** `Habit` currently supports only `DAILY` and `WEEKLY` frequencies (`HabitFrequency`), positive check-ins only, strict streaks with no freeze/skip day, and is missing from `TaggedItemType` (`docs/tags.md`).
- **Proposed local-only design:**
  - **Specific weekdays:** Extend `HabitFrequency` with `SPECIFIC_DAYS(weekdays: Set<DayOfWeek>)` (e.g., Mon/Wed/Fri workouts) so rest days don't break streaks.
  - **Quit / Avoidance mode (`HabitType.BUILD` vs `HabitType.QUIT`):** Tracks *"Days since last relapse"* with a *"Log slip"* action instead of daily check-ins.
  - **Streak Freeze / Skip Day:** Allow marking a day as `SKIPPED` (vacation/sick day) in `HabitCheckIn` so `HabitStreakCalculator` preserves the streak without inflating completion totals.
  - **Tag support:** Add `TaggedItemType.HABIT` following the 4-step recipe in `docs/tags.md`.
- **Modules & backup impact:** `core:domain` (`Habit`, `HabitCheckIn`, `HabitFrequency`, `TaggedItemType`), `data:repository`, `data:files-api` + `data:files`, `logic:logic-habit`, `feature:feature-habit`.
- **Effort:** Medium | **Impact:** Medium-High

---

### Theme 4: Capture Speed, Android Platform & Ecosystem

#### 14. System Text-Selection ("Remind Me") & Smarter Share-to-Reminder
- **Inspired by:** Todoist, TickTick, Tasks.org.
- **Already implemented:** `CreateReminderIntentActivity` already handles `ACTION_SEND` (`text/plain`), forwarding `EXTRA_TEXT` to `DestinationScreen.ReminderCreate`.
- **Remaining gap:** No `ACTION_PROCESS_TEXT` receiver for the Android system text-selection toolbar, and `CreateReminderIntentActivity` does not extract URLs into `ReminderAction.OpenUrl`, read `EXTRA_SUBJECT`, or run `logic-quickadd` NLP date/time parsing on incoming text.
- **Proposed local-only design:**
  - **`ACTION_PROCESS_TEXT`:** Register an intent filter on `CreateReminderIntentActivity` with label **"Remind me"** so highlighting text in any app opens Quick Add / Builder pre-filled with `EXTRA_PROCESS_TEXT`.
  - **Smarter Share Parsing:** Extract HTTP/HTTPS URLs from shared text into `ReminderAction.OpenUrl`, use `EXTRA_SUBJECT` as the summary when present, and run `logic-quickadd` to pre-fill embedded dates/times.
- **Modules & backup impact:** `app` (`AndroidManifest.xml`, `CreateReminderIntentActivity`), `feature:feature-reminder`, `logic:logic-quickadd`. Zero schema changes.
- **Effort:** Small | **Impact:** High (massive daily capture-speed win)

#### 15. Android 16+ Live Updates (Progress-Centric Notifications)
- **Inspired by:** Apple iOS Live Activities (Structured, TickTick, Due), Android 16 Live Updates.
- **Current gap:** Running Pomodoro timers and active Routines use standard foreground notifications (`docs/timer-notifications.md`), which stay tucked inside the notification shade rather than surfacing as persistent status-bar chips and high-visibility lock-screen progress cards.
- **Proposed local-only design:**
  - On Android 16+ (API 36), adopt `Notification.ProgressStyle` / promoted Live Updates (`setRequestPromotedOngoing(true)`) for:
    1. Active **Routine** execution (showing step progress segments, current step name, and remaining time).
    2. Active **Pomodoro** work/break countdowns.
    3. Active **Countdown** reminders (e.g., last 15 minutes before a timer fires).
  - Gracefully fall back to the existing foreground notification on Android 15 and below.
- **Modules & backup impact:** `feature:feature-pomodoro`, `feature:feature-routine`, `data:notification-api`, `app`.
- **Effort:** Small-Medium | **Impact:** High (modern Android showcase feature, Play Store featuring potential)

#### 16. Voice Memo Attachments & One-Tap Voice Capture
- **Inspired by:** Google Keep, Apple Reminders, Any.do, BZ Reminder.
- **Current gap:** `ReminderV2.attachmentFiles` exists and `core:platform-common` has `SpeechEngine` (speech-to-text), but users cannot record a quick **local audio voice memo** attached to a reminder or note, nor trigger one-tap voice-to-reminder capture directly from a home-screen shortcut / Quick Settings tile.
- **Proposed local-only design:**
  - **Voice Memo attachment:** Local `MediaRecorder` (M4A/AAC) recorder + compact inline waveform/playback bar in `ReminderPreviewScreen` and `NoteEditScreen`, stored in app-private storage and included in local encrypted backups.
  - **One-tap Voice Quick-Add:** Add a `QuickAddVoice` pinned Android App Shortcut and Quick Settings tile option that immediately opens `SpeechEngine`, runs `logic-quickadd` on the transcript, and saves/confirms the reminder in one step.
- **Modules & backup impact:** `core:platform-common`, `feature:feature-reminder`, `feature:feature-note`, `logic:logic-quickadd`, `extensions:localbackup`.
- **Effort:** Medium | **Impact:** Medium

#### 17. Multi-Select Bulk Actions Parity (Home, Routines & Habits)
- **Inspired by:** Apple Reminders, TickTick, Todoist.
- **Already implemented:** `AgendaScreen`, `BirthdaysScreen`, `NotesScreen`, `GroupsScreen`, and `TagsScreen` already implement `SelectionTopBar` / `Selectable<T>` (ahead of `docs/app-overview.md`).
- **Remaining gap:** **Home** list reminders, **Routines**, and **Habits** still lack long-press multi-select bulk actions.
- **Proposed local-only design:**
  - Apply the existing `Selectable<T>` + `SelectionTopBar` + `SelectionOverlay` pattern from `docs/multiselect.md` to:
    - **Home Reminders:** Bulk Complete, Bulk Reschedule (via `SnoozePicker`), Bulk Move to Group, Bulk Apply Tags, Bulk Archive/Delete.
    - **Routines & Habits:** Bulk Tag, Bulk Delete.
- **Modules & backup impact:** `feature:feature-home`, `feature:feature-routine`, `feature:feature-habit`. Reuses `ui:ui-common` selection components; zero schema changes.
- **Effort:** Small-Medium | **Impact:** High

---

### Theme 5: Safety, Automation & Power-User Tools

#### 18. Scheduled Automatic Local Encrypted Backups (SAF Folder + Rotation)
- **Inspired by:** Tasks.org, Signal, KeePassDX.
- **Current gap:** `extensions:localbackup` (PRO) is manual-only — the user must remember to open Settings and pick a file every time. Privacy-conscious users who refuse Google Drive / Dropbox want hands-free, zero-cloud backups (e.g., to internal storage, SD card, or a folder synced via Syncthing/Nextcloud/FolderSync).
- **Proposed local-only design:**
  - Use Android Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE` + `takePersistableUriPermission`) to let the user pick a local backup folder once.
  - Store the user's backup passphrase encrypted in Android Keystore (`EncryptedSharedPreferences` / Keystore-wrapped key) strictly for scheduled runs (with a clear warning that the passphrase is still needed on a new device).
  - Run a periodic `WorkManager` job (Daily / Weekly / On Charge) that writes a timestamped encrypted archive and rotates old backups (e.g., keep last 7 files).
- **Modules & backup impact:** `extensions:localbackup`, `core:crypto`, `data:work-api`. Zero server needed.
- **Effort:** Medium | **Impact:** High (high-value PRO selling point)

#### 19. Recently Deleted / Trash Bin with 30-Day Auto-Purge
- **Inspired by:** Apple Reminders, Apple Notes, Google Keep.
- **Current gap:** Archive exists for completed reminders/notes and short-lived undo snackbars exist (`docs/delete-undo.md`), but once a user permanently deletes a reminder, note, birthday, or routine (or misses the snackbar), it is gone immediately unless restored from backup.
- **Proposed local-only design:**
  - Soft-delete items into a unified **Trash / Recently Deleted** screen (`deletedAt: LocalDateTime?`) for 30 days, with one-tap **Restore** and **Empty Trash**.
  - A daily local `BackgroundTask` purges items older than 30 days.
- **Modules & backup impact:** `core:domain`, `data:repository`, `logic:logic-schedule` (purge task), `feature:feature-settings` (or dedicated Trash screen).
- **Effort:** Medium | **Impact:** Medium

#### 20. Expanded Local Automation (`WorkflowEngine`) & Tasker Inbound Intents
- **Inspired by:** Tasks.org (Tasker plugin), MacroDroid, iOS Shortcuts.
- **Current gap:** `WorkflowEngine` already supports `SendBroadcast` (outbound to Tasker) and Wi-Fi/Bluetooth/Location/Snooze triggers, which is rare and powerful. However, external Android automation tools (Tasker, MacroDroid, Automate, NFC tags) cannot *trigger* Reminder to create/complete/snooze reminders, and Workflows cannot yet react to Habits, Routines, or device power/audio states.
- **Proposed local-only design:**
  - **New local `WorkflowTrigger` variants:** `RoutineCompleted`, `HabitCheckedIn`, `ChargerConnected`/`Disconnected`, `HeadphonesConnected`, `NfcTagScanned` (tap an NFC sticker on a pill bottle or washing machine to complete or start a reminder/routine!).
  - **Inbound Intent API (`BroadcastReceiver`):** Documented local intents (`CREATE_REMINDER`, `COMPLETE_REMINDER`, `START_ROUTINE`) gated by an opt-in Settings toggle so Tasker/MacroDroid users can integrate Reminder into arbitrary on-device automations.
  - **Cleanup actions** (already noted in `docs/workflows.md`): Auto-purge old completed reminders' attached places/shopping data.
- **Modules & backup impact:** `core:domain` (`domain.workflow`), `logic:logic-workflow`, `feature:feature-workflow`, `app`.
- **Effort:** Medium | **Impact:** Medium (strong power-user & PRO retention)

#### 21. Tag-Based Insights & Tag-Scoped Local Export
- **Inspired by:** TickTick, Todoist.
- **Current gap:** Explicitly listed as unbuilt in `docs/tags.md`: Insights does not break down completions/focus time by tag, and users cannot export or share a subset of data (e.g., all `#work` or `#medical` reminders and notes).
- **Proposed local-only design:**
  - **Tag Insights:** Add a "By Tag" breakdown card in `feature:feature-insights` showing completion rate, overdue rate, and Pomodoro focus minutes per tag.
  - **Tag-Scoped Export:** Add a tag filter option to `LocalBackupApiImpl.export()` and Markdown/iCalendar export so users can export only items carrying selected tags.
- **Modules & backup impact:** `feature:feature-insights`, `extensions:localbackup`, `feature:feature-tags`.
- **Effort:** Small | **Impact:** Medium

---

## 3. Recommended Roadmap & Prioritization Matrix

### Quick Wins (Small / Small-Medium Effort, High Impact)
Best candidates to ship first for immediate user-visible value and Play Store review boosts:

| # | Proposal | Effort | Impact | Suggested Tier |
|---|---|---|---|---|
| 3 | Smart Snooze Extensions (Weekend/Next-Week, List Quick-Reschedule & Wear OS) | Small | Medium-High | Free |
| 14 | System Text-Selection ("Remind Me") & Smarter Share-to-Reminder | Small | High | Free |
| 17 | Multi-Select Bulk Actions Parity (Home, Routines & Habits) | Small-Medium | High | Free |
| 7 | Interactive Eisenhower Matrix (Cross-Quadrant Move & Custom Threshold) | Small | Medium-High | Free / PRO |
| 15 | Android 16+ Live Updates for Pomodoro, Routines & Countdowns | Small-Medium | High | Free / PRO (Routines) |
| 11 | Pomodoro Task Linking & Built-in Ambient White Noise | Small-Medium | Medium-High | Free (link) / PRO (sounds) |

### Core Differentiators (Medium Effort, High Impact)
Close the biggest functional gaps vs. TickTick, Tasks.org, Apple Reminders, and Microsoft To Do:

| # | Proposal | Effort | Impact | Suggested Tier |
|---|---|---|---|---|
| 1 | Repeat-After-Completion Recurrence ("Every! X Days") | Medium | High | Free |
| 2 | Multiple Alerts per Reminder | Medium | High | Free (up to 2) / PRO (up to 5) |
| 6 | Overdue Triage ("Replan") & "This Evening" Daily Split | Medium | High | Free |
| 8 | Custom Smart Lists (User-Defined Saved Filters) | Medium | High | PRO (or 1 Free / unlimited PRO) |
| 18 | Scheduled Automatic Local Encrypted Backups (SAF + Rotation) | Medium | High | PRO |
| 12 | Scheduled Routine Notifications (Start & Step Alerts) | Medium | High | Matches Routines |

### Polish, Depth & Strategic Bets

| # | Proposal | Effort | Impact | Suggested Tier |
|---|---|---|---|---|
| 4 | Recurring Checklist Auto-Reset & Smart Grocery Sections | Medium | Medium-High | Free |
| 13 | Habit Enhancements (Quit Mode, Specific Weekdays, Streak Freeze, Tags) | Medium | Medium-High | PRO (matches Habits) |
| 9 | Timeline Time-Blocking (Duration + Unscheduled Inbox Drag-to-Schedule) | Large | High | PRO |
| 5 | Reusable Reminder & Checklist Templates | Medium | Medium | Free / PRO |
| 10 | Event Countdown & Milestone Tracker + Widget | Small-Medium | Medium | Free |
| 16 | Voice Memo Attachments & One-Tap Voice Capture | Medium | Medium | Free / PRO |
| 19 | Recently Deleted / Trash Bin (30-Day Auto-Purge) | Medium | Medium | Free |
| 20 | Expanded Local Workflow Triggers (NFC/Routine/Power) & Tasker Intents | Medium | Medium | PRO |
| 21 | Tag-Based Insights & Tag-Scoped Local Export | Small | Medium | PRO |

---

## 4. Explicitly Out-of-Scope (Server-Dependent) Features Excluded

To stay faithful to Reminder's zero-backend, privacy-first architecture, the following competitor features were intentionally excluded:
- Real-time collaborative shared lists / "Buddy Alarms" / group chat (Galarm, Todoist, TickTick).
- Proprietary cross-platform web/desktop cloud sync server (Todoist, TickTick, Any.do).
- Email-to-task forwarding addresses (`add@app.com`).
- Cloud LLM natural-language parsing or server-hosted AI assistants (Reminder's on-device `logic-quickadd` and on-device `AI_DIGEST` remain the right local path).
