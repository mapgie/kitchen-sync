package com.mapgie.kitchensync.ui.screens.cook

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.engine.FoodTime
import com.mapgie.kitchensync.engine.MealPlan
import com.mapgie.kitchensync.engine.PlanJob
import com.mapgie.kitchensync.engine.foodsMovedBy
import com.mapgie.kitchensync.engine.movesTo
import com.mapgie.kitchensync.engine.nearest
import com.mapgie.kitchensync.engine.readyText
import com.mapgie.kitchensync.ui.components.Segmented
import com.mapgie.kitchensync.ui.components.TimeDropdowns
import com.mapgie.kitchensync.ui.theme.Dimens
import kotlinx.coroutines.flow.collectLatest

/** The step being dragged on Cook, and the time it would get if it were let go now. */
internal class StepMover(private val list: LazyListState) {
    private class Held(val plan: MealPlan, val job: PlanJob, val scale: DragScale, val grab: Float, val earliest: Int)

    private var held by mutableStateOf<Held?>(null)
    private var finger by mutableFloatStateOf(0f)
    private var travelled = 0f
    private var before by mutableIntStateOf(0)

    /** How tall each row was when last seen, as a step can be dragged past ones that are off the screen. */
    private val heights = mutableMapOf<Any, Int>()

    val isHolding get() = held != null

    /** For [com.mapgie.kitchensync.data.model.Meal.moves], or nothing when no step is held or it's back where it began. */
    val moves: Map<String, Int> get() = held?.let { if (before == it.job.before) emptyMap() else it.plan.movesTo(it.job, before) }.orEmpty()

    fun isHeld(job: PlanJob) = held?.job?.keys?.any(job.keys::contains) == true

    /** When [job] was due before it was picked up, if it's moving along with the one that's held. */
    fun wasAt(job: PlanJob): Int? = held?.let { held ->
        held.plan.jobs.find { it.keys.any(job.keys::contains) }?.takeIf { old -> held.plan.foodsMovedBy(held.job).any(old.foods::contains) }?.before
    }

    /** The step at [y] on the screen, if there's one there. */
    fun stepAt(plan: MealPlan, y: Float): PlanJob? {
        val row = list.layoutInfo.visibleItemsInfo.find { y >= it.offset && y < it.offset + it.size } ?: return null
        return plan.jobs.find { it.id == row.key }
    }

    /** Picks up [job] at [y]. [now] is how long is left before serving, as no step can be moved to a time that has gone. */
    fun lift(plan: MealPlan, job: PlanJob, y: Float, now: Int?, perMinute: Float) {
        noteHeights()
        val row = list.layoutInfo.visibleItemsInfo.find { it.key == job.id } ?: return
        val going = plan.foodsMovedBy(job)
        val usual = heights.values.average().toFloat()
        val rows = plan.jobs.map { it to Still(heights[it.id]?.toFloat() ?: usual, it.before) }
        // Serving is a row too, and food can be dragged past it
        val serving = Still(heights[SERVE_ROW]?.toFloat() ?: usual, plan.end)
        val all = rows.take(plan.servedAt) + (null to serving) + rows.drop(plan.servedAt)
        val still = all.filter { (other, _) -> other == null || other.foods.none(going::contains) }
        val index = still.count { all.indexOf(it) < all.indexOfFirst { (other, _) -> other === job } }
        val first = plan.jobs.filter { !it.logged && it.foods.any(going::contains) }.maxOf { it.before }
        val earliest = now?.let { maxOf(it - (first - job.before), job.before) } ?: Int.MAX_VALUE
        finger = y
        travelled = 0f
        before = job.before
        held = Held(plan, job, DragScale(still.map { it.second }, index, job.before, perMinute), y - row.offset, earliest)
    }

    fun moveTo(y: Float) = travel(y - finger) { finger = y }

    private fun travel(by: Float, then: () -> Unit = {}) {
        val held = held ?: return
        travelled += by
        then()
        before = held.scale.timeAt(travelled).coerceIn(held.job.before - FURTHEST, held.earliest)
        noteHeights()
    }

    /** Puts it down. Its place in the list is kept by whoever saves the move. */
    fun letGo() { held = null }

    /** How far to draw the held step from its place in the list, so that it stays under the finger. */
    fun shift(job: PlanJob): Float {
        val held = held ?: return 0f
        val row = list.layoutInfo.visibleItemsInfo.find { it.key == job.id } ?: return 0f
        return finger - held.grab.coerceAtMost(row.size.toFloat()) - row.offset
    }

    /** Scrolls while a step is held near the top or bottom of the screen. */
    suspend fun scrollAtEdges(edge: Float) = snapshotFlow {
        val height = list.layoutInfo.viewportSize.height
        when {
            held == null -> 0f
            finger < edge -> (finger - edge) / edge
            finger > height - edge -> (finger - height + edge) / edge
            else -> 0f
        }.coerceIn(-1f, 1f)
    }.collectLatest { speed ->
        while (speed != 0f) {
            withFrameNanos { }
            val moved = list.scrollBy(speed * edge / 6)
            if (moved == 0f) break
            travel(moved)
        }
    }

    private fun noteHeights() = list.layoutInfo.visibleItemsInfo.forEach { heights[it.key] = it.size }

    private companion object {
        const val FURTHEST = 10 * 60
    }
}

internal const val SERVE_ROW = "serve-row"

/**
 * Press and hold to pick up what's under the finger, then drag. It's on the list and not on each row, because a row can
 * be replaced as it moves, when steps done in one trip join or part. [onLift] says whether anything was picked up.
 */
internal fun Modifier.pressAndDrag(onLift: (Float) -> Boolean, onMove: (Float) -> Unit, onDrop: () -> Unit, onCancel: () -> Unit) = composed {
    val lift by rememberUpdatedState(onLift)
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)
    val cancel by rememberUpdatedState(onCancel)
    val haptics = LocalHapticFeedback.current
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            if (!lift(press.position.y)) return@awaitEachGesture
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            var dropped = false
            try {
                while (true) {
                    // Before the list or a button gets it, or the list would scroll and the button be pressed
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.find { it.id == press.id } ?: break
                    val up = change.changedToUpIgnoreConsumed()
                    if (!up) move(change.position.y)
                    change.consume()
                    if (up) {
                        dropped = true
                        break
                    }
                }
            } finally {
                if (dropped) drop() else cancel()
            }
        }
    }
}

@Composable
internal fun ScrollAtEdges(mover: StepMover) {
    val edge = with(LocalDensity.current) { 72.dp.toPx() }
    LaunchedEffect(mover) { mover.scrollAtEdges(edge) }
}

/** Says in words, beside an icon, that a step is moving or has moved. */
@Composable
internal fun MoveMark(text: String) {
    Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Dimens.line), Alignment.CenterVertically) {
        Icon(Icons.Filled.SwapVert, contentDescription = null, Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

/** Something to know about the step above it. */
@Composable
internal fun StepNote(text: String, button: String? = null, onButton: () -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    Card(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), colors = CardDefaults.cardColors(scheme.secondaryContainer, scheme.onSecondaryContainer)) {
        Column(Modifier.padding(Dimens.cardGap), Arrangement.spacedBy(Dimens.related)) {
            Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
            if (button != null) Button(onButton) { Text(button) }
        }
    }
}

/**
 * Opens under a step that hasn't been done and can be moved: when it was done, or when it's going to be. [doing] is which
 * of those it opens at. [preview] is the plan with the step at a time, in minutes before serving, and [left] how long there is until then.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StepTime(
    plan: MealPlan,
    job: PlanJob,
    doing: Boolean,
    left: Int?,
    preview: (Int) -> MealPlan,
    onDone: (Int) -> Unit,
    onDoneNow: () -> Unit,
    onMove: (Int) -> Unit,
    onCancel: () -> Unit,
) {
    var willDo by rememberSaveable { mutableStateOf(doing) }
    var time by rememberSaveable { mutableIntStateOf((plan.serve - job.before).mod(DAY)) }
    val intoView = remember { BringIntoViewRequester() }
    LaunchedEffect(willDo) { intoView.bringIntoView() }
    Surface(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp).fillMaxWidth().bringIntoViewRequester(intoView), shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(8.dp), Arrangement.spacedBy(8.dp)) {
            Segmented(listOf(false to "I did this at", true to "I’ll do this at"), willDo, { willDo = it })
            TimeDropdowns(time, { time = it })
            val before = nearest(plan.serve - time)
            val gone = willDo && left != null && before > left
            if (willDo) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10).forEach { more -> OutlinedButton({ time = (time + more).mod(DAY) }) { Text("$more min later") } }
                }
                val then = remember(plan, before) { preview(before) }
                val ready = plan.foodsMovedBy(job).mapNotNull(then.times::get).joinToString(" ") { "${it.name}: ${then.readyText(it).replaceFirstChar(Char::lowercase)}." }
                Text(
                    if (gone) "That time has gone. If you’ve done it, choose “I did this at”." else "$ready Other foods stay where they are.",
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ if (willDo) onMove(before) else onDone(time) }, enabled = !gone) { Text("Save") }
                if (!willDo) OutlinedButton(onDoneNow) { Text("Just now") }
                TextButton(onCancel) { Text("Cancel") }
            }
        }
    }
}

private const val DAY = 24 * 60

/** "Moved from 16:56". */
internal fun movedText(time: FoodTime, at: (Int) -> String) = "Moved from ${at(checkNotNull(time.was))}"
