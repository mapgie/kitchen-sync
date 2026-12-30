package com.mapgie.kitchensync.ui.components

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.MAX_STARS
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.photos.MealPhoto
import com.mapgie.kitchensync.data.photos.MealPhotos
import com.mapgie.kitchensync.data.photos.MealPhotos.Companion.of
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.theme.Dimens

/** The photo this phone has of a meal, if any. */
@Composable
fun PlannerViewModel.photoOf(meal: Meal): MealPhoto? = photos?.photos?.collectAsState()?.value?.of(meal.id)

/** What a meal got, on its card: the stars it has, or else what it got last time. Only to look at. */
@Composable
fun StarsLine(meal: Meal) {
    val stars = meal.stars.takeIf { it > 0 } ?: meal.lastStars
    if (stars == 0) return
    val last = meal.stars == 0
    Row(
        Modifier.clearAndSetSemantics { contentDescription = "${if (last) "Last time, rated" else "Rated"} $stars out of $MAX_STARS" },
        Arrangement.spacedBy(Dimens.related), Alignment.CenterVertically,
    ) {
        if (last) Text("Last time", style = MaterialTheme.typography.bodyMedium)
        Row { for (star in 1..MAX_STARS) Star(star <= stars, 20.dp) }
    }
}

/** Filled or only an outline, so it doesn't rely on colour. */
@Composable
private fun Star(on: Boolean, size: Dp, off: Color = MaterialTheme.colorScheme.onSurfaceVariant) = Icon(
    if (on) Icons.Default.Star else Icons.Outlined.StarBorder, contentDescription = null, Modifier.size(size),
    tint = if (on) MaterialTheme.colorScheme.primary else off,
)

/** The colours behind the stars and photo, wherever they're given. */
@Composable
private fun RatingPanel(shape: Shape, content: @Composable () -> Unit) = Surface(
    Modifier.fillMaxWidth(), shape, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer,
) { Box(Modifier.padding(Dimens.card)) { content() } }

/** Stars to tap. Tapping the one that's chosen takes the rating off again. */
@Composable
private fun StarPicker(stars: Int, onRate: (Int) -> Unit) {
    // The stars line up with what's around them, not the space for tapping them
    Row(Modifier.offset(x = (-8).dp).selectableGroup()) {
        for (star in 1..MAX_STARS) {
            Box(
                Modifier.size(44.dp, 48.dp)
                    .selectable(star == stars, role = Role.RadioButton) { onRate(if (star == stars) 0 else star) }
                    .semantics { contentDescription = if (star == 1) "1 star" else "$star stars" },
                Alignment.Center,
            ) { Star(star <= stars, 28.dp, off = LocalContentColor.current) }
        }
    }
}

/** A saved photo, cropped to fill [modifier]. */
@Composable
fun SavedPhoto(photo: MealPhoto, name: String, across: Dp, modifier: Modifier) {
    val pixels = with(LocalDensity.current) { across.roundToPx() }
    val picture by produceState<ImageBitmap?>(null, photo, pixels) { value = MealPhotos.load(photo, pixels)?.asImageBitmap() }
    // Its space is there from the start, so nothing jumps when it's ready
    Box(modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant).semantics { contentDescription = "Photo of $name" }) {
        picture?.let { Image(it, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** At the top of Cook once a meal is ready, where what to do next was. Everything in it can be left alone, or done later from the meal. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RateWhenServed(meal: Meal, viewModel: PlannerViewModel, onNotNow: () -> Unit) = RatingPanel(RectangleShape) {
    val photo = viewModel.photoOf(meal)
    if (photo == null) {
        Column(Modifier.fillMaxWidth()) {
            // Read out, as it's what says that the last step is done
            Question(Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            StarPicker(meal.stars) { viewModel.setStars(meal.id, it) }
            PhotoButton(meal, viewModel, hasPhoto = false) { if (meal.stars == 0) TextButton(onNotNow, colors = onPanel()) { Text("Not now") } }
        }
    } else {
        // On a small phone the stars go under the photo
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(Dimens.card), itemVerticalAlignment = Alignment.CenterVertically) {
            SavedPhoto(photo, meal.name, 88.dp, Modifier.size(88.dp))
            Column {
                StarPicker(meal.stars) { viewModel.setStars(meal.id, it) }
                PhotoButton(meal, viewModel, hasPhoto = true)
            }
        }
    }
}

/** The stars and photo on a meal's own page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RateOnView(meal: Meal, viewModel: PlannerViewModel) = RatingPanel(MaterialTheme.shapes.medium) {
    val photo = viewModel.photoOf(meal)
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.line)) {
        if (photo == null) Question() else SavedPhoto(photo, meal.name, 400.dp, Modifier.fillMaxWidth().aspectRatio(16f / 9))
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            StarPicker(meal.stars) { viewModel.setStars(meal.id, it) }
            PhotoButton(meal, viewModel, hasPhoto = photo != null)
        }
    }
}

@Composable
private fun onPanel() = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)

@Composable
private fun Question(modifier: Modifier = Modifier) = Text("How was it?", modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)

/** Adds a photo from the camera or the phone's own, or changes the one there is. Neither needs a permission: another app does the asking. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoButton(meal: Meal, viewModel: PlannerViewModel, hasPhoto: Boolean, beside: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var problem by remember(meal.id) { mutableStateOf<String?>(null) }
    // Kept, as Android can close the app while the camera is open, and Cook may then come back on another meal
    var adding by rememberSaveable { mutableStateOf("") }
    val save = { uri: Uri -> viewModel.savePhoto(adding, uri) { saved -> problem = if (saved) null else "That photo couldn’t be saved. Try another one." } }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) save(MealPhotos.forCamera(context)) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(save) }

    fun ask(open: () -> Unit) {
        adding = meal.id
        problem = null
        try {
            open()
        } catch (_: ActivityNotFoundException) {
            problem = "This phone has no app for that."
        }
    }
    Column {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.related), itemVerticalAlignment = Alignment.CenterVertically) {
            Box {
                if (hasPhoto) {
                    TextButton({ open = true }, colors = onPanel(), contentPadding = PaddingValues(0.dp)) { Text("Change photo") }
                } else {
                    OutlinedButton({ open = true }, colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalContentColor.current)) {
                        Icon(Icons.Outlined.PhotoCamera, contentDescription = null, Modifier.padding(end = Dimens.related).size(20.dp))
                        Text("Add a photo")
                    }
                }
                DropdownMenu(open, { open = false }) {
                    DropdownMenuItem({ Text("Take a photo") }, { open = false; ask { camera.launch(MealPhotos.forCamera(context)) } })
                    DropdownMenuItem({ Text("Choose a photo") }, { open = false; ask { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } })
                    if (hasPhoto) DropdownMenuItem({ Text("Remove photo") }, { open = false; viewModel.removePhoto(meal.id) })
                }
            }
            beside()
        }
        // On its own background, as an error's colour can be hard to read on the panel's
        problem?.let {
            Surface(Modifier.padding(top = Dimens.related), MaterialTheme.shapes.small, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer) {
                Text(it, Modifier.padding(Dimens.related).semantics { liveRegion = LiveRegionMode.Assertive }, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
