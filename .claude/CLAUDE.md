# KitchenSync — Claude Code Instructions

When fixing a bug or solving a non-obvious problem, check `LESSONS.md` for prior art. If the fix produces a transferable lesson, add it to `LESSONS.md` in the same commit.

## Versioning

Every PR that touches app code or `supabase/*.sql` **must** add a changelog fragment. No exceptions.

### Scheme: `MAJOR.MINOR.PATCH[-prerelease]`

Version numbers communicate **compatibility risk**, not effort or importance.

| Bump | When to use |
|---|---|
| MAJOR | Breaking change: removes or changes behaviour users depend on, destructive DB migration (data loss risk), incompatible export/backup format change |
| MINOR | Backward-compatible addition: new feature, new screen, new setting, deprecation of existing behaviour |
| PATCH | Backward-compatible fix: bug fix, copy change, performance improvement, internal refactor with no user-visible impact |

Rules:
- Releasing a MINOR resets PATCH to 0 (`1.4.2 → 1.5.0`)
- Releasing a MAJOR resets MINOR and PATCH to 0 (`1.4.2 → 2.0.0`)
- Released versions are immutable — never re-tag or amend a released version
- When in doubt between MINOR and MAJOR, ask: can a user who doesn't update continue using their exported data without loss? If yes → MINOR.

Pre-release suffix: `-beta.N` (increment N for each beta on the same base version).

Current status: **beta** — all versions carry `-beta.N` until explicitly promoted.

### How to record a change (every PR)

Do **not** edit `CHANGELOG.md` or `app/build.gradle.kts`'s `versionCode`/`versionName`
directly. The Release workflow owns them, and editing them in a feature PR is the main
source of merge conflicts. Instead, add **one** fragment file at
`changelog/unreleased/<short-slug>.json`:

```json
{
  "bump": "patch",
  "added": ["..."],
  "changed": ["..."],
  "fixed": ["..."]
}
```

`bump` is required (`patch`/`minor`/`major`); include only the `added`/`changed`/`fixed`
sections that apply, each a list of one-line user-facing descriptions. CI
(`changelog-check.yml`, via `check_changelog_fragment.py`) fails the PR if no valid
fragment is added. A follow-up PR adds a new fragment, never edits one from a merged PR.
See `changelog/unreleased/README.md` for details.

### Cutting a release

The "Release" workflow (`workflow_dispatch`) first runs `consolidate_changelog.py`, which:
- gathers all fragments in `changelog/unreleased/`
- takes the highest `bump` among them and moves `versionName` on by it, resetting `-beta.N`
  to `beta.1`, and adds 1 to `versionCode`
- writes one entry at the top of `CHANGELOG.md`
- deletes the fragments it used

It pushes that commit straight to `main`, then builds, tests and publishes from it. With
no fragments it fails, since there is nothing to release. Promoting out of beta (dropping
the `-beta.N` suffix) is a manual edit.

`app/src/main/assets/CHANGELOG.md` is a copy the build makes, for What's New in the app.

### Changelog immutability rules — NO EXCEPTIONS

- **Never edit an existing entry.** Once a changelog entry is on `main`, its version string and change list are frozen. Treat them like a released tag.
- **Never reuse a version string.** If a merge conflict tempts you to keep a version number that already exists in the file, bump to the next available number instead.
- **Never delete an entry.** Even if a feature was reverted, keep the original entry and add a new entry at the top describing the revert.
- **Merge conflicts in CHANGELOG.md must preserve both sides.** When resolving a conflict, keep all entries from both branches and order them by version number (newest at top). If two branches used the same version number, keep both entries and renumber the lower-priority one.

### Examples

```
Bug fix only           → 1.4.2-beta.1 → 1.4.3-beta.1   (versionCode +1)
New feature            → 1.4.2-beta.1 → 1.5.0-beta.1   (versionCode +1)
Breaking DB migration  → 1.4.2-beta.1 → 2.0.0-beta.1   (versionCode +1)
Second beta iteration  → 1.4.2-beta.1 → 1.4.2-beta.2   (versionCode +1)
Promote to release     → 1.4.2-beta.1 → 1.4.2           (versionCode +1)
```

## Architecture Notes

- **Settings screen:** Follow the structure, reusable composables, and "What's New" changelog dialog pattern documented in `docs/SETTINGS_PATTERN.md`. Use it when building or extending the Settings feature so it stays consistent across apps built from this template.
- **UI layer:** Jetpack Compose + Material 3, MVVM with ViewModels; navigation via Compose Navigation (single Activity)
- **Data layer:** Room (SQLite) for relational data; DataStore for user preferences — always add a migration for schema changes, never use `fallbackToDestructiveMigration`
- **Theme:** 19 pre-built palettes (light, dark, system-following) plus WCAG accessibility variants and a custom HSL picker; all in `ui/theme/Color.kt`. Comfortaa, for the app name and screen titles, is bundled in `res/font` and set in `ui/theme/Type.kt`.
- **Shared look:** sizes, spacing and corners come from `KitchenSyncTypography` (each size's job is listed in `Type.kt`), `Dimens` and `KitchenSyncShapes`. Use `AppCard` (a soft fill, never an outline), `SwipeCard` where a card in a list can be acted on, `ScreenTitle`, `PinnedTitlePage` (a title that stays while its page scrolls) and `AppNameBar` (`ui/components/Screens.kt`) rather than building a new card or header. One filled button per card or screen, outlined for the next thing, text for the rest. "Selected" is always a `primaryContainer` fill with a tick, as in choreDash-Android, so the only solid `primary` on a screen is the thing to do, apart from the small heart on a favourite. The tabs on Meals sit on the app's menu and share its look instead. Meals has the first of the choreDash-style lists: `listPage` and `listCard` (`Color.kt`) give a tinted page with paler cards. Meal and food cards have no icons to tap: what each swipe does is in `SwipeAction` and Settings > Swipe actions, and anything a swipe can do must also be in the menu that pressing and holding the card opens, which is also the card's actions for screen readers (`CardDeeds.all`). `Segmented` (`ui/components/Choices.kt`) is the control for two or three choices, `ToggleChips` for any number that can be on together, and `SmallNumber` (`Forms.kt`) for a short whole number.
- **Cook screen:** what to do now and next is worked out in `ui/screens/cook/Progress.kt` and tested in `ProgressTest`. The card at the top is filled only while something is due. Steps are sorted by time, so a new time moves them: `StepHolder` keeps the step in hand still on the screen, and needs each step's row to be keyed by `PlanJob.id`.
- **Ring on both:** each phone rings its own copy of a timer, so ringing never needs a connection. For meals with `ringBoth`, `alarm/SharedTimers.kt` passes timers across inside the meal's JSON, and `CookingTogetherService` keeps the phone listening while that meal is cooked.
- **Moved food:** `Meal.moves` holds the time someone chose for a food to go in. `MealPlanner.putMoved` places it after everything else has been planned as if it hadn't moved, so nothing else can shift, even once it's ticked. The rules and wording are in `engine/MoveFood.kt`. While a step is dragged, `StepMover` holds it and `DragScale` turns distance into a time using only the steps that stay put.
- **Bells:** a step that nothing can set a timer for (`MealPlan.firstSteps` in `alarm/StepDings.kt`) has a bell on Cook for one ding just before it. `StepDinger` runs them, apart from the timers, on this phone only.
- **One-off steps:** a step added to one meal (`Meal.oneOffs`) is laid over the finished plan in `engine/OneOffSteps.kt`. The planner never sees it, so adding one can't move anything or change an oven. They're saved by id, not in a list, so two phones can add one at once.
- **Bowls:** a bowl is a `PrepStep` with `bowl` set, and its `what` is worded from that on saving, so older versions still show it. `PlannedBowl` and the ticks for each thing in a bowl are in `engine/Bowls.kt`: those ticks belong to the prep job's, which is ticked with the last one in and clears them all when unticked. When a meal is postponed, its bowls keep their numbers, and one that was filled but not used yet is `waiting` in the second meal.
- **Postponed meals:** postponing a part-cooked meal makes a second one with what's left (`engine/Postpone.kt`). Each holds the other's steps in an `OtherPart`: `Meal.finishedIn` on the first, `Meal.startedIn` on the second. `planLeft` gives the planner only what's left of each food, then puts the steps' own keys back. The parts share a favourite, `uncooked()` makes either whole again, and a rating should be shared the same way.
- **Help:** everything Settings > Help says is in `HelpPage` (`ui/planner/Help.kt`), and new users see its first page after the welcome. When you add or change something people use, change its page in the same PR. `HelpTest` fails if Help names a button, between two stars, that the app no longer has.
- **Theme reaches everything:** the top band and the chart's background come from the theme through `chartColorsFor`. Ovens and other bars keep their own hue in every theme.
- **Shared database:** `supabase/schema.sql` is the only source of truth, applied by `supabase-deploy.yml` on merge to `main`. Never change a live database directly. Every statement must be safe to run again, touch only `kitchen_*`, and keep every row, because the project may be shared with another app. Don't add `supabase/migrations`. See `supabase/README.md`.
- **Privacy defaults:** Cloud backup and device transfer are disabled in the manifest by default — re-enable intentionally if your app's data warrants it.
- **Permissions:** Only declare permissions your app actually uses. Each permission is a user-visible consent prompt and a Play Store declaration. Document the reason for each one in the manifest.

## Key Rules

- `MaterialTheme.colorScheme.error` is reserved for genuine errors and destructive confirmations — do not repurpose for general UI states
- All colour-coded states must also communicate via shape or label (not colour alone) — the Blue & Orange theme exists for red-green colour blindness (~9% of users)
- With "WCAG accessible colours" on (`LocalBeyondColour`), nothing may rely on colour at all, even where it's only reinforcing. Each bar on the timeline is a `TimelineSlot` with its own colour and `BarPattern`, chosen in Settings > Timeline (`TimelineLook`, kept on the phone); only preheating, waiting and resting start with a pattern, and in this mode every bar does, and its name (`BarKind.title`) always shows above it there. A new `BarKind` needs a slot, a pattern and a name. An outline on a bar only ever means it's selected. With the setting off, palettes needn't all meet WCAG
- Meal tag colours (`ui/theme/MealTagColors.kt`) each have a `TagPattern` for "WCAG accessible colours". A new category colour needs one, and a place in `GIVEN_OUT`. The cooking time dots are the same in every theme and get darker in even steps, so they work in black and white
- Minimum tap target: 44x44dp
- Never use `fallbackToDestructiveMigration` in the Room database config
- **Never use en dashes (–) or em dashes (—) in user-facing text.** They read as robotic. Use a period, colon, or reword the sentence instead. Hyphens in genuine compound words ("in-app", "4-digit", "built-in") are fine.
- Never hardcode colours in `TextStyle` / typography — let `MaterialTheme` propagate `LocalContentColor`

## Regression guards (unit tests)

`app/src/test` holds JUnit tests that run on the JVM in CI. They are the feature
list: each test name states one behaviour the app guarantees, in plain words.

- Keep planning, sharing and wording logic in pure Kotlin (`engine/`, `data/`,
  `ui/planner/`), never inside a composable where it can only be checked by hand.
- Any change to that logic adds or updates a test in the same PR, named for the behaviour,
  not the method.
- `WcagContrastTest` is the colour checker. It reads the real colour schemes and the
  cooking chart's colours. Any new palette, or colour that text is drawn with or on, goes
  through it. If it fails, change the colour, not the limit.

### Decisions the owner made

A test marked `@Decision("...")` protects a choice the app's owner made about how a feature
works, in plain words. When one fails, the change broke that choice.

- Ask the owner before changing the behaviour, the test or the wording of the decision.
  Never edit one to make a change pass.
- When the owner decides how something works, add a marked test in the same PR. The class
  also needs `@get:Rule val decisions = ProtectsDecisions()`. Break the behaviour once to
  see the test fail.
- If the app doesn't do what was decided, fix the app or say so. Don't write the test to match it.
- Tests live beside what they test, or in `decisions/`. What only a screen can show runs the
  real screen with Robolectric (`TimeEntryTest`, `WholeAppTest`). Who can read the shared
  tables runs `supabase/schema.sql` on a throwaway Postgres (`KitchenAccessTest`).

## Accessibility Rules (enforced by the shared `a11y_check.py` in CI)

The role check lives in android-Actions (`.github/actions/a11y-check/a11y_check.py`),
not in this repo: the shared build workflow runs that one copy for every app. Change
the check there. Colour contrast is checked separately by `WcagContrastTest`.

Every `.clickable {}` or `.combinedClickable {}` modifier **must** carry a matching `.semantics { role = Role.<Type> }` in the same modifier chain. Use the role that best describes the element:

| Role | Use for |
|---|---|
| `Role.Button` | Navigation, generic action, expand/collapse, dialog dismiss |
| `Role.RadioButton` | Mutually exclusive single-select (theme pickers, format selectors) |
| `Role.Checkbox` | Toggle with two named states where the element acts as a row wrapping a Checkbox |
| `Role.Switch` | Toggle with two named states; pair with `stateDescription` to announce current state |

Additional rules:
- Place `.semantics { role = }` **before** `.clickable {}` in the chain when the clickable lambda is longer than a few lines, so the CI window check can find it.
- When the parent Row/Box handles the click, set the inner `Checkbox` / `RadioButton` to `onClick = null` to prevent double-focus.
- `clearAndSetSemantics { }` must also include `role = Role.<Type>` — it replaces all child semantics, so the role must be re-declared there.
- Status text that appears or changes in response to user action needs `Modifier.semantics { liveRegion = LiveRegionMode.Assertive }` (errors) or `LiveRegionMode.Polite` (non-urgent feedback).
- Icon-only interactive controls (FABs, icon-only buttons outside of `IconButton`) need `Modifier.semantics { contentDescription = "<action label>" }` on the container itself.
- To run it before pushing, clone android-Actions beside this repo, then run `python3 ../android-Actions/.github/actions/a11y-check/a11y_check.py` from the repo root.
