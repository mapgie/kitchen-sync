# Kitchen Sync

An Android app for planning a meal and cooking it on time. Tell it what you're
cooking and when you want to eat, and it works out when each thing goes in,
gets turned, comes out and rests, across the ovens and hob you have.

Everything stays on your phone. If you want, two or more phones can share the same
foods, meals and ticks through a free database of your own.

- [Install the app](#install-the-app)
- [Cook your first meal](#cook-your-first-meal)
- [Share it with another phone](#share-it-with-another-phone)
- [Working on the code](#working-on-the-code)

## Install the app

You need a phone or tablet with Android 8 or newer.

**From a release.** Open [Releases](https://github.com/mapgie/kitchen-sync/releases)
on your phone, download the newest `.apk` and open it. Android asks you to allow
installs from your browser the first time.

**If there's no release there yet,** build it on a computer:

1. Install [Android Studio](https://developer.android.com/studio).
2. Choose **Clone Repository** and enter `https://github.com/mapgie/kitchen-sync.git`.
3. Wait for it to finish loading the project.
4. [Connect your phone](https://developer.android.com/studio/run/device) and press **Run**.

A copy you built can't be updated by a release, because they're signed with different
keys. To move over, use **Settings > Import and export > Save a copy**, uninstall it,
install the release, and choose that file there.

## Cook your first meal

The app explains itself as well. You see **How it works** once after the welcome, and **Settings > Help**
has that and a page on each part of the app.

The app has no foods in it yet, so the first meal takes the longest. Foods are saved for
next time. **Cook** lists the three steps to get there, and ticks each one off.

When you first open the app, choose **Set up my kitchen**. If someone already shares a kitchen
with you, choose **Join a kitchen someone shares** instead
([you'll need their details](#share-it-with-another-phone)). To move from another phone, choose
**Open a saved copy**. **Skip for now** goes straight in, and you can do any of these later.

1. **Describe your kitchen.** Add your appliances and remove any you don't have. Open each one
   to say what you use it for, how many trays or rings it has, and whether an oven has a fan. A
   combination oven is one appliance that bakes, grills and microwaves. Set your **Household
   size**, in adults and children, and meals will use it. It's all in **Settings > Kitchen**
   too, where you can also say if the temperatures on your foods aren't for the kind of oven
   you have.
2. **Add your foods.** In **Foods**, add each thing you're cooking. The time and
   temperature on the pack are enough to begin with. For each cooking step, choose the
   **Method** by what it uses: oven, grill, hob or microwave. To see it as roasting or
   boiling, type that in **What you call it**.
   For something to do part-way, such as adding butter, use **Special instructions**. If
   the food has more than one cooking step, choose which one it's for.
3. **Plan the meal.** In **Meals**, choose **Plan a meal**, pick a time to serve, and
   add the foods. For a party or batch cooking, tap the line that says how many people it's
   for and change it for that meal. Change **Day** to plan ahead: it waits under **Upcoming**, and
   moves to **Past** once its day is over.
   To label meals breakfast, lunch, dinner or snack, turn on **Show mealtime indicators** in
   **Settings > Appearance**.
4. **Cook.** The **Cook** screen says when to start and what to do next. Tick jobs
   off as you go. To cook before or after the time you planned, choose
   **Start now** there, and every time moves so that the first step is now. If you run
   late, tap a time and enter when you really did it, and the rest moves to fit.

To fit in something the plan doesn't have, such as reheating leftovers, choose **Add a step** on
**Cook**. Say how long it takes, when, and where. Each oven shows how hot it is and whether there's
room, and one that's off gets a step to heat it. Nothing already in the plan moves, and no oven's
temperature changes. **Change** beside the step edits or removes it. It's for this meal only, so
Make again leaves it out. If two phones share your meals, update Kitchen Sync on both, because an
older version doesn't show added steps, and choosing Start again there removes them.

In **Meals**, tap a meal for today or later to cook it, or a past one to look back at it. The tabs at
the bottom switch between Upcoming, Past and Favourites. You can also swipe along them, or anywhere
there isn't a card.

To find a meal, tap the magnifying glass and type part of its name, or of a food in it. It looks
through upcoming and past meals together. It finds meal tags too, and mealtimes such as "lunch" if
you show those. With more than one word, it finds the meals that have them all.

Swipe a food or meal to the right, then tap **Favourite**. To take it off, do the same and tap
**Remove**. Favourite foods come first when you plan a meal.

Swipe a meal to the left for **Edit** and **Make again**, or a food for **Edit**. Nothing happens
until you tap. Make again asks for a day and time, and the first meal stays as it was. Start a swipe
a little way in from the side of the screen, as Android uses the very edge to go back. Choose what
each swipe does on your phone in **Settings > Swipe actions**.

If you'd rather not swipe, press and hold a card for a menu of the same things. A meal's menu also
has **View**, which shows its foods, Timeline and steps, and what was ticked. Tap a food to edit it.

You can add your own methods, food categories and prep jobs in **Settings > Lists and
tags**. If you add a method, set **What it uses** there too, or the plan won't give it an
oven or a hob ring.

### Meal tags and colours

Meals can have tags of their own, separate from the ones on foods. In **Settings > Meal tags**,
add a tag category, such as Cuisine or Season, and the tags in it. **Tags** then appears when you
plan or edit a meal. If two phones share your meals, update Kitchen Sync on both before you make
tags, because an older version can remove them.

These are in **Settings > Appearance**. They're all off to start with, and each phone has its own:

- **Colour meals by tag** gives the date on each meal the colour of its tag. Pick which tag
  category to use. If a meal has more than one of its tags, the one highest in the list counts.
- **Show the tag on each meal** appears once that is on, and adds the tag's name as a small badge.
- **Show cooking time dots** adds a dot by each meal's length, from green for quick to dark red
  for 2 hours or more.

### Foods that share an oven

The plan gives each food an oven at its own temperature if it can. When foods have to share and want
different temperatures, Cook asks how hot the oven should be. It suggests the hottest, and shows what
each choice does to the other foods. Choose one before you start. You can change it until you tick off
the preheat or put food in, and from then on it stays put.

- If you've saved a time for that temperature with the food, the plan uses it. Otherwise it estimates
  one, so check that food early.
- It only estimates within 20°C of the food's own temperature. Beyond that the time stays the same,
  and it tells you to watch the food.
- Meat, fish and anything that rests never get less time on an estimate. For this, give raw food a
  category marked as raw, or a tag such as "pork" or "chicken".

### Doing a food later

On **Cook**, press and hold a step and drag it down to do it later, or up to do it sooner. It saves when you
let go, and **Undo** stays beside it until you tick it. The food's other steps move with it, and so does
heating its oven if it's the first food in. Other foods and serving time stay where they are.

- To choose an exact time, or if you can't drag, tap the step's time and choose **I'll do this at**.
  **I did this at** is for a step you've already done, and ticks it off.
- If the food will be ready after serving, Cook says how late and offers to move serving.
- Once a food is cooking, its later steps can't be moved. Heating an oven and prep can't be dragged either: move the food.
- Moving a food never changes its oven or temperature. If the oven would be too full, **Check before you start** says so.
- The move is on every phone that shares your kitchen. **Start again** and **Make again** forget it.

### Timers

Nothing rings unless you set it. When you tick off a step with a wait of 5 minutes or more after
it, **Set timer** appears until you tick off the step it's for. Choose the whole wait or the time
remaining. Short steps that lead straight on to more cooking, such as searing before the oven,
don't offer one. Food with something to do part-way, such as a turn, also offers one for its whole cooking time.
Each step only ever has one timer. While the one for the end of cooking is running, turning the food doesn't ask for another.

Not going to do a step, such as a turn? Choose **Skip**. It stays in the list, marked Skipped, its
timer stops and nothing else moves. **Undo** brings it back. Putting food in, taking it out and
heating the oven can't be skipped.

A step with nothing before it, such as heating the oven or putting the first food on, can't have a
timer yet, so it has a small **bell** instead. Tap it for one ding and a buzz just before the step is due.
There's nothing to dismiss. It's 5 seconds before, or up to 5 minutes if you change it in **Settings > Timers**.
There are nine sounds to choose from there too. Tap one to hear it.

- It works with the phone locked or another app open, and uses the alarm volume, so it's heard on silent.
- It follows the plan: a step that's ticked, skipped or moved never dings at its old time.
- It's only on the phone where you tapped the bell, and stays quiet while a timer is ringing.

The **Timers** tab has quick timers for anything else, which you can name, and lists what's running. Under **Recent** are the last 20 that ended on
this phone, and whether each rang, was cancelled or stopped. **Start again** sets a new one with the same name and length. Choose your own
quick timers in **Settings > Timers**.

**Cooking with someone?** Turn on **Ring on both phones** when you plan or change a meal. It's off
until you do. A timer either of you sets for that meal then rings on both phones, and **Dismiss**
or **Cancel** on one stops it on both. Quick timers only ring on the phone that set them.

- Both phones need to be [sharing](#share-it-with-another-phone), and to have had Kitchen Sync open
  at some point since half an hour before the first step. After that they listen with the screen
  off, and a quiet notification says so, until you tick off serving up or two hours after it was due.
- Each timer says **On both phones** once the other phone has it. From then on it rings there even
  without a connection, but Dismiss, Cancel and other changes need one to get across.

- A finished timer rings for up to 2 minutes, or until you choose **Dismiss**. It fills the
  screen on a locked phone or in the app. If you're using another app, it's a notification.
- Allow notifications when the app asks. Without them it may not ring.
- After a restart, unlock the phone once so running timers can be set again.
- Some phones stop apps running in the background to save battery. If a timer doesn't ring, let
  Kitchen Sync use the battery without limits in your phone's own settings.

Meals and foods stay on your phone, and Android's own backup is turned off for them. Use
**Settings > Import and export > Save a copy** now and then.

## Share it with another phone

This needs a free Supabase project, set up once. Follow
[supabase/README.md](supabase/README.md). You can do it any time and keep what's on your phone.

While the app is open, ticks and times from the other phone arrive within seconds. A timer rings
only on the phone that set it, unless its meal is set to [ring on both](#timers). Ticking off the
step it's for ends it, on either phone.

---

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

The shared database is described in [supabase/README.md](supabase/README.md), which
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

Every PR that touches app code must add a changelog fragment in `changelog/unreleased/`. See `CLAUDE.md` for the full policy. The `changelog-check.yml` CI workflow enforces this.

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

See `CLAUDE.md` for the full accessibility rules.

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

