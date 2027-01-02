package com.mapgie.kitchensync.ui.planner

enum class HelpGroup(val title: String) { START("Start here"), COOKING("While you cook"), PLANNING("Before you cook"), PHONE("Your phone") }

/** A small copy of something on Cook, or a button, to go with the words. */
enum class HelpSample { TICKED, TO_TICK, SKIP, SET_TIMER, TIMER_ON_STEP, BELL, NOTIFICATIONS }

/** One thing to know. **Two stars** go around the exact words on a button or title, which HelpTest looks for in the app. */
data class HelpPoint(val title: String, val text: String, val sample: HelpSample? = null)

/**
 * What Settings > Help says, in order. [HOW_IT_WORKS] is what new users see first as well, so there's one copy of it.
 *
 * It has to make sense to anyone, on one phone, without an account.
 */
enum class HelpPage(val group: HelpGroup, val title: String, val about: String, val points: List<HelpPoint>) {
    HOW_IT_WORKS(
        HelpGroup.START, "How it works", "Four things to know first",
        listOf(
            HelpPoint("Cook tells you what to do", "Pick a meal and when to serve it. The card at the top of **Cook** shows what to do now, and what’s next."),
            HelpPoint("Tick each step as you do it", "Did it at another time? Tap the time to change it, and what follows moves to fit.", HelpSample.TICKED),
            HelpPoint(
                "Nothing rings unless you ask",
                "Tick off a step with a long wait after it to set a timer. Before a first step, such as heating the oven, tap its small bell for a ding.",
                HelpSample.SET_TIMER,
            ),
            HelpPoint("Press and hold a meal or food", "It opens a menu of everything you can do with it. Swiping sideways is quicker for the usual ones."),
        ),
    ),
    COOKING(
        HelpGroup.COOKING, "Cooking a meal", "Now and next, ticks, and Start now",
        listOf(
            HelpPoint("Which meal you’re cooking", "Cook opens on your next meal. To cook another, tap the meal’s name at the top and choose it."),
            HelpPoint("What to do now", "The card at the top fills with colour when something is due. Choose **Done** there, or tick the step in the list. They do the same."),
            HelpPoint("What’s next", "It’s under what to do now. In the list, those steps say **Now** and **Next**."),
            HelpPoint(
                "Starting early or late",
                "Choose **Start now**. It says when you’ll be eating first, then moves every time so that the first step is now. The button goes once you’ve begun.",
            ),
            HelpPoint("Prep", "Prep you chose to finish first is in its own list, **Prep to do first**. Any other prep is in with the cooking, in the order to do it."),
            HelpPoint("How much to cook", "**How much to make** says how much of each pack to use, for foods where you’ve said how far a pack goes."),
        ),
    ),
    CHANGES(
        HelpGroup.COOKING, "When plans change", "Running late, moving a food, skipping",
        listOf(
            HelpPoint(
                "You did a step early or late",
                "Tap its time, and choose **I did this at** if it asks. Enter the real time, or choose **Just now**. That ticks it, and what follows moves to fit. The step stays where it is on the screen, and says **Last changed**.",
                HelpSample.TO_TICK,
            ),
            HelpPoint(
                "You want to do a food later or sooner",
                "Press and hold one of its steps and drag it. Or tap the step’s time and choose **I’ll do this at**. The food’s other steps go with it, and other foods stay where they are. " +
                    "**Undo** is beside the step until you tick it. Once a food is cooking, its later steps can’t be moved.",
            ),
            HelpPoint("You ticked something by mistake", "Tap the box again to clear it. If you entered a time, that goes too, and the plan moves back."),
            HelpPoint("Dinner is going to be late", "Cook says by how much, with a button to move serving to match."),
            HelpPoint("You want to eat at another time", "At the top of Cook, choose **Change** beside the serving time."),
            HelpPoint(
                "You’re not doing a step",
                "Choose **Skip**. It stays in the list and nothing else moves. **Undo** brings it back. Putting food in, taking it out and heating the oven can’t be skipped.",
                HelpSample.SKIP,
            ),
            HelpPoint(
                "You want to fit something in",
                "Choose **Add a step** above the list, to reheat leftovers for example. Each oven shows how hot it is and whether there’s room. It’s for this meal only, and nothing already planned moves.",
            ),
            HelpPoint(
                "You want to finish it tomorrow",
                "Choose **Change meal**, turn on **Let me postpone this meal** and save. **Postpone** is then above the list. It makes a second meal with the steps you haven’t done, on the day and time you choose. " +
                    "What you’ve done stays on today’s, and timers that are running still ring. To undo it, delete the second meal. Check whether anything needs to go in the fridge.",
            ),
            HelpPoint("You want different foods", "Choose **Change meal** above the list."),
            HelpPoint("You want to begin again", "**Start again** clears every tick and time for this meal."),
        ),
    ),
    TIMERS(
        HelpGroup.COOKING, "Timers and dings", "What rings, when, and if it didn’t",
        listOf(
            HelpPoint(
                "A timer for a step",
                "Tick off a step with a wait of 5 minutes or more, and **Set timer** appears. Choose the whole wait, or the time remaining. Ticking off the step it’s for ends the timer.",
                HelpSample.TIMER_ON_STEP,
            ),
            HelpPoint("A timer for anything else", "The **Timers** tab has quick timers. You can name one, and **Start again** sets a recent one again. Choose the lengths in Settings, Timers."),
            HelpPoint(
                "Ring on both phones",
                "Turn on **Ring on both phones** when you plan or change a meal, and a timer set for it on one phone rings on the other too. **Dismiss** or **Cancel** stops both. " +
                    "Both phones need to be sharing, and to have opened Kitchen Sync since you started cooking. Quick timers stay on the phone that set them.",
            ),
            HelpPoint("When a timer finishes", "It rings for up to 2 minutes, or until you choose **Dismiss**. It fills the screen on a locked phone. In another app, it’s a notification."),
            HelpPoint(
                "A ding before a step",
                "A step with nothing before it, such as heating the oven, has a small bell instead. Tap it for one ding and a buzz just before the step is due. It’s heard on silent too, and there’s nothing to dismiss. " +
                    "Choose how long before under **Ding before a step** in Settings, Timers, and which sound under **Ding sound**.",
                HelpSample.BELL,
            ),
            HelpPoint(
                "If a timer didn’t ring",
                "Check that notifications are allowed for Kitchen Sync. After a restart, unlock the phone once. If your phone stops apps to save battery, let this one run without limits in the phone’s own settings.",
                HelpSample.NOTIFICATIONS,
            ),
        ),
    ),
    TIMELINE(
        HelpGroup.COOKING, "The timeline", "Reading the bars, and tapping them",
        listOf(
            HelpPoint("What it shows", "Time runs from left to right. There’s a box for each oven, one for the hob, grill and microwave, and more for prep and resting if you have them. The upright line that moves is the time now."),
            HelpPoint("Tap a bar for its times", "What it is, how long it takes, and when it starts and ends appear underneath. Tap it again to clear them."),
            HelpPoint("The small rings", "A ring on a bar is something to do part-way, such as a turn. Its time shows when you tap the bar."),
            HelpPoint("Colours and patterns", "The key under the timeline says what each one means. Change them in Settings, Timeline."),
            HelpPoint("Where waiting and resting go", "Beside the oven time, or in a box of their own. Choose under **Show waiting and resting** in Settings, Kitchen, or for a single meal."),
        ),
    ),
    OVENS(
        HelpGroup.COOKING, "Ovens and temperatures", "Sharing an oven, and fan ovens",
        listOf(
            HelpPoint("Which oven to use", "The plan chooses, and gives each food an oven at its own temperature if it can. To choose yourself, edit the meal and set **Oven** on that food."),
            HelpPoint(
                "When foods have to share",
                "If they want different temperatures, Cook asks how hot the oven should be, and shows what each choice does to the other foods. You can change it until you tick off the preheat or put food in.",
            ),
            HelpPoint(
                "Times that change with the temperature",
                "If you’ve saved a time for that temperature with the food, the plan uses it. If not, it estimates one, so check that food early. Meat, fish and food that rests never get less time on an estimate. " +
                    "For that, give raw food a category marked as raw, or a tag such as chicken.",
            ),
            HelpPoint("Fan ovens", "In Settings, Kitchen, say which ovens have a fan, and whether the temperatures on your foods are for one. The plan changes them by 20°C for the other kind."),
            HelpPoint("When something is broken or away", "In Settings, Kitchen, open the appliance and turn on **Out of use**. For one meal only, take it off under **Appliances for this meal**."),
            HelpPoint("Check before you start", "A card with this title means something doesn’t fit, such as too many trays. The plan still works, but look at that part first."),
        ),
    ),
    FOODS(
        HelpGroup.PLANNING, "Your foods", "Times, steps, prep and resting",
        listOf(
            HelpPoint("The quickest way to add one", "Give it a name and one cooking step, with the time and temperature from the pack. That’s enough to plan with."),
            HelpPoint(
                "Food cooked in stages",
                "Choose **Add a cooking step** for each stage, such as sear, then oven. **Method** is what it uses: the oven, grill, hob or microwave. Under **What you call it (optional)**, type roast or simmer to see that instead.",
            ),
            HelpPoint("Something to do part-way", "Use **Special instructions** for turning, stirring or adding butter. Choose when, and which cooking step it belongs to."),
            HelpPoint("Prep and waiting", "Under **Prep**, add jobs such as peeling. For taking meat out of the fridge, tick **It’s just waiting, my hands are free**."),
            HelpPoint("Resting", "Under **Finishing**, add resting and say how many minutes. The plan takes the food out early enough."),
            HelpPoint("Time by weight", "For a joint of meat, tick **Time depends on weight** and give the minutes per 100g. You can enter the real weight on each meal."),
            HelpPoint("How far a pack goes", "Fill in **How far it goes**, and Cook says how much of the pack to use for the people you’re feeding."),
        ),
    ),
    PLANNING(
        HelpGroup.PLANNING, "Planning a meal", "How many people, prep, and Make again",
        listOf(
            HelpPoint("The basics", "In Meals, choose **Plan a meal**. Pick a day and a time to serve, add your foods, and save. The timings are then on Cook."),
            HelpPoint("How many people it’s for", "It starts with the household size from Settings, Kitchen. Tap the line that says how many to change it for this meal, or to cook extra for more days."),
            HelpPoint("Prep first, or alongside", "**Yes, do it before** gives you a list to finish before you start. **No, do it alongside** fits each job in while other things cook. You can choose for one food too."),
            HelpPoint("Cooking a meal again", "Swipe the meal to the left and tap **Make again**, then choose a day and time. The first meal stays as it was."),
            HelpPoint("Breakfast, lunch or dinner", "To label meals, turn on **Show mealtime indicators** in Settings, Foods and meals."),
        ),
    ),
    MEALS(
        HelpGroup.PLANNING, "Finding and changing meals", "Search, swipes, press and hold, tags",
        listOf(
            HelpPoint("Where meals are", "**Upcoming** has today and later. A meal moves to **Past** once its day is over. **Favourites** has the ones you chose, whatever their day."),
            HelpPoint("Tap a meal", "One for today or later opens on Cook. A past one opens to look back at."),
            HelpPoint(
                "When you last cooked something",
                "Open a food to see when you last cooked it. For a meal, press and hold it and choose **View**. It goes by the meal’s name, so it finds the last time you made it. " +
                    "To see it in the lists too, turn on **Show last cooked on cards** in Settings, Foods and meals. " +
                    "A meal counts once you tick any of its steps. " +
                    "If you cooked one without ticking, open it from Past and choose **Yes, I cooked it**.",
            ),
            HelpPoint("Press and hold a meal or food", "It opens a menu of everything you can do. With a screen reader, the same things are in the card’s actions."),
            HelpPoint("Swipe a meal or food", "Swiping uncovers buttons, and nothing happens until you tap one. To begin with, right is for favourites, and left is to edit or make again. Choose your own in Settings, Swipe actions."),
            HelpPoint("Search", "Tap the magnifying glass in Meals. It finds names, foods and tags, in past and upcoming meals. With more than one word, it finds meals that have them all."),
            HelpPoint("Tags and colours", "Make your own tags in Settings, Meal tags, such as a season or a cuisine. To colour meals by them, turn on **Colour meals by tag** in Settings, Appearance."),
        ),
    ),
    SHARING(
        HelpGroup.PHONE, "Sharing and saving a copy", "Two phones, or moving to a new one",
        listOf(
            HelpPoint("Everything stays on your phone", "There’s no account, and Android’s own backup is turned off for this app. If you lose the phone, you lose your foods and meals, unless you’ve saved a copy or you share them."),
            HelpPoint("Save a copy", "In Settings, Import and export, choose **Save a copy** now and then. Keep the file somewhere other than this phone."),
            HelpPoint("Move to another phone", "Save a copy, and send yourself the file. On the new phone, choose **Open a saved copy** when you first open the app, or **Choose a file** in Settings, Import and export."),
            HelpPoint(
                "Share with another phone",
                "Two or more phones can have the same foods, meals and ticks, through a free online database of your own. Someone has to set that up once. The steps are in supabase/README.md at github.com/mapgie/kitchen-sync.",
            ),
            HelpPoint("What isn’t shared", "Colours, swipes, quick timers and bells are for each phone. A timer rings on the phone that set it, unless its meal is set to ring on both."),
        ),
    ),
    SEEING(
        HelpGroup.PHONE, "Easier to see and hear", "Accessible colours, patterns, large text",
        listOf(
            HelpPoint("Colours that are easier to read", "In Settings, Appearance, turn on **WCAG accessible colours**. Text stands out more in every theme, and nothing relies on colour alone."),
            HelpPoint("Patterns on the timeline", "In Settings, Timeline, turn on **All patterns**, or choose one for each bar."),
            HelpPoint("Light or dark", "Choose under **Brightness** in Settings, Appearance."),
            HelpPoint("Larger text", "The app follows the text size in your phone’s own settings."),
            HelpPoint("If you may not hear a timer", "Your phone buzzes as well as rings. A timer fills the screen of a locked phone until you choose Dismiss, or for 2 minutes."),
            HelpPoint("Screen readers", "The timeline is read out as a line for each food, with its times. Everything a swipe does is in a card’s actions too."),
        ),
    ),
}
