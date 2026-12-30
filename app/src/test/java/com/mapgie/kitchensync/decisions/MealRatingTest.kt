package com.mapgie.kitchensync.decisions

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.CookStep
import com.mapgie.kitchensync.data.model.Food
import com.mapgie.kitchensync.data.model.Meal
import com.mapgie.kitchensync.data.model.MealItem
import com.mapgie.kitchensync.data.model.PlannerData
import com.mapgie.kitchensync.data.model.PlannerJson
import com.mapgie.kitchensync.data.photos.MealPhotos
import com.mapgie.kitchensync.data.photos.MealPhotos.Companion.of
import com.mapgie.kitchensync.data.planner.FakeDao
import com.mapgie.kitchensync.data.planner.PlannerRepository
import com.mapgie.kitchensync.engine.planMeal
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.screens.cook.CookScreen
import com.mapgie.kitchensync.ui.screens.cook.Rating
import com.mapgie.kitchensync.ui.screens.meals.MealViewScreen
import com.mapgie.kitchensync.ui.screens.meals.MealsScreen
import com.mapgie.kitchensync.ui.theme.KitchenSyncTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

private const val ONE_RATING = "A meal has one rating for the whole kitchen. Either phone can change it, and the latest counts."
private const val OWN_PHOTOS = "Photos of meals stay on the phone that added them. They're never shared, and aren't in a saved copy."
private const val EASY_TO_SKIP = "Cook asks for stars and a photo once a meal is ready, with no message above them. Nothing pops up, either can be left out, and Not now puts them away."
private const val LAST_TIME = "A meal that's made again shows the stars it got last time."

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w411dp-h860dp-xhdpi")
class MealRatingTest {

    @get:Rule(order = 0) val decisions = ProtectsDecisions()
    @get:Rule(order = 1) val emptyActivity = EmptyActivity()
    @get:Rule(order = 2) val screen = createComposeRule()
    @get:Rule(order = 3) val temp = TemporaryFolder()

    private val dao = FakeDao()
    private val planner = PlannerRepository(dao)
    private val folder by lazy { File(temp.root, "photos") }
    private val photos by lazy { MealPhotos(folder) { File(it.path!!).inputStream() } }
    private val viewModel by lazy { PlannerViewModel(planner, photos) }
    private val today = LocalDate.now()
    private val pie = Food("pie", "Pie", cook = listOf(CookStep("oven", 30.0, temp = "180")))
    private val old = Meal("old", "Pie night", date = today.minusDays(2).toString(), serve = "18:00", items = listOf(MealItem("pie")))

    private fun saved(id: String = "old") = runBlocking { planner.data.first() }.meals.first { it.id == id }

    private fun picture(width: Int = 3000, height: Int = 2000): Uri {
        val file = temp.newFile()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 120, 40)) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        return Uri.fromFile(file)
    }

    private fun show(meal: Meal, first: String = meal.name, content: @androidx.compose.runtime.Composable (PlannerData) -> Unit) {
        runBlocking { planner.saveFood(pie); planner.addMeal(meal) }
        screen.setContent {
            KitchenSyncTheme { Surface { viewModel.data.collectAsState().value?.let { if (it.meals.isNotEmpty()) content(it) } } }
        }
        screen.waitUntil(5_000) { screen.onAllNodesWithText(first).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun showCook(asked: () -> Rating) {
        // Served this minute, or it could be tomorrow by the time it's looked at
        val now = LocalTime.now()
        val meal = old.copy(id = "now", name = "Pie today", date = today.toString(), serve = "%02d:%02d".format(now.hour, now.minute))
        val settings = runBlocking { planner.data.first() }.settings
        val done = planMeal(meal, mapOf("pie" to pie), settings).jobs.flatMap { it.keys }.associateWith { true }
        show(meal.copy(ticks = done)) { CookScreen(it, viewModel, emptyList(), {}, {}, {}, {}, rating = asked()) }
    }

    @Test
    @Decision(EASY_TO_SKIP)
    fun `Cook asks how a finished meal was, and Not now puts that away`() {
        var notNow by mutableStateOf("")
        showCook { Rating(notNow) { notNow = it } }
        screen.onNodeWithText("How was it?").assertIsDisplayed()
        screen.onNodeWithText("Add a photo").assertIsDisplayed()
        screen.onNodeWithText("Everything’s done", substring = true).assertDoesNotExist()
        screen.onNodeWithText("Not now").performClick()
        screen.onNodeWithText("How was it?").assertDoesNotExist()
        assertEquals("now", notNow)
    }

    @Test
    @Decision(EASY_TO_SKIP)
    fun `a star is enough on its own, and the same star again takes it off`() {
        showCook { Rating("") {} }
        screen.onNodeWithContentDescription("4 stars").assertWidthIsAtLeast(44.dp).assertHeightIsAtLeast(44.dp).performClick()
        screen.waitUntil(5_000) { saved("now").stars == 4 }
        screen.onNodeWithContentDescription("4 stars").assertIsSelected().performClick()
        screen.waitUntil(5_000) { saved("now").stars == 0 }
    }

    @Test
    @Decision(ONE_RATING)
    fun `a rating only shares the stars, and the latest replaces it`() = runBlocking {
        planner.addMeal(old)
        dao.docs.value = dao.docs.value.map { it.copy(pending = null) }
        planner.setStars("old", 2)
        planner.setStars("old", 5)
        assertEquals("""{"op":"update","data":{"stars":5}}""", dao.docs.value.single().pending)
        // Neither the meal's form nor beginning it again is a new opinion of it
        planner.updateMealPlan(old.copy(name = "Pie evening"))
        planner.restart(saved())
        assertEquals(5, saved().stars)
    }

    @Test
    fun `a saved copy keeps the stars, and anything odd in one is put right`() {
        val rated = old.copy(stars = 4, lastStars = 3)
        assertEquals(rated, PlannerJson.meal(PlannerJson.toJson(rated)))
        val odd = kotlinx.serialization.json.Json.parseToJsonElement("""{"id":"a","stars":99,"lastStars":-1}""") as kotlinx.serialization.json.JsonObject
        assertEquals(5 to 0, PlannerJson.meal(odd).let { it.stars to it.lastStars })
    }

    @Test
    @Decision(LAST_TIME)
    fun `making a meal again starts it unrated, and remembers what it got`() {
        val again = old.copy(stars = 4).again()
        assertEquals(0 to 4, again.stars to again.lastStars)
        // Not rated this time, so what's known is still from the time before
        assertEquals(4, again.again().lastStars)
        show(again.copy(date = today.plusDays(2).toString())) { MealsScreen(it, viewModel, {}, {}, {}, {}) }
        screen.onNodeWithContentDescription("Last time, rated 4 out of 5").assertIsDisplayed()
    }

    @Test
    fun `a past meal's card has its stars and photo`() {
        runBlocking { assertTrue(photos.save("old", picture())) }
        show(old.copy(stars = 3), first = "Past") { MealsScreen(it, viewModel, {}, {}, {}, {}) }
        screen.onNodeWithText("Past").performClick()
        screen.onNodeWithContentDescription("Rated 3 out of 5").assertIsDisplayed()
        screen.onNodeWithContentDescription("Photo of Pie night").assertIsDisplayed()
    }

    @Test
    fun `a past meal can be rated, and its photo removed, by opening it`() {
        runBlocking { photos.save("old", picture()) }
        viewModel.viewingId = "old"
        show(old) { MealViewScreen(it, viewModel, {}, {}, {}) }
        screen.onNodeWithContentDescription("5 stars").performClick()
        screen.waitUntil(5_000) { saved().stars == 5 }
        screen.onNodeWithText("Change photo").performClick()
        screen.onNodeWithText("Remove photo").performClick()
        screen.waitUntil(5_000) { screen.onAllNodes(hasText("Add a photo")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(0, screen.onAllNodes(hasContentDescription("Photo of Pie night")).fetchSemanticsNodes().size)
        assertEquals(emptyList<File>(), folder.listFiles().orEmpty().toList())
    }

    @Test
    fun `a meal that hasn't been cooked yet isn't rated`() {
        viewModel.viewingId = "old"
        show(old.copy(date = today.plusDays(1).toString())) { MealViewScreen(it, viewModel, {}, {}, {}) }
        screen.onNodeWithText("How was it?").assertDoesNotExist()
    }

    @Test
    @Decision(OWN_PHOTOS)
    fun `adding a photo changes nothing that's shared or saved in a copy`() = runBlocking {
        planner.addMeal(old)
        dao.docs.value = dao.docs.value.map { it.copy(pending = null) }
        val before = dao.docs.value
        val copy = PlannerJson.export(planner.data.first())
        assertTrue(photos.save("old", picture()))
        assertEquals(before, dao.docs.value)
        assertEquals(copy, PlannerJson.export(planner.data.first()))
    }

    @Test
    fun `a photo is made smaller, is still there next time, and goes with its meal`() = runBlocking {
        assertTrue(photos.save("old", picture(3000, 2000)))
        val again = MealPhotos(folder) { null }
        val file = again.photos.value.of("old")!!.file
        val size = BitmapFactory.decodeFile(file.path).let { it.width to it.height }
        assertEquals(1600 to 1067, size)
        planner.addMeal(old)
        viewModel.deleteMeal("old")
        screen.waitUntil(5_000) { photos.photos.value.isEmpty() }
        assertFalse(file.exists())
    }

    @Test
    fun `a picture that can't be read leaves the old photo alone`() = runBlocking {
        photos.save("old", picture())
        val broken = temp.newFile().apply { writeText("not a picture") }
        assertFalse(photos.save("old", Uri.fromFile(broken)))
        assertFalse(photos.save("old", Uri.fromFile(File(temp.root, "missing.jpg"))))
        assertNotNull(photos.photos.value.of("old"))
    }

    @Test
    fun `a photo can't be saved outside its own folder, whatever the meal's id is`() = runBlocking {
        assertTrue(photos.save("../../evil", picture(40, 40)))
        assertEquals(folder.canonicalFile, photos.photos.value.of("../../evil")!!.file.canonicalFile.parentFile)
        assertNull(photos.photos.value.of("evil"))
    }
}
