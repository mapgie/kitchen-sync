package com.mapgie.kitchensync

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SoupKitchen
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mapgie.kitchensync.alarm.AlarmActivity
import com.mapgie.kitchensync.alarm.CookingTimers
import com.mapgie.kitchensync.alarm.CookingTogetherService
import com.mapgie.kitchensync.alarm.otherPhone
import com.mapgie.kitchensync.alarm.dingText
import com.mapgie.kitchensync.data.model.HelpIntro
import com.mapgie.kitchensync.data.model.SwipeList
import com.mapgie.kitchensync.data.preferences.AppPreferences
import com.mapgie.kitchensync.ui.AppState
import com.mapgie.kitchensync.ui.MainViewModel
import com.mapgie.kitchensync.ui.components.AlarmPermissions
import com.mapgie.kitchensync.ui.components.AppNameBar
import com.mapgie.kitchensync.ui.components.LocalShowLastCooked
import com.mapgie.kitchensync.ui.components.LocalShowMealtimes
import com.mapgie.kitchensync.ui.navigation.Screen
import com.mapgie.kitchensync.ui.planner.PlannerViewModel
import com.mapgie.kitchensync.ui.planner.isFetching
import com.mapgie.kitchensync.ui.planner.shouldWelcome
import com.mapgie.kitchensync.ui.screens.cook.AddStepScreen
import com.mapgie.kitchensync.ui.screens.cook.CookScreen
import com.mapgie.kitchensync.ui.screens.cook.HelpCard
import com.mapgie.kitchensync.ui.screens.cook.PostponeScreen
import com.mapgie.kitchensync.ui.screens.cook.isCooking
import com.mapgie.kitchensync.ui.screens.cook.StepBells
import com.mapgie.kitchensync.ui.screens.foods.FoodEditScreen
import com.mapgie.kitchensync.ui.screens.foods.FoodsScreen
import com.mapgie.kitchensync.ui.screens.help.HelpScreen
import com.mapgie.kitchensync.ui.screens.help.HowItWorksScreen
import com.mapgie.kitchensync.ui.screens.licenses.LicensesScreen
import com.mapgie.kitchensync.ui.screens.meals.MealEditScreen
import com.mapgie.kitchensync.ui.screens.meals.MealViewScreen
import com.mapgie.kitchensync.ui.screens.meals.MealsScreen
import com.mapgie.kitchensync.ui.screens.settings.SettingsScreen
import com.mapgie.kitchensync.ui.screens.timers.TimersScreen
import com.mapgie.kitchensync.ui.screens.welcome.KitchenSetUpScreen
import com.mapgie.kitchensync.ui.screens.welcome.WelcomeScreen
import com.mapgie.kitchensync.ui.theme.Dimens
import com.mapgie.kitchensync.ui.theme.SavedTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDateTime

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as KitchenSyncApplication
        val initialPrefs = runBlocking { app.preferencesStore.preferences.first() }

        // Keeps up with the other phone while the app is on screen
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { app.kitchenSharing.keepUpToDate() }
        }

        // Android only lets it start while the app is on screen
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.cookingTogether.collect { if (it != null) CookingTogetherService.start(this@MainActivity) }
            }
        }

        // Android only fills the screen by itself on a locked phone
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.cookingTimers.ringing.collect {
                    if (it.isNotEmpty()) startActivity(Intent(this@MainActivity, AlarmActivity::class.java))
                }
            }
        }

        setContent {
            val mainVm: MainViewModel = viewModel(
                factory = MainViewModel.Factory(app)
            )
            val appState by mainVm.appState.collectAsState()

            SavedTheme(app.preferencesStore, initialPrefs) {
                when (appState) {
                    AppState.LOADING -> Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }

                    AppState.READY -> {
                        val prefs by app.preferencesStore.preferences.collectAsState(initialPrefs)
                        CompositionLocalProvider(LocalShowMealtimes provides prefs.showMealtimes, LocalShowLastCooked provides prefs.showLastCooked) { MainNavHost(app = app) }
                    }
                }
            }
        }
    }

}

private data class Tab(val screen: Screen, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab(Screen.Cook, "Cook", Icons.Default.SoupKitchen),
    Tab(Screen.Timers, "Timers", Icons.Default.Timer),
    Tab(Screen.Meals, "Meals", Icons.Default.CalendarMonth),
    Tab(Screen.Foods, "Foods", Icons.Default.Restaurant),
    Tab(Screen.Settings, "Settings", Icons.Default.Settings),
)

@Composable
private fun MainNavHost(app: KitchenSyncApplication) {
    val planner: PlannerViewModel = viewModel(factory = PlannerViewModel.Factory(app))
    val data = planner.data.collectAsState().value
    val timers by app.cookingTimers.running.collectAsState(initial = emptyList())
    // In the app's scope, so leaving the screen can't cut a change short
    val changeTimers = { change: suspend CookingTimers.() -> Unit -> app.appScope.launch { app.cookingTimers.change() }; Unit }
    val sharing by app.kitchenSharing.state.collectAsState()
    val saved = app.preferencesStore.preferences.collectAsState(initial = null).value
    val welcomed = saved?.welcomed
    val setHelpIntro = { intro: HelpIntro -> app.appScope.launch { app.preferencesStore.setHelpIntro(intro) }; Unit }
    val known = if (data == null || welcomed == null) null else shouldWelcome(data, welcomed, sharing)
    // Signing in, or leaving the app, goes back to not knowing for a moment. The last answer stands until then
    var last by rememberSaveable { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(known) { if (known != null) last = known }
    val welcome = known ?: last
    if (data != null && welcome == true) {
        // Saved now, so it still comes next if the app is closed before then
        LaunchedEffect(saved?.helpIntro) { if (saved?.helpIntro == HelpIntro.CARD) setHelpIntro(HelpIntro.PAGE) }
        WelcomeScreen(data, planner, app.kitchenSharing, onSkip = { app.appScope.launch { app.preferencesStore.setWelcomed(true) } })
        return
    }
    if (data != null && welcome == false && saved?.helpIntro == HelpIntro.PAGE) {
        HowItWorksScreen(onDone = { setHelpIntro(HelpIntro.DONE) })
        return
    }
    val navController = rememberNavController()
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route

    fun openTab(screen: Screen) = navController.navigate(screen.route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    Scaffold(
        topBar = {
            // Settings shows its own, as its pages have a back button there instead
            if (currentRoute in listOf(Screen.Cook.route, Screen.Timers.route, Screen.Meals.route, Screen.Foods.route)) AppNameBar()
        },
        bottomBar = {
            if (TABS.any { it.screen.route == currentRoute }) {
                // The same as the tabs on Meals, which sit on top of it
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    TABS.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.screen.route,
                            onClick = { openTab(tab.screen) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        if (data == null || welcome == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val editMeal = { navController.navigate(Screen.EditMeal.route) }
        val editFood = { navController.navigate(Screen.EditFood.route) }
        val newFood = { planner.newFood(); editFood() }
        val back = { navController.popBackStack(); Unit }
        val openHelp = { setHelpIntro(HelpIntro.DONE); navController.navigate(Screen.Help.route) }
        NavHost(
            navController = navController,
            startDestination = Screen.Cook.route,
            // Consumed so that a form's keyboard padding doesn't count the system bar twice
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
        ) {
            composable(Screen.Cook.route) {
                Column {
                    // Asked for once there's a timer that needs it
                    val dingSeconds = app.preferencesStore.preferences.collectAsState(initial = AppPreferences()).value.dingSeconds
                    val dings by app.stepDinger.on.collectAsState(initial = emptySet())
                    if (timers.isNotEmpty() || dings.isNotEmpty()) AlarmPermissions(Modifier.padding(Dimens.page), dingsOnly = timers.isEmpty())
                    if (saved?.helpIntro == HelpIntro.CARD) {
                        val cooking by produceState(true, data) { while (true) { value = data.isCooking(LocalDateTime.now()); delay(30_000) } }
                        if (!cooking && timers.isEmpty() && dings.isEmpty()) HelpCard(openHelp, onDismiss = { setHelpIntro(HelpIntro.DONE) })
                    }
                    CookScreen(
                        data, planner, timers, changeTimers,
                        onEditMeal = editMeal,
                        onNewFood = newFood,
                        onKitchen = { navController.navigate(Screen.SetUpKitchen.route) },
                        onAddStep = { meal, step -> planner.openStep(meal.id, step); navController.navigate(Screen.AddStep.route) },
                        onPostpone = { planner.postponingId = it.id; navController.navigate(Screen.Postpone.route) },
                        fetching = isFetching(data, sharing),
                        bells = StepBells(dings, dingText(dingSeconds)) { meal, keys, today, on ->
                            app.appScope.launch { app.stepDinger.turn(on, meal, keys, today) }
                        },
                    )
                }
            }
            composable(Screen.Timers.route) {
                val prefs by app.preferencesStore.preferences.collectAsState(initial = null)
                val past by app.cookingTimers.past.collectAsState(initial = emptyList())
                TimersScreen(timers, past, prefs?.timerPresets.orEmpty(), changeTimers) { it.otherPhone(data) }
            }
            composable(Screen.Meals.route) {
                val prefs by app.preferencesStore.preferences.collectAsState(initial = AppPreferences())
                MealsScreen(
                    data, planner,
                    onEdit = editMeal,
                    onView = { navController.navigate(Screen.ViewMeal.route) },
                    onCook = { openTab(Screen.Cook) },
                    onNewFood = newFood,
                    swipes = prefs.swipes.getValue(SwipeList.MEALS),
                    look = prefs.mealLook,
                )
            }
            composable(Screen.ViewMeal.route) {
                MealViewScreen(data, planner, onClose = back, onEdit = { back(); editMeal() }, onCook = { back(); openTab(Screen.Cook) })
            }
            composable(Screen.Foods.route) {
                val prefs by app.preferencesStore.preferences.collectAsState(initial = AppPreferences())
                FoodsScreen(data, planner, onEdit = editFood, swipes = prefs.swipes.getValue(SwipeList.FOODS))
            }
            composable(Screen.EditMeal.route) {
                MealEditScreen(
                    data, planner,
                    onClose = back,
                    onSaved = { back(); openTab(Screen.Cook) },
                    onNewFood = { planner.newFood(forMeal = true); editFood() },
                )
            }
            composable(Screen.AddStep.route) {
                val meal = data.meals.find { it.id == planner.addingStepTo }
                if (meal == null) {
                    // Deleted on the other phone, say
                    LaunchedEffect(Unit) { back() }
                } else {
                    AddStepScreen(data, meal, planner.changingStep, { planner.saveOneOff(meal.id, it) }, { planner.removeOneOff(meal.id, it) }, back)
                }
            }
            composable(Screen.Postpone.route) {
                val meal = data.meals.find { it.id == planner.postponingId }
                if (meal == null) {
                    LaunchedEffect(Unit) { back() }
                } else {
                    PostponeScreen(data, meal, timers, { day, serve ->
                        planner.postpone(meal, day, serve) { app.stepDinger.move(meal.id, it, day) }
                    }, back)
                }
            }
            composable(Screen.SetUpKitchen.route) {
                KitchenSetUpScreen(data, { settings, was -> planner.saveKitchen(settings, was); back() }, "Cancel", back)
            }
            composable(Screen.EditFood.route) { FoodEditScreen(data, planner, onClose = back) }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    data, planner, app.kitchenSharing,
                    onNavigateToLicenses = { navController.navigate(Screen.Licenses.route) },
                    onHelp = openHelp,
                )
            }
            composable(Screen.Help.route) { HelpScreen(onBack = back) }
            composable(Screen.Licenses.route) { LicensesScreen(onBack = back) }
        }
    }
}
