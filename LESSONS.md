# Transferable Lessons

Keep entries short and principle-focused — the "why" matters more than the project-specific "what". Merge or remove entries if they become redundant.

Entries within each section are ordered by risk to a new project if forgotten: build failures and data loss first, UX degradation last.

---

### Android / Compose

**A `LazyColumn` that sorts itself again follows whichever row is at its top**
With `key` set, the list keeps the first visible row in place, wherever sorting sends it, so the row someone just edited can jump off the screen. Before the new list is measured (a `SideEffect` will do), call `requestScrollToItem(newIndex, -oldOffset)` for the row that should stay still. Record its offset before the edit, as closing an editor under it can already move it, and find it by something that outlasts the edit: a joined key like `a|b` is gone once the two are apart. At the end of a list there may be nothing left to scroll, so a row can still shift there. See `StepHolder`.

**`SwipeToDismissBox`: use `confirmValueChange` returning `false` to intercept — not `LaunchedEffect` + `reset()`**
When a swipe should show a confirmation dialog before committing, the natural-looking approach is `confirmValueChange = { true }` (allow the state change) then call `state.reset()` in the dialog's Cancel handler. This causes two bugs: (1) if the composition survives navigation, the `LaunchedEffect` key hasn't changed on return so the dialog silently re-appears; (2) `reset()` takes one animation frame, leaving a brief window where swiping is disabled. The correct pattern is `confirmValueChange = { newValue -> if (newValue == EndToStart) { showConfirm = true; false } else true }`. Returning `false` rejects the transition entirely — the box springs back immediately, no `reset()` call is needed, and the dialog fully controls the outcome. Remove the `LaunchedEffect` and the coroutine scope from the composable.

**A drag that ends isn't always one that was let go: `horizontalDrag` returns `false` when it was taken over**
Android's back gesture, or a parent that starts scrolling, cancels a drag part-way. `draggable` calls `onDragStopped` for a cancel and a release alike, so a card that acts or opens "when it's let go" can also do it when someone goes back. Cards that can be swiped (`SwipeCard`) run the gesture themselves with `awaitHorizontalTouchSlopOrCancellation` and `horizontalDrag`, act only when it returns `true`, and ignore a touch that starts inside `WindowInsets.systemGestures`. In tests, `performTouchInput { cancel() }` shows the difference.

**`SwipeToDismissBox` `backgroundContent` clips to a rectangle — clip it to match the foreground card's shape**
`backgroundContent` in `SwipeToDismissBox` fills the full layout bounds, which is a rectangle. If the dismissible card uses rounded corners (e.g. Material 3 `Card` with `MaterialTheme.shapes.medium`), the coloured background bleeds outside those corners and appears as a square halo. Fix: add `.clip(MaterialTheme.shapes.medium)` as the first modifier on the `Box` inside `backgroundContent` to confine it to the same shape.


Compose's high-level interactive components (Button, IconButton, Card with onClick, etc.) declare their role automatically. Any element that uses a raw `.clickable {}` modifier instead — typically a Row, Box, or ListItem acting as a button — has no role by default and is therefore unreachable by keyboard navigation, switch access, and TalkBack's explore-by-touch linear mode. Always append `.semantics { role = Role.Button }` (or `RadioButton`, `Switch`, `Checkbox`) after `.clickable {}`. For toggle controls, also set `stateDescription` to the current state string (e.g. "Expanded") so TalkBack announces the result of the tap, not just the label. Pattern: `Modifier.clickable { … }.semantics { role = Role.Button; stateDescription = "…" }`.

**Status changes need `liveRegion` — visibility changes alone are silent to screen readers**
When text appears or changes in response to user action (error messages, validation hints, loading confirmators, counts), screen readers only notice if the node carries `liveRegion = LiveRegionMode.Polite` (for non-urgent updates) or `LiveRegionMode.Assertive` (for errors that must interrupt). A Composable that conditionally adds a `Text` to the tree on error will recompose visually but TalkBack will not announce it without the live region. Apply the modifier to the Text itself, not to a wrapper: `modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }`.

**Icon-only FABs and SmallFABs need an explicit `contentDescription` on the container, not just the icon**
When a SmallFloatingActionButton contains an Icon with `contentDescription = null` and its label lives in an adjacent Surface (as in a speed-dial layout), TalkBack focuses on the FAB alone and reads nothing. Setting `contentDescription` on the Icon inside fixes the raw Icon composable but TalkBack still reads the FAB as unlabelled if the two are in separate composable trees. The reliable fix is `Modifier.semantics { contentDescription = label }` on the FAB itself, which takes precedence.

**`ModalBottomSheetProperties` requires all parameters explicitly in Material3 1.2.x**
The constructor has no default values in this version — passing only `shouldDismissOnBackPress` fails to compile. Always supply all three: `securePolicy = SecureFlagPolicy.Inherit, isFocusable = true, shouldDismissOnBackPress = false`. `SecureFlagPolicy` also needs an explicit import from `androidx.compose.ui.window`.

**Room generates no SQLite DEFAULTs without `@ColumnInfo(defaultValue=…)` — fresh-install seeds rot as the schema grows**
Room emits `NOT NULL` with no SQL `DEFAULT` for every entity field that lacks a `@ColumnInfo(defaultValue=…)` annotation. Migrations protect existing users because `ALTER TABLE … ADD COLUMN … DEFAULT …` always supplies a value. The `onCreate` seed INSERT is hand-written and must list every column explicitly — omitting any `NOT NULL` column causes a constraint violation on first open, crashing the app before any screen is shown. Two defences: (1) enumerate all non-PK columns in seed INSERTs; (2) annotate every entity field with `@ColumnInfo(defaultValue=…)` so Room's generated DDL also includes SQL `DEFAULT` clauses and the two stay in sync automatically.

**Commit a stable debug keystore to the repo**
Android generates a fresh debug keystore per machine/CI runner. Without a committed keystore, every CI build has a different signature and OTA updates are blocked — users get a "conflicting package" error and must uninstall first. Commit a single debug keystore and wire it into `signingConfigs.debug`.

**Time-critical notifications need the alarm audio stream, not the notification stream**
A notification channel created without explicit `AudioAttributes` plays at notification volume and respects Do Not Disturb — both of which users routinely silence. For any reminder that must be heard (alarm, timer, urgent alert), call `setSound(uri, AudioAttributes(USAGE_ALARM))` on the channel so it plays at alarm volume and bypasses Do Not Disturb. Channel properties are written once and then immutable — changing stream type requires a new channel ID, since the OS ignores `createNotificationChannel()` for properties on an existing channel.

**`onDismissRequest = {}` causes a stuck invisible sheet overlay**
A no-op `onDismissRequest` lets the sheet animate to its hidden state (e.g. via swipe-down), but the parent `show` flag stays `true` so the composable stays in the tree. The result: an invisible `ModalBottomSheet` overlay that blocks all touches behind it, with no way to re-open or dismiss it. Fix: bounce the sheet back to expanded in `onDismissRequest` using `sheetScope.launch { sheetState.show() }`. This preserves data-loss protection while preventing the stuck state.

**Prevent accidental dismissal of data-entry sheets**
`ModalBottomSheet` dismisses on backdrop tap and back gesture by default. For any sheet containing a form, set `onDismissRequest = { sheetScope.launch { sheetState.show() } }` and `properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false)`. The only exit paths should be an explicit close button and a save/submit button.

**Hoist SheetState above the composable that uses it**
If `SheetState` (or similar stateful objects) is created inside a composable, it gets reset on recomposition. Hoist it to the parent screen so it survives the child composable's lifecycle. This also allows the parent to programmatically show/hide the sheet without losing form state.

**Theme-builder parameters must come from user state, not compile-time constants**
A dynamic colour scheme builder called with a hardcoded flag (`buildCustomColorScheme(..., isDark = false)`) compiles, runs, and looks correct in the default configuration, so the dead branch ships silently — dark mode for custom themes was unreachable for months. Same family of bug: preview swatches drawn with their own S/L constants instead of the values the builder actually applies, so the picker shows colours the theme never uses. Rule: every input the scheme builder takes must be traceable back to persisted user state, and previews must call the same resolution function as the builder (share a single `resolve…()` helper rather than duplicating constants).

**Never hardcode colours in TextStyle / typography**
Hardcoded colours in `TextStyle` entries override Material3's `LocalContentColor`, breaking contrast in non-default themes. Always omit `color` from `TextStyle` and let the theme propagate it.

**Alarms minutes apart need `setAlarmClock`: the "allow while idle" kind is held back on a sleeping phone**
`setExactAndAllowWhileIdle` sounds like the answer for a locked phone, but in Doze Android delivers it only once every several minutes per app. Two steps a minute apart would ring late with no error. `setAlarmClock` has no such limit and brings the phone out of Doze first. Keep the other kind for quiet background checks.

**Set one alarm for the next moment and work out what to ring when it goes off**
One alarm per item means finding and cancelling the old ones whenever the plan changes, and any that's missed rings for something already done. Instead keep a single alarm for the earliest moment, recompute from the data when it fires, ring what's due, and set the next. Remember what rang and when, so that an item moved later can ring again and one that hasn't moved can't.

**Each phone remembers its own ringing. Never write it to the shared data**
In choreDash, one phone's alarm marked a shared reminder as done, which silenced every other device. Ringing isn't doing. Only a person pressing Done may change what others see. What has rung stays on the phone that rang. When taking such a write out, find everything that reads it first: choreDash's restart pass relied on the shared mark, and without it would have rung every past reminder again.

**An alert counts as sent only once it has been delivered**
choreDash marked an alert as sent even when sending failed, so it was never tried again. Record it after delivery succeeds and try again if it doesn't, with a pause so that a lasting failure can't loop. Setting the next alarm mustn't depend on this one working. Android drops a notification without an error when notifications are off, so check for that rather than wait for an exception.

**Remember when something rang, not just that it did**
A yes or no "has fired" flag stays set when the time is changed, so choreDash didn't ring again at the new time. Compare the time it rang with the time it's due now: moved later means ring again. Something ticked off never rings, whatever its time does. Compare times, not text, because Supabase returns the same time written differently, and compare in milliseconds, because that's what alarms are set in.

**A new or restarted phone doesn't know what it missed, so limit how late an alarm may ring**
With no record of past rings, everything overdue looks due. choreDash allows 7 days. A cooking step is no use after 10 minutes (`TOO_LATE`).

**Editing something mustn't lose the record of its alarm**
choreDash rebuilt the record on every edit, so renaming a task made its old alarm ring again. Update records in place. Here a timer keeps the meal and step ids it's for, which a rename leaves alone.

**Save first, then silence the alarm**
If answering an alarm also changes something, such as marking it done, save that before stopping the sound. The other way round, a failed save leaves something that isn't done and no longer rings.

**Let sound, screen and notification follow one "ringing now" value, and make Dismiss empty it**
Each alarm here had its own notification and its own Stop, matched by id. When a second one took over the ring, Stop on the first left the sound going. Now there's one list of what's ringing, one notification for all of it, and the service and the screen stop when the list is empty. There's no id to get wrong.

**Two ways for a ring to carry on with no way to stop it**
`startForeground` ignores a notification numbered 0, so the sound plays with nothing on screen to dismiss. And a notification channel with an alarm sound plays it as well as the service, often on a loop that stopping the service doesn't touch. Never use 0, and give the channel no sound when a service makes it. `DismissTest` checks both.

**Don't ring for something nobody asked for**
Ringing at every step of a plan sounded helpful. With steps minutes apart and up to 2 minutes of ringing each, it was unbearable in a real kitchen. Offer an alarm where there's a long wait, and let people choose.

**supabase-kt puts the sign-in down when the app leaves the screen, so background syncs aren't signed in**
Its lifecycle callbacks set the session to `LoadingFromStorage` on stop and only reload it on start. Until then `awaitInitialization()` never returns and requests go out without a user. Work that runs in the background has to call `loadFromStorage(autoRefresh = false)` itself, and renew the session if it has expired. A freshly started process does load it, so testing with the app force-closed hides this.

**Don't choose the whole screen from a state that goes back to "loading"**
The sharing state returns to `Loading` while someone signs in, and each time the app leaves the screen. Swapping the welcome for a spinner on `Loading` would take the sign-in form away just as it had something to say. Treat "don't know yet" as its own answer (null), and keep showing the last known one until there's a new one.

**A palette that skips the `surfaceContainer` roles gets Material's lilac grey**
`lightColorScheme()` fills any role you leave out with Material's own purple-tinted default. Cards, the tab bar and menus are drawn with `surfaceContainer*`, so a teal or green palette that only sets `surface` and `surfaceVariant` shows lilac-grey cards. Nothing fails, it just never looks quite right. Derive the roles from the palette's own surface (`withOwnGrounds()`), before any contrast lifting, since that step reads them. The same goes for a feature with fixed colours of its own: let the background follow the theme and keep only the colours that carry meaning.

**From Android 17, sound from the background needs a foreground service, however short it is**
Without a visible screen or a foreground service, playback is silenced with no error, whatever version the app targets. Even a one second ding played from an alarm's receiver has to go through a service (`StepDingService`). To be on time to the second, wake a few seconds early with `setAlarmClock`, the only kind of alarm Android never holds back, wait inside the receiver, and check the plan again at the last moment.

**Denied "exact alarms" / notifications permissions need a Settings link, not a retry**
`AlarmManager.canScheduleExactAlarms()` (API 31+) and the `POST_NOTIFICATIONS` runtime permission can't be re-prompted with the normal permission dialog once denied — calling the same request again is a no-op. If your app schedules reminders, a denied permission silently means "nothing fires", with no indication to the user why. Use `permission/PermissionHelper.kt` to deep-link into the right Settings screen (`Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM` with a `package:` URI, or `Settings.ACTION_APP_NOTIFICATION_SETTINGS`), and surface the current state in your settings screen. Re-check the permission state on `ON_RESUME` (via a `LifecycleEventObserver`) since the user returns from the Settings app without the Activity restarting.

**Fixing a value in place must not re-plan around it**
Ticking a step stores the time the plan shows for it. Fed straight back into the planner as "this really happened", even an unchanged time took a different path through it, which nudged other steps and sometimes called dinner late. Feed back only what differs from the plan, earliest first, and check it with a test that confirms every step at its planned time and expects an identical plan.

---

### UI / UX

**Never ship partially visible controls**
`LazyRow` (and similar clipping containers) gives no affordance that content is hidden — it just clips silently. A partially visible chip or control looks like a bug and may hide required input. For short chip groups (5–8 items) in a vertical-scroll form, use `FlowRow` (wraps to next line) so nothing is hidden. Apply `@OptIn(ExperimentalLayoutApi::class)` per composable.

**Half-implemented validation is worse than no validation**
A guard that sometimes fails to catch bad input creates false confidence — users stop double-checking because they believe the app is doing it for them. If a feature is meant to prevent a harmful outcome (data corruption, wrong entry, unsafe action), implement it completely or don't ship it. A partial check that occasionally passes bad data is the worst outcome.

**UI feedback must always reference the current action**
If actions can occur in rapid succession, snackbars or toasts queue up. An UNDO or CANCEL on what *appears* to be the latest notification may actually target an earlier queued one. Cancel the current notification before showing the next so feedback always belongs to the most recent action.

**Dark theme colour tokens drift if not pinned to exact hex values**
Colour values in dark themes can drift incrementally (e.g. toward olive or gray) without anyone noticing the change in isolation. Treat all design token hex values as spec, not preference — any change is a deliberate decision reviewed against the full palette. Regular visual QA against the canonical token table catches drift before it compounds.

**Separate immediate completion feedback from long-term progress**
A "done today" indicator (e.g. 3 of 4 tasks complete) and a long-term progress indicator (e.g. level or streak progress) serve different cognitive needs — immediate reinforcement vs. sustained motivation. Conflating them in a single bar weakens both signals and makes it hard for the user to read their current state at a glance.

**Reduce border opacity to lower visual weight — don't remove borders**
Removing chip, text-field, or button borders entirely loses the affordance that a control is interactive. Setting unfocused / unselected border colour to ~40 % opacity (`outline.copy(alpha = 0.4f)`) reduces visual noise and improves form hierarchy without sacrificing interactivity cues. Apply consistently across all interactive controls on the same screen so they share a single visual weight tier.

**Section labels and values need different visual tiers — colour is the cheapest separator**
When a form has section labels ("Flow", "Symptoms") and entered values ("Medium", "2 hours"), both at the same font size and colour, nothing reads as primary. Applying `onSurfaceVariant` to labels (without changing their size) immediately pushes them into a supporting role and lets the values — already in the accent/primary colour — become the visual hero. No size changes needed; colour difference alone establishes the hierarchy.

---

### Data / State

**Gate prediction display on window end, not window start**
A prediction window (e.g. a 5-day expected period) should remain visible as long as any part of the window is current — gate on `windowEnd >= today`, not `windowStart >= today`. Gating on the start collapses the display to zero the moment the window begins, which is precisely when it matters most. Apply the same principle to any "active range" feature: fertility windows, ovulation windows, reminders that span multiple days.

**Don't double-count with offset when SQLite immediately reflects inserts in aggregate queries**
In a Room migration loop that inserts rows one-by-one, calling `MAX(displayOrder)+1` in a subquery correctly reflects all previously-inserted rows in the same transaction — SQLite is not a snapshot. Adding a separate `offset` counter on top of that result double-counts and produces gaps (e.g., displayOrder 7, 9, 11 instead of 7, 8, 9). Remove the offset variable and let the `MAX+1` subquery self-increment across the loop.


**Insert/upsert flags need a separate edit-by-ID path**
A flag like `allowMultiple` controls whether saving a log upserts an existing row (keyed by date + category) or always inserts a new one. Neither branch handles "update this specific existing row by ID." Routing an edit through `allowMultiple = false` works only when the existing row is uniquely keyed by the natural key; using `allowMultiple = true` creates a duplicate instead. The correct pattern is a dedicated `updateInPlace(existingLog, …)` method. Callers check `existingLog != null` and take this path directly, bypassing the insert/upsert decision entirely.

**Remap all foreign keys on data import**
When importing data that generates new primary IDs (e.g. JSON/CSV restore), every foreign key referencing those IDs must also be remapped. Importing parent records with new IDs but leaving child records pointing at old IDs silently breaks relational integrity.

**Store the per-event delta on the event record, not only in the running aggregate**
When an action adds to a running total (points, balance, count), store the per-event amount on the event itself. Every deletion and undo path can then read and subtract that stored delta, keeping the aggregate in sync. An aggregate that's only ever incremented drifts away from the true value over time — the only reliable fix is a symmetric decrement path that reads from the event record.

**`remember` state resets on every tab switch — use ViewModel `StateFlow` for session-persistent UI state**
In a Compose Navigation graph with a bottom nav bar, navigating between tabs destroys and recreates each destination composable. Any state held in `remember { mutableStateOf(...) }` resets on every tab switch. For UI state that should persist within a session (e.g. a banner was dismissed, a filter was applied), hoist it into the ViewModel as a `MutableStateFlow` — the ViewModel survives recomposition. Reserve `remember` for truly ephemeral UI state (hover, in-flight animation) that is fine to lose.

**SQL `:param IS NULL` in a parameterised `OR` condition matches every row when the param is null**
A Room DAO query like `AND (:id IS NULL OR col = :id)` evaluates to `AND TRUE` when `:id` is null, returning all rows rather than only those where `col IS NULL`. This silently broadens the result set in ways that are hard to spot in testing. Fix by splitting into separate query methods — one for the null case and one for the non-null case — or handle the branch in application code before calling the DAO.

**Non-reactive suspend calls inside a `combine` lambda silently break reactivity**
Calling a `suspend` DAO function inside a `combine { }` transform reads data once at emission time and never again. If the queried table changes, the outer flow won't re-emit. Fix: promote the query to a `Flow` and include it as an additional `combine` argument so the pipeline re-fires on every table change.

**Saving a whole shared document wipes what a newer version put in it**
Both phones share one settings document. An older app reads the parts it knows and writes the whole thing back, so any setting it had never heard of vanished for everyone. `PlannerJson.toJson(settings, saved)` keeps every key this version can't read. It works those out by writing back what it did understand, so there's no list of known keys to forget to update. It can't help phones that don't have it yet: update them all together. Fields added inside a list, such as on an oven, still aren't covered. That's why the kitchen's appliances are a new list next to the old `ovens`, which is still written for older apps.

**Two waits that end at the same thing are one timer, whichever step each was started from**
A timer was matched by the step it counted from and the step it was for. The end of cooking can be timed from putting food in and again from each turn on the way, so both ran and both rang. Match on what the timer is for, and check it against what's already running before offering another.

**Two ways of asking whether things overlap won't always agree**
"Two foods want the microwave at once" moved from `mostAtOnce` to `Span.overlaps` and started warning about plans that had been fine. They differ when logging a late start leaves a stage with no length, or less. `MealPlannerParityTest` caught it. Keep one check per warning, and expect a refactor to change plans until the parity test says otherwise.


**A default worked out from an item's place in a list changes when the list does**
Categories without a saved colour took one from their position, which held up until they could be reordered: moving one would have recoloured most of the others. Before the first change to a list's order or length, save what each item is showing (`withCategories()`).

**Design data models for anticipated features before you need the UI**
For features you know are coming (e.g. user export, audit logging, sharing), design the schema to accommodate them even if the UI isn't built. Retrofitting relational structure after data has accumulated is expensive and risky; an extra nullable column now costs nothing.

**Store raw values; enrich for display at render time**
Numeric values stored in the database should be raw (e.g. `"3"`, `"2.0"`) so they stay usable for stats, aggregation, and future transforms. Unit suffixes ("hours", "explosions") and scale-label mappings ("3" → "What's my name again?") belong only at the display layer, resolved by a single `enrichDisplayValue(rawValue, category)` function called just before the `Text` composable renders. This keeps storage stable, lets stats code operate directly on numbers, and means a unit change or label edit is reflected immediately without a data migration.

**Chip selected states must be unambiguous at a glance**
The default Material3 `FilterChip` selected treatment (slightly brighter text, subtle border change) requires interpretation — it fails the "readable in 100ms" bar. Override `FilterChipDefaults.filterChipColors(selectedContainerColor, selectedLabelColor)` with a high-contrast fill (e.g. amber + dark text) to make selection state immediately obvious. Encapsulate this in a shared `FormChip` wrapper so the treatment is consistent everywhere.

**Thick colored outlines read as alerts, not selections**
High-contrast colored borders (primary-colored, 2 dp or more) on chips and tiles carry the visual semantics of form-validation errors, not selection. Users must decode them rather than read them. Use filled containers for selection state — fill is visually distinct from the outlined-means-warning convention. Reserve thick colored outlines for genuine warnings or required-field indicators.

**One selection language per screen**
Using different visual paradigms for "selected" across components on the same screen (filled pill for one, thick colored border for another, filled tile for a third) forces users to decode three visual languages at once. Pick one treatment — fill-based or outline-based — and apply it to every selectable element. Spot-check by covering the labels and asking whether you can still tell what is selected and how it differs from its neighbours.

**All section headers must sit at least one weight step above body text**
When every card or section header uses the same style as its neighbours — even if it is technically a heading style — the screen reads as a flat wall. Use at minimum `titleMedium` for section headers and `bodyMedium` for content within a card; the step between them is what creates scannability. If headers and body text look the same in a quick squint test, the hierarchy is broken.

**Key configuration summaries need a visual container**
State that captures the user's entire current configuration (e.g. "X axis = Category A · Y axis = Category B") carries more decision weight than inline annotation text implies. Burying it as low-style inline text treats the most important context on the screen as incidental. Wrap configuration summaries in a surface container (even a subtle `surfaceVariant` pill) so they read as a distinct UI element rather than a label.

---

### Code Quality / Review

**A contrast check must read the finished colour scheme, not the list of colours in it**
Checking the hex values written in each hand-tuned accessible palette found nothing wrong. Checking the `ColorScheme` objects found gaps in nearly all of them: a role the palette never sets, such as `error` or `surfaceContainerHighest`, silently takes Material's default, which nobody tuned. Test the scheme the app really uses, against every ground text can sit on, and derive the last step (`withWcagContrast()`) so a role that gets forgotten is still lifted.

**A check script copied into each repo drifts: ship one copy with the shared workflow**
A copy only gets the fixes someone remembers to bring over, so the same rule ends up meaning different things in different apps. `a11y_check.py` lives in android-Actions and the shared build runs it from there. Change it there, then move the pins.

**A check that skips when its file is missing can be switched off by a placeholder**
The licence check kept the template's placeholder path along with `skip-if-file-missing: true`, so it could never fail. After making an app from a template, look for checks that pass without checking anything.

**Let Gradle fetch what tests need. Robolectric's own download has no cache or retry**
Robolectric fetches a 130 MB Android library from Maven Central as the tests run. When the server refused once, every Robolectric test failed with `MavenArtifactFetcher` and an `IOException`, on code that was fine. Declare the library as a dependency, copy it to a folder, and set `robolectric.offline` and `robolectric.dependency.dir`. Gradle then retries and caches it. Update its version along with Robolectric or `targetSdk`.

**Whole-app tests share saved data, because they share a process**
DataStore and the Room singleton outlive each Robolectric test, so a first-launch test passes alone and fails after another one has saved something. Clear the tables and reset the preference in `@Before`, and fetch the database before switching threads: `activity` can only be read on the main one.

**Testing a screen with a live countdown: stop the clock, and don't scroll or type in a dialog**
A screen that redraws every second is never idle, so Compose tests time out after a minute. Set `mainClock.autoAdvance = false` and move on with `advanceTimeBy`. `performScrollTo` then waits for ever, because scrolling needs the clock: make the test screen tall enough instead. Typing into a text field inside an `AlertDialog` also never goes idle under Robolectric. Editing in place avoids that, and is how the rest of the app does it.

**Dragging a row in a list that re-sorts: listen on the list, and measure against the rows that stay put**
A row that is dragged past others changes its place in the list, and one that leaves the screen is thrown away, taking its gesture with it. Put the press and drag on the `LazyColumn` and find the row under the finger from `layoutInfo`. Turning a distance into a time has the same trap: rows that move with the drag change the answer as they move, so it flickers between two times. Only use the rows that stay put (`DragScale`).

**Pin GitHub Actions to a full commit SHA, not a floating version tag**
Floating tags (`@v4`, `@v7`) can be yanked, deprecated, or removed by the action author. When GitHub cannot resolve the reference at workflow startup, every run fails immediately with `startup_failure` — before any job even starts, so there are no logs to debug from. Always pin to a full 40-character SHA with a version comment: `actions/checkout@df4cb1c069e1874edd31b4311f1884172cec0e10 # v6.0.3`. Dependabot keeps these up to date automatically when the `github-actions` ecosystem is enabled in `.github/dependabot.yml`.

**Branch protection blocks force push — use merge, not rebase, for conflict resolution**
When a branch is protected against force push and upstream has moved on, `git rebase origin/main` rewrites local history that can no longer be pushed. The only forward path is `git merge origin/main`, which creates a merge commit but preserves the existing remote history. If both branches claimed the same version string, resolve by bumping the lower-priority branch's version upward in the same merge commit — don't leave the version collision for the reviewer to spot.

**A colour scheme's defaults depend on how it was built, not on how dark it looks**
To tell whether a theme had set its own card colours, `withOwnGrounds()` compared them with Material's light or dark defaults, chosen by the background's brightness. A custom theme can put a dark background in a light scheme, so its untouched light cards looked deliberate and stayed. Compare with both sets of defaults, and test custom themes with backgrounds that don't match their mode.

**When two answers score the same, say which one wins**
`minBy` keeps the first of equal scores, so carrots at 180°C and potatoes at 200°C sharing an oven got whichever temperature belonged to the food listed first, and adding foods in another order changed the plan. Where a tie is likely, choose the winner on purpose and test it with the list in both orders.

**A parameter present in a function signature but never forwarded at the call site**
A function may accept a flag (`wcag: Boolean = false`) and correctly wire it through internally, yet if the call site omits it the flag silently takes its default for every caller. Function signature looks correct, internal logic looks correct — only the gap between them is wrong. This is especially common in theming chains, feature flags, and composable parameter cascades where defaults mask the omission. When adding a parameter to a shared function, grep all call sites and verify each one explicitly passes the new argument.

---

### Auth

**An empty answer from a table with row level security doesn't mean the table is empty**
A signed-in user the policy doesn't cover gets zero rows and no error. A sync that treats "missing on the server" as "deleted" would then wipe the phone. Read through a function that raises when the caller isn't allowed, returns everything in one answer (a plain select also stops at 1,000 rows), and treats an empty result as a new database to fill.

**The Supabase library puts the sign-in down when the app leaves the screen**
Its status goes back to `LoadingFromStorage`, so anything that runs only while "signed in" stops then, even inside a foreground service. Background work should stop only on a real sign-out, and load the saved sign-in itself before each request (`KitchenSharing.signedIn`).

**Auth state transitions need explicit guards**
Don't assume UI flow enforces auth invariants. Guard at the data layer: block enabling biometric if no PIN exists; clear dependent auth factors when a prerequisite is removed. Silent auth gaps (biometric enabled, PIN removed, lock screen never triggers) are worse than a visible error.

**Never make "no exact-alarm permission" mean "no reminder at all"**
`AlarmScheduler.schedule` early-returned when `canScheduleExactAlarms()` was false, so on Android 12+ a revoked or never-granted permission silently dropped every reminder with no error and no fallback. `setExactAndAllowWhileIdle` and `setAndAllowWhileIdle` take the same arguments: branch on the permission and fall back to the inexact variant, so the worst case is a reminder delayed by system batching instead of one that never fires. Pair the fallback with a settings-screen indicator (PermissionHelper) so users can restore exact delivery; the two mechanisms cover different failure modes and both are needed.

**Wait for what the test is about to read, not for what caused it**
A screen test waited for the saved data to change, then checked the screen, which gets that data a moment later through the view model. It passed locally and failed on a busy CI machine. Wait until the view model holds the saved value and let the screen settle before checking it (`MoveStepTest.waitForSave`). To prove a race like this, delay the data on purpose and watch the same line fail.
