<div align="center">

<img src="docs/images/logo.svg" width="112" alt="">

# Kitchen Sync

**The Android app that gets the whole meal to the table at the same time.**

Free and open source. No ads, no account, no tracking.

[See what it does](#what-it-does) · [Get the app](#install-the-app) · [Set it up](#set-up-and-first-meal) · [Buy me a coffee](https://github.com/sponsors/mapgie)

</div>

![Three phones showing Kitchen Sync. In the middle, the Cook screen says to roast the honey carrots now and turn the potatoes in 4 minutes. On the left is the timeline for two ovens and the hob, and on the right are the week's meals.](docs/images/hero.webp)

The chicken needs 80 minutes and a rest. The potatoes want a hotter oven. The beans take six minutes,
and nobody remembered the gravy.

Cooking each of those is easy. Working backwards from half past six to find out when to start them all is
the hard part, and it's the part Kitchen Sync does. Tell it what you're cooking and when you want to eat. It works
out when each thing goes in, gets turned, comes out and rests, using the ovens and hob rings you actually have.

## What it does

### Tells you what to do now, and what's next

No scrolling through four recipes with floury hands. One card has the next job on it. Tick it off, and
the one after takes its place. Underneath, a timeline shows every oven and ring, with a line for where you are.

<p align="center">
<img src="docs/images/cook.webp" width="270" alt="The Cook screen. A large purple card says: Now, roast the honey carrots, into the main oven for 30 minutes. Below it, the next step is to turn the potatoes.">
<img src="docs/images/timeline.webp" width="270" alt="The timeline, with a row for each food. The main oven is at 200 degrees, the top oven is at 180 degrees, and there's a box for the hob.">
</p>

### Copes when dinner doesn't go to plan

- **Running late?** Enter when you really did a step, and what follows moves to fit.
- **Hungry early?** Press **Start now**, and every time moves so the first step is this minute.
- **Changed your mind?** Drag a food later or sooner. Everything else stays put.
- **Two foods, one oven, different temperatures?** It shows what each choice does to the other foods, and you pick.

### Plans the week, and remembers what worked

Save a food once, with the time and temperature from its pack, and use it in any meal. Favourite the good
meals, search the old ones, and make them again on another day. Colour them by cuisine, season or whatever
tags you like. When it's served, give it a star rating and add a photo, and next time you'll see how it went.

<p align="center">
<img src="docs/images/meals.webp" width="270" alt="The Meals screen, with a card for each day. The date is coloured by cuisine, and the card shows when to start, when to serve and what's in the meal.">
<img src="docs/images/plan.webp" width="270" alt="Planning a meal: a name, a day, a serving time, how many people it's for, and a list of foods to tick.">
</p>

### Only makes a noise when you ask

Nothing rings unless you set it. Tick off a step with a long wait and it offers a timer that's already the right length. Cooking with
someone? Both phones can share the plan and the ticks, and ring together, through a free database that's yours alone.

### Looks how you like it

Thirteen colour themes, each in light and dark, plus two made for accessibility. Or mix your own.

![Five phones showing the Meals screen in blue, dark red, green, dark neon pink and candy pink themes.](docs/images/themes.webp)

### Doesn't rely on colour

Turn on **WCAG accessible colours** for stronger contrast. Every bar on the timeline gets its own pattern and its name, and so do
the tag colours on your meals. Everything a swipe does is also in a menu, and works with a screen reader.

<p align="center">
<img src="docs/images/patterns-timeline.webp" width="270" alt="The timeline with accessible colours on. Ovens have dashed bars, the hob has dots, resting has stripes, and each bar has its name above it.">
<img src="docs/images/patterns-meals.webp" width="270" alt="The Meals screen with accessible colours on. Each tag colour has a pattern: dots, squares, zigzags or pluses.">
</p>

### Keeps your meals to yourself

Everything stays on your phone, and the app works without a connection. There's no company server, because there's no company.
If you share with another phone, it goes through a database you own. Photos of your meals are never shared.

## Install the app

Kitchen Sync is in beta, and works on phones and tablets with Android 8 or newer.

**There isn't a ready-made download yet.** For now you need a computer to put it on your phone:

1. Install [Android Studio](https://developer.android.com/studio), which is free.
2. Choose **Clone Repository** and enter `https://github.com/mapgie/kitchen-sync.git`.
3. Wait for it to finish loading the project.
4. [Connect your phone](https://developer.android.com/studio/run/device) and press **Run**.

**Rather wait for the download?** Press **Watch** at the top of this page, then **Custom** and
**Releases**, and GitHub will tell you when the first one is out. You'll need to be signed in.

<details>
<summary>Moving from a copy you built to a release later</summary>

A copy you built can't be updated by a release, because they're signed with different
keys. To move over, use **Settings > Import and export > Save a copy**, uninstall it,
install the release, and choose that file there.

</details>

## Set up and first meal

The first meal takes the longest, because the app has no foods in it yet. They're saved for next time.

1. **Describe your kitchen.** Choose **Set up my kitchen** when you first open the app. Say which appliances you have, how many
   trays and rings they hold, and how many people you cook for.
2. **Add your foods.** In **Foods**, add each thing you're cooking. The time and temperature on the
   pack are enough to begin with.
3. **Plan the meal.** In **Meals**, choose **Plan a meal**, pick a time to serve, and tick the foods.
4. **Cook.** The **Cook** screen takes it from there.

- **[The full guide](docs/GUIDE.md)** covers everything: shared ovens, timers, tags, moving a food and more.
  The app has the same help in **Settings > Help**.
- **[Share it with another phone](supabase/README.md)** walks you through setting up your free database, once.

## If it saves your dinner

Kitchen Sync is free, and nothing in it is locked behind a payment. If it's earned a place in
your kitchen, you can say thanks here:

<p align="center">
<a href="https://github.com/sponsors/mapgie"><b>☕ Buy me a coffee</b></a>
</p>

No money to spare? These help too:

- **Star this repository**, so other people find it.
- **Tell someone** who always serves the potatoes ten minutes after everything else.
- **[Say what's broken or missing](https://github.com/mapgie/kitchen-sync/issues)**. You don't need to know any code.

## Working on the code

Kitchen Sync is written in Kotlin with Jetpack Compose. [DEVELOPING.md](docs/DEVELOPING.md) covers how it fits together,
building it, the checks and releases. It's shared under the [GPL 3.0 licence](LICENSE).
