package com.mapgie.kitchensync.ui.planner

/** A small copy of something in the app, or a button, to go with the words. */
enum class HelpSample { NOW, TIMELINE, TIMER, BELL, MOVED, NOTIFICATIONS }

/** One thing to know. **Two stars** go around the exact words on a button or title, which HelpTest looks for in the app. */
data class HelpPoint(val title: String, val text: String, val sample: HelpSample? = null)

/**
 * "Make the most of it", in Settings > Help. Each says what the app does for someone first, and then how.
 *
 * It has to make sense to anyone, on one phone, without an account. Keep it short: leave out what the
 * screen itself already says. Putting something right goes in [HelpFix].
 */
enum class HelpTopic(
    val title: String,
    val about: String,
    val points: List<HelpPoint>,
    /** A rule that could spoil dinner, so it stands out. */
    val important: String? = null,
) {
    SET_UP(
        "Get set up", "Your kitchen, your foods, your first meal",
        listOf(
            HelpPoint("Your kitchen", "Say which ovens you have, and which have a fan. Temperatures change by 20°C to suit."),
            HelpPoint("Your foods", "A name and one cooking step from the pack is plenty. Add prep, turning and resting when you feel like it."),
            HelpPoint("Your first meal", "Choose your foods and when to eat. That’s it: open Cook."),
            HelpPoint("A spare copy", "Everything lives on this phone. In Settings, Import and export, **Save a copy** keeps it safe if you lose the phone."),
        ),
    ),
    TOGETHER(
        "Everything ready together", "Say when you want to eat. Cook does the sums.",
        listOf(
            HelpPoint("Now and next", "The top of Cook says what to do this minute, and what’s coming."),
            HelpPoint("The whole meal at a glance", "The timeline shows what’s cooking, and when.", HelpSample.TIMELINE),
            HelpPoint("One oven, two temperatures", "Cook asks how hot to have it, and changes the times to suit. Some are estimates, so check that food early."),
        ),
        important = "Give raw food a category marked as raw, or a tag such as chicken. An estimate then never gives it less time.",
    ),
    NEVER_MISS(
        "Never miss a step", "Timers and dings, whenever you ask for one",
        listOf(
            HelpPoint("One-tap timers", "Tick a step with a wait of 5 minutes or more, tap **Set timer**, and go and sit down.", HelpSample.TIMER),
            HelpPoint(
                "Forgot to set it?",
                "Choose “Time remaining”. It takes off the minutes since the step, so nothing overcooks. If the food has only just gone in, choose the full time.",
            ),
            HelpPoint("Ding!", "A gentle nudge just before a step that has no timer, such as heating the oven. Tap its bell. You’ll hear it even on silent.", HelpSample.BELL),
        ),
    ),
    CHANGE(
        "Change your mind", "Running late? The plan moves with you.",
        listOf(
            HelpPoint("Early or late?", "Tap the step’s time and say when you did it. What follows moves to fit."),
            HelpPoint("Want something later?", "Press and hold a step, and drag it. Changed your mind again? **Undo**.", HelpSample.MOVED),
            HelpPoint("Not bothering, or adding a bit?", "**Skip** leaves a step out. **Add a step** fits one in. The rest stays put."),
        ),
    ),
    AGAIN(
        "Cook it again", "Good dinners are only a tap or two away",
        listOf(
            HelpPoint("Make again", "Press and hold a meal, choose **Make again**, and pick a day."),
            HelpPoint("Favourites", "Swipe a meal or food to the right and tap **Favourite**, and it’s easy to find next time."),
        ),
    ),
    PHONES(
        "Cook together", "Two phones, one plan",
        listOf(
            HelpPoint("One plan between you", "Share foods, meals and ticks. Someone sets it up once, with the steps in supabase/README.md at github.com/mapgie/kitchen-sync."),
            HelpPoint("Ring on both phones", "Turn it on when you plan a meal, and whoever’s nearest can turn the potatoes."),
        ),
    ),
}

/** What each number on the example timeline is: the words beside it, and the same for someone who can't see it. */
enum class TimelineNumber(val text: String, val spoken: String) {
    BAR("How long something takes. Tap it for its times.", "A bar is how long something takes. Tap it for its times."),
    RING("Something to do part-way, such as a turn.", "A ring on a bar is something to do part-way, such as a turn."),
    NOW("The time now.", "The upright line is the time now."),
}

/** "Something not working?", on a page of its own in Help. [button] goes under the first line. */
enum class HelpFix(val title: String, val lines: List<String>, val button: HelpSample? = null) {
    NO_RING(
        "A timer didn’t ring",
        listOf(
            "Check that notifications are allowed.",
            "Could you have missed it? A timer stops ringing after 2 minutes.",
            "After a restart, unlock the phone once.",
            "If your phone stops apps to save battery, let this one run without limits.",
        ),
        HelpSample.NOTIFICATIONS,
    ),
    OTHER_PHONE(
        "The other phone didn’t ring",
        listOf(
            "Check that the meal has **Ring on both phones** on, and open the app on both once you start cooking.",
            "Quick timers ring only on the phone that set them.",
        ),
    ),
    STUCK_STEP(
        "A step won’t move or skip",
        listOf("Once a food is cooking, its later steps can’t be moved.", "Putting food in, taking it out and heating the oven can’t be skipped."),
    ),
    WRONG_TICK("I ticked the wrong step", listOf("Tap the box again to clear it.")),
    NEW_PHONE(
        "I have a new phone",
        listOf("On the old one, go to Settings, Import and export, and choose **Save a copy**. Send yourself the file, then choose **Open a saved copy** when you first open the app on the new one."),
    ),
}

/** The three pages new users can swipe or skip through, once, after the welcome. */
enum class FirstLook(val title: String, val intro: String, val points: List<HelpPoint>, val end: String? = null) {
    TOGETHER(
        "Everything ready together", "Say when you want to eat. Cook does the sums.",
        listOf(HelpPoint("Now and next", "Cook says what to do this minute, and what’s coming.", HelpSample.NOW)),
    ),
    NEVER_MISS(
        "Never miss a step", "Go and sit down. You’ll be told when it’s time.",
        listOf(
            HelpPoint("One-tap timers", "Tick a step, and set a timer for the next one.", HelpSample.TIMER),
            HelpPoint("Ding!", "A gentle nudge just before you need to start something.", HelpSample.BELL),
        ),
    ),
    CHANGE(
        "Change your mind", "Dinner rarely goes to plan. This plan moves with you.",
        listOf(
            HelpPoint("Early or late?", "Tap the step’s time. What follows moves to fit."),
            HelpPoint("Want something later?", "Press and hold a step, and drag it.", HelpSample.MOVED),
        ),
        end = "There’s more in Settings, under Help, whenever you want it.",
    ),
}
