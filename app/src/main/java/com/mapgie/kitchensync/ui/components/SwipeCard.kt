package com.mapgie.kitchensync.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.mapgie.kitchensync.data.model.SwipeAction
import com.mapgie.kitchensync.data.model.SwipeDirection
import com.mapgie.kitchensync.data.model.SwipePair
import com.mapgie.kitchensync.ui.theme.Dimens
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How wide each button behind a card is. A card stays open once it's been pulled more than halfway across the first. */
private val BUTTON = 92.dp

/** Which card in a list has its buttons uncovered, and by which swipe. Only one at a time. */
class SwipedCards {
    internal var open by mutableStateOf<Pair<String, SwipeDirection>?>(null)

    fun close() {
        open = null
    }
}

/** The things that can be done to what's on a card, however someone gets to them. */
class CardDeeds(
    val favourite: Boolean,
    val onFavourite: (Boolean) -> Unit,
    val onEdit: () -> Unit,
    val onMakeAgain: (() -> Unit)? = null,
    val onView: (() -> Unit)? = null,
) {
    /** All of them, for the menu and for screen readers. */
    internal val all = listOfNotNull(
        onView?.let { Deed("View", Icons.Outlined.Visibility, it) },
        if (favourite) Deed("Remove from favourites", Icons.Default.FavoriteBorder) { onFavourite(false) }
        else Deed("Add to favourites", Icons.Default.Favorite) { onFavourite(true) },
        Deed("Edit", Icons.Outlined.Edit, onEdit),
        onMakeAgain?.let { Deed("Make again", Icons.Default.Replay, it) },
    )
}

internal class Deed(val label: String, val icon: ImageVector, val act: () -> Unit)

private fun CardDeeds.of(action: SwipeAction): List<Deed> {
    val edit = Deed("Edit", Icons.Outlined.Edit, onEdit)
    val again = onMakeAgain?.let { Deed("Make again", Icons.Default.Replay, it) }
    return when (action) {
        SwipeAction.NONE -> emptyList()
        SwipeAction.FAVOURITE -> listOf(
            // The heart as it will be
            if (favourite) Deed("Remove", Icons.Default.FavoriteBorder) { onFavourite(false) } else Deed("Favourite", Icons.Default.Favorite) { onFavourite(true) },
        )
        SwipeAction.EDIT -> listOf(edit)
        SwipeAction.MAKE_AGAIN -> listOfNotNull(again)
        SwipeAction.EDIT_AND_MAKE_AGAIN -> listOfNotNull(edit, again)
    }
}

/**
 * A card that opens when it's tapped, and uncovers a button for each thing [swipes] says when it's pulled sideways. A
 * swipe never does anything by itself: the card stays open until a button is tapped, or it's closed.
 *
 * Not everyone can swipe, or would think to, so a screen reader offers every one of [deeds] on the card itself, and
 * a long press shows them in a menu. [below] is under what can be tapped, and [backing] draws behind
 * both. [swipeable] is false while something on the card needs the space.
 */
@Composable
fun SwipeCard(
    id: String,
    swipes: SwipePair,
    deeds: CardDeeds,
    cards: SwipedCards,
    clickLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colour: Color = Color.Unspecified,
    swipeable: Boolean = true,
    backing: Modifier = Modifier,
    below: @Composable ColumnScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val button = with(density) { BUTTON.toPx() }
    val farEnough = button / 2

    val current by rememberUpdatedState(SwipeDirection.entries.associateWith { deeds.of(swipes[it]) })
    /** How wide the buttons for a swipe are together, which is as far as the card goes. */
    fun tray(direction: SwipeDirection) = current.getValue(direction).size * button
    /** Where the card is when it's open that way, or closed. */
    fun resting(open: SwipeDirection?) = when (open) {
        null -> 0f
        SwipeDirection.LEFT -> -tray(open)
        SwipeDirection.RIGHT -> tray(open)
    }
    val open = cards.open?.takeIf { it.first == id }?.second
    var offset by remember { mutableFloatStateOf(resting(open)) }
    val scope = rememberCoroutineScope()
    val settling = remember { arrayOfNulls<Job>(1) }
    fun settle(target: Float) {
        settling[0]?.cancel()
        settling[0] = scope.launch { animate(offset, target) { value, _ -> offset = value } }
    }
    LaunchedEffect(open) { settle(resting(open)) }

    val showing by remember { derivedStateOf { if (offset < 0) SwipeDirection.LEFT else if (offset > 0) SwipeDirection.RIGHT else null } }
    val ready by remember(farEnough) { derivedStateOf { abs(offset) >= farEnough } }
    val haptics = LocalHapticFeedback.current

    // A swipe from the very edge is Android's back gesture, so those are left to it
    val view = LocalView.current
    val gestures = WindowInsets.systemGestures
    val layoutDirection = LocalLayoutDirection.current
    val left = remember { mutableFloatStateOf(0f) }

    // Where the menu opens: under the finger
    var menu by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(IntOffset.Zero) }

    Box(
        modifier.fillMaxWidth()
            .onGloballyPositioned { left.floatValue = it.positionInWindow().x }
            .pointerInput(swipeable) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = down.position.round()
                    val x = left.floatValue + down.position.x
                    val atEdge = x < gestures.getLeft(density, layoutDirection) || x >= view.rootView.width - gestures.getRight(density, layoutDirection)
                    var past = 0f
                    val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over -> change.consume(); past = over } ?: return@awaitEachGesture
                    if (atEdge || !swipeable) {
                        // Still the card's, so that it doesn't change the tab the card is on
                        horizontalDrag(start.id) { it.consume() }
                        return@awaitEachGesture
                    }
                    settling[0]?.cancel()
                    val openBefore = cards.open?.takeIf { it.first == id }?.second
                    if (openBefore == null) cards.open = null
                    fun reach(direction: SwipeDirection): Float = when {
                        // Closing one side doesn't carry on into the other
                        openBefore != null && openBefore != direction -> 0f
                        else -> tray(direction)
                    }
                    val range = -reach(SwipeDirection.LEFT)..reach(SwipeDirection.RIGHT)
                    fun pull(by: Float) {
                        val was = ready
                        offset = (offset + by).coerceIn(range)
                        if (ready && !was) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    pull(past)
                    // False if something else took over, which is never the same as letting go
                    val letGo = horizontalDrag(start.id) { pull(it.positionChange().x); it.consume() }
                    val direction = if (offset < 0) SwipeDirection.LEFT else SwipeDirection.RIGHT
                    val opens = when {
                        !letGo -> openBefore
                        // Pulling it part of the way back is enough to close it
                        openBefore != null -> openBefore.takeIf { abs(offset) > tray(openBefore) - farEnough }
                        ready -> direction
                        else -> null
                    }
                    if (opens != null) cards.open = id to opens else if (openBefore != null) cards.open = null
                    settle(resting(opens))
                }
            },
    ) {
        // What was tapped stays as it was while the card closes over it, so Favourite doesn't turn into Remove, and only counts once
        var tapped by remember { mutableStateOf<List<Deed>?>(null) }
        LaunchedEffect(showing, open) { if (showing == null || open != null) tapped = null }
        showing?.let { direction ->
            Tray(tapped ?: deeds.of(swipes[direction]), direction) {
                if (tapped == null) {
                    tapped = deeds.of(swipes[direction])
                    cards.open = null
                    settle(0f)
                    it.act()
                }
            }
        }
        AppCard(Modifier.absoluteOffset { IntOffset(offset.roundToInt(), 0) }, colour) {
            Column(backing) {
                Box(
                    Modifier.fillMaxWidth()
                        .semantics {
                            role = Role.Button
                            customActions = deeds.all.map { deed -> CustomAccessibilityAction(deed.label) { deed.act(); true } }
                        }
                        .combinedClickable(
                            onClickLabel = if (open == null) clickLabel else "Close",
                            onLongClickLabel = "Show the menu",
                            onLongClick = { menu = true },
                        ) { if (cards.open != null) cards.open = null else onClick() },
                ) {
                    content()
                    Box(Modifier.absoluteOffset { pressed }) {
                        DropdownMenu(
                            menu, { menu = false },
                            // Set apart from the cards it opens over, which are its usual colour
                            containerColor = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            deeds.all.forEach { deed ->
                                DropdownMenuItem({ Text(deed.label) }, { menu = false; deed.act() }, leadingIcon = { Icon(deed.icon, contentDescription = null, Modifier.size(20.dp)) })
                            }
                        }
                    }
                }
                below()
            }
        }
    }
}

private fun edge(direction: SwipeDirection) = if (direction == SwipeDirection.LEFT) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft

/** The buttons behind a card. They stay until one is tapped, or the card is closed. */
@Composable
private fun BoxScope.Tray(deeds: List<Deed>, direction: SwipeDirection, onTap: (Deed) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.matchParentSize().clip(CardDefaults.shape).background(scheme.secondaryContainer), edge(direction)) {
        Row(Modifier.fillMaxHeight()) {
            deeds.forEach { deed ->
                DeedLabel(deed, scheme.onSecondaryContainer, Modifier.width(BUTTON).fillMaxHeight().semantics { role = Role.Button }.clickable { onTap(deed) })
            }
        }
    }
}

@Composable
private fun DeedLabel(deed: Deed, colour: Color, modifier: Modifier) {
    Column(modifier, Arrangement.spacedBy(Dimens.line, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Icon(deed.icon, contentDescription = null, Modifier.size(20.dp), tint = colour)
        Text(deed.label, color = colour, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}
