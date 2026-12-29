package com.mapgie.kitchensync.data.model

/** Where someone is with finding out how the app works. */
enum class HelpIntro {
    /** They were using the app before it had Help, so a card on Cook tells them where it is. */
    CARD,

    /** They've just been welcomed, so the page on how it works comes next. */
    PAGE,

    DONE,
}
