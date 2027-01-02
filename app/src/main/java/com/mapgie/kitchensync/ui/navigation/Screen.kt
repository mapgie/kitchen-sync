package com.mapgie.kitchensync.ui.navigation

sealed class Screen(val route: String) {
    data object Cook : Screen("cook")
    data object Timers : Screen("timers")
    data object Meals : Screen("meals")
    data object Foods : Screen("foods")
    data object Settings : Screen("settings")
    data object Help : Screen("help")
    data object Licenses : Screen("licenses")
    data object ViewMeal : Screen("view-meal")
    data object EditMeal : Screen("edit-meal")
    data object AddStep : Screen("add-step")
    data object Postpone : Screen("postpone")
    data object SetUpKitchen : Screen("set-up-kitchen")
    data object EditFood : Screen("edit-food")
}
