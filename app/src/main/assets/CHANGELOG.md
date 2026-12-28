# Changelog

## Versioning policy

Format: `MAJOR.MINOR.PATCH-beta.N` (pre-release) or `MAJOR.MINOR.PATCH` (release).

| Bump | When |
|---|---|
| MAJOR | Breaking change, destructive DB migration (data loss risk), incompatible backup format |
| MINOR | Backward-compatible addition: new feature, new screen, new setting, deprecation |
| PATCH | Backward-compatible fix: bug fix, copy change, perf improvement, internal refactor |

Rules:
- MINOR bump resets PATCH to 0 (`1.4.2 → 1.5.0`); MAJOR resets MINOR and PATCH (`1.4.2 → 2.0.0`)
- Every PR that touches app code adds an entry at the top of this file, with the next version, no exceptions
- The same PR sets `versionName` in `app/build.gradle.kts` to that version and adds 1 to `versionCode`
- Released versions are immutable — never re-tag, never amend, never delete an entry
- Merge conflicts must preserve both sides; if both branches used the same version string, renumber the lower-priority one upward

---

## [0.7.0-beta.1] - 2026-12-28

### Added
- Alarms: your phone rings when each cooking step is due, even when it's locked. Steps due together share one alarm
- Answer an alarm with Done, Again in 2 min or Stop, from the lock screen or the notification
- Alarms follow the plan. Ticking a step off or entering when you really did it moves the ones after it, including from the other phone
- Settings, Alarms: turn them on or off for each phone, choose a ring, a notification or silent, and try a test alarm

---

## [0.6.1-beta.1] - 2026-12-28

### Added
- Setup guide: how to install the app, cook a first meal, and share it between phones using your own database
- Database changes can be applied automatically from your own copy of the repository

---

## [0.6.0-beta.1] - 2026-12-27

### Added
- Sharing: sign in on each phone to use the same foods, meals and ticks, live. It works offline and catches up later
- Sign-in: paste buttons for the password and key, a button to show the password, and password managers can fill it in
- Change your own password from Settings, under Sharing
- An app icon: two mixing bowls, with clock hands where they overlap. It also follows themed icons on phones that have them
- Peach & Lilac theme in light, dark and automatic, now the app's standard colours. The cooking chart has a light background in light themes
- Cook screen: start time, a chart of each oven, hob ring and grill, and a list to tick off as you go, with the times you actually did things
- Meals screen: plan a meal from your foods, cook it again, and keep track of leftovers
- Foods screen: every food with its prep, cooking steps, instructions and finishing, searchable by name or tag
- Kitchen, lists and tags in Settings
- Meal timing engine: works out when to start, turn, take out and rest every food so the whole meal is ready together
- Import from the web meal planner, and save everything as a file
- Custom theme: pick exact colours with a full colour picker (saturation/brightness square, hue bar, and hex entry) for primary, secondary, and tertiary roles
- Custom theme: light and dark background colours can now be set directly, with an Auto option that derives them from the primary colour
- Custom theme: Light/Dark/Auto mode support; the mode row now controls the custom theme instead of switching away from it
- Notification infrastructure: three-channel system (Alarm, Notification, Silent) ready to wire up
- AlarmScheduler, AlarmReceiver, and AlarmActionReceiver with snooze and dismiss actions
- BootWorker to reschedule alarms after device reboot
- WorkManager dependency added
- Full settings screen with Appearance and About sub-screens
- CompactThemePicker with palette grid, Light/Dark/System toggle, WCAG mode, and custom HSL builder
- What's New changelog dialog reads from bundled CHANGELOG.md
- Open-source licenses screen with tappable license links

### Changed
- Custom theme previews and saved-theme swatches now show the exact colours the applied theme uses
- Saved custom themes now restore their colours and light/dark mode faithfully, and tapping a saved theme row loads it
- The app is now called Kitchen Sync
- SETTINGS_PATTERN.md updated to document the implemented notification and settings patterns

### Fixed
- Custom themes were always rendered in light mode regardless of the selected mode
- Switching Light/Dark/Auto while the custom theme was active silently switched to the Teal palette

---

## [0.5.4-beta.1] - 2026-07-12

### Fixed
- Alarm PendingIntents are now stamped with a unique data URI, so two reminder ids with colliding `String.hashCode()` request codes can no longer cancel or overwrite each other's alarms.

---

## [0.5.3-beta.1] - 2026-07-06

### Fixed
- Reminders are no longer silently dropped when the exact-alarm permission is unavailable: `AlarmScheduler.schedule` now falls back to an inexact alarm, so delivery is delayed by system batching rather than skipped entirely.

---

## [0.5.2-beta.1] - 2026-06-26

### Fixed
- Pin `actions/checkout` to SHA in `tag-release.yml` and `release.yml`. Both workflows referenced floating version tags (`@v4`, `@v7`) that no longer resolve, causing every Tag release run to fail with `startup_failure` before any job started.

---

## [0.5.1-beta.1] - 2026-06-24

### Fixed
- Custom theme hues are now applied app-wide. Previously selecting the Custom palette had no visible effect because the hue values were never passed to the theme wrapper; the app always rendered the Coral fallback.

---

## [0.5.0-beta.1] - 2026-06-24

### Added
- Tag release workflow: go to Actions > Tag release > Run workflow to create a version tag from the current main branch. The version is read from `app/build.gradle.kts` automatically; the workflow fails safely if the tag already exists, which prevents accidentally re-releasing a version.

---

## [0.4.0-beta.1] - 2026-06-18

### Added
- Release workflow: pushing a `v*` tag now builds the release APK and creates a GitHub Release with changelog notes attached. Tags containing `-` (e.g. `-beta.1`) are published as pre-releases automatically. Signing uses repository secrets (`SIGNING_KEY`, `KEY_STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`); falls back to the checked-in debug keystore when secrets are absent.

---

## [0.3.0-beta.1] - 2026-06-16

### Added
- Settings screen with Appearance and About sub-screens
- CompactThemePicker with palette grid, Light/Dark/System toggle, WCAG accessibility mode, and custom HSL builder
- What's New changelog dialog reads from bundled CHANGELOG.md
- Open-source licenses screen with tappable license links
- Subtle clickable version number on the Home screen opens the changelog
- Notification infrastructure: three-channel system (Alarm, Notification, Silent) ready to configure
- AlarmScheduler, AlarmReceiver, AlarmActionReceiver with Snooze and Dismiss actions
- BootWorker reschedules alarms after device reboot

---

## [0.2.1-beta.1] - 2026-06-14

### Added
- `docs/SETTINGS_PATTERN.md`: documents the Settings screen structure (flat list + enum-routed sub-screens), reusable composables (`SettingsSectionHeader`, `SettingsNavItem`, `SettingsSubScreenScaffold`, `SwitchRow`), the About sub-screen layout, and the "What's New" changelog dialog with its Markdown parser, modelled on GoFlo's implementation.

---

## [0.2.0-beta.1] - 2026-06-13

### Added
- `permission/PermissionHelper.kt`: Settings deep links for exact alarms (API 31+) and notifications, for apps that schedule reminders. See LESSONS.md for the "denied permission needs a Settings link" pattern.

---

## [0.1.0-beta.1] - 2026-06-03

### Added
- Initial template scaffold: Compose + Material 3 theme system, Room database setup, DataStore preferences, CI/CD workflows, accessibility tooling, and LESSONS.md
