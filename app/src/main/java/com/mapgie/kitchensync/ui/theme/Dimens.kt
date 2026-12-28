package com.mapgie.kitchensync.ui.theme

import androidx.compose.ui.unit.dp

/** Spacing shared by every screen. Use these rather than a number, so the screens can't drift apart. */
object Dimens {
    /** Between the edge of the screen and what's on it. */
    val page = 16.dp

    /** Between the edge of a card and what's in it. */
    val card = 16.dp

    /** Between cards in a list. */
    val cardGap = 12.dp

    /** Between sections of a screen. */
    val section = 24.dp

    /** Between things that belong together, such as buttons in a row. */
    val related = 8.dp

    /** Between lines about the same thing. */
    val line = 4.dp

    /** Icons at the start of a row, and in the app's name. */
    val icon = 24.dp

    /** The least height of a row that can be tapped. */
    val row = 56.dp
}
