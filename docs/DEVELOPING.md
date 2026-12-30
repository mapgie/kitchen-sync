# Working on the code

## How it fits together

```
app/src/main/java/com/mapgie/kitchensync/
├── engine/                   # Works out the timed plan. Pure Kotlin, no Android
│   ├── MealPlanner.kt        #   planMeal(): the whole plan for one meal
│   ├── OvenChooser.kt        #   Which oven and temperature each tray gets
│   ├── SharedOven.kt         #   Times for food in an oven that isn't at its own temperature
│   ├── Timing.kt             #   Minutes, clock times and pack portions
│   └── MealPlan.kt           #   What a plan is made of
├── alarm/                    # Timers people set. CookTimers.kt says which are offered, without Android
├── data/
│   ├── model/                # Foods, meals and settings, and the web planner's JSON
│   ├── planner/              # Saving foods and meals, and changes waiting to be shared
│   ├── sharing/              # Sign-in, and keeping in step with the other phones
│   ├── db/                   # Room: planner documents and saved custom colour themes
│   └── preferences/          # DataStore settings
└── ui/
    ├── planner/              # What the planner's screens share: view model and wording. Help.kt is all of Help's words
    ├── components/           # Form fields and cards
    └── screens/              # cook, meals, foods, settings, help, licenses
```

The app grew out of an earlier web meal planner. It uses the same file format, and
the engine has to give the same plans. `MealPlannerParityTest`
checks it against plans the web planner made for the made-up meals in
`app/src/test/resources/engine/cases.json`.

The shared database is described in [supabase/README.md](../supabase/README.md), which
also covers changing it.

This repository is public. Keep real meals, database addresses, keys and
signing keys out of it.

## Build

The Gradle wrapper isn't committed, so use an installed Gradle 8.13 or newer with JDK 17.

```bash
gradle assembleDebug
gradle test
gradle lintDebug
python3 check_changelog_fragment.py   # the change has a valid changelog fragment
```

## Releases

Run **Actions > Release**. It turns the fragments in `changelog/unreleased/` into
the next version and its `CHANGELOG.md` entry, tags it, and publishes the APK. It
stops if there are no fragments, as there is nothing new to release.

Releases need a signing key that only you have. The `debug.keystore` in this
repository is public, so anyone could sign an "update" with it, and the workflow
refuses to publish with it. Make a key once, on your own computer:

```bash
keytool -genkeypair -keystore kitchen-sync.jks -alias kitchen-sync -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 kitchen-sync.jks   # on a Mac: base64 -i kitchen-sync.jks
```

Then add four repository secrets, under **Settings > Secrets and variables > Actions**:

| Secret | Value |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | The output of the `base64` command |
| `RELEASE_STORE_PASSWORD` | The password you chose |
| `RELEASE_KEY_ALIAS` | `kitchen-sync` |
| `RELEASE_KEY_PASSWORD` | The same password, unless you set another for the key |

Keep the `.jks` file and its password somewhere safe, such as a password manager.
Without them you can't make an update that installs over the app.

---

## Theme System

Built-in colour palettes, each with light + dark + system-following variants:

**Classic:** Peach & Lilac (the standard one, matching the icon), Coral, Teal, Sage  
**Fun:** Summer Candy, Beach Vibes, Peach Melba, All-Night Disco Party, Metal Chic, Whimsy Whispers, Colour Me Happy  
**Bold:** Dragon Fire, Midnight Neon  
**Accessibility:** High Contrast (light + dark), Blue & Orange (deuteranopia/protanopia safe)  
**Custom:** HSL hue picker generates a full M3 scheme dynamically

To use a palette in code:
```kotlin
AppTheme(appTheme = AppTheme.PEACH_LILAC) { … }
```

To add a new palette:
1. Add an entry to the `AppTheme` enum in `Color.kt`
2. Define the `lightColorScheme` / `darkColorScheme` values
3. Add a branch to `colorSchemeFor()` and `standardColorSchemeFor()`
4. Run `gradle testDebugUnitTest --tests "*WcagContrastTest"`, which checks that its text is easy to read

**Do NOT rename existing enum entries** — the name is persisted to DataStore.

---

## Versioning

Every PR that touches app code must add a changelog fragment in `changelog/unreleased/`. See [`CLAUDE.md`](../.claude/CLAUDE.md) for the full policy. The `changelog-check.yml` CI workflow enforces this.

| Bump | When |
|---|---|
| MAJOR | Breaking change, destructive DB migration, incompatible export format |
| MINOR | New feature, new screen, new setting |
| PATCH | Bug fix, copy change, refactor with no user-visible impact |

---

## Accessibility

These checks run on every pull request:

- **Colours:** `WcagContrastTest` reads the real palettes and the timeline on the Cook screen, and fails if text is too close to its background. With "WCAG accessible colours" on, text has to reach 7:1 in every built-in palette and in custom themes.
- **Not colour alone:** with that setting on, every bar on the timeline also has its own pattern, and its name above it. `TimelineLookTest` and `BarLabelsTest` fail if two share one, and `TimelineBarsTest` checks the names are drawn.
- **Meal tags:** with the same setting on, each tag colour has its own fine pattern. `MealColoursTest` checks it's drawn, and `WcagContrastTest` checks the text on it and the steps between the cooking time dots.
- **Screen readers:** `a11y_check.py` will fail if any `.clickable {}` or `.combinedClickable {}` modifier lacks a `.semantics { role = Role.* }` declaration in the same modifier chain.

`a11y_check.py` is shared by a few apps, so it lives in [android-Actions](https://github.com/mapgie/android-Actions). To run it yourself, clone that beside this repository:
```bash
python3 ../android-Actions/.github/actions/a11y-check/a11y_check.py
```

See [`CLAUDE.md`](../.claude/CLAUDE.md) for the full accessibility rules.

---

## CI/CD

| Workflow | Trigger | What it does |
|---|---|---|
| `build.yml` | PR or manual | a11y check → build → version check → tests → lint → optional release |
| `changelog-check.yml` | PR | Fails if code changed but no changelog fragment was added |
| `release.yml` | Manual | Turns the fragments into the next version and publishes it as a signed APK |
| `supabase-deploy.yml` | Merge that changes `schema.sql`, or manual | Applies `schema.sql` to your database. Off until its secret is set |
| `codeql.yml` | Push/PR/weekly | GitHub CodeQL security scan |
| `license-sync.yml` | PR (deps changed) | Fails if `libs.versions.toml` changed but `LicensesScreen.kt` wasn't updated |

---

## Privacy Defaults

The manifest ships with cloud backup and device transfer **disabled**. If your app does not handle sensitive data and you want system backup enabled, remove `android:allowBackup="false"` and clear `backup_rules.xml` and `data_extraction_rules.xml`.
