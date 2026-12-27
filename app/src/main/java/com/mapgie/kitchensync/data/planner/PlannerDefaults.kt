package com.mapgie.kitchensync.data.planner

import com.mapgie.kitchensync.data.model.Category
import com.mapgie.kitchensync.data.model.CookMethod
import com.mapgie.kitchensync.data.model.MethodKind
import com.mapgie.kitchensync.data.model.NamedItem
import com.mapgie.kitchensync.data.model.PlannerSettings

/** What a new kitchen starts with, until someone changes it or imports their own. */
val DEFAULT_SETTINGS = PlannerSettings(
    categories = listOf(
        Category("meat", "Meat", raw = true),
        Category("chicken", "Chicken", raw = true),
        Category("fish", "Fish", raw = true),
        Category("vegetables", "Vegetables"),
        Category("fruit", "Fruit"),
        Category("sides", "Sides"),
    ),
    methods = listOf(
        CookMethod("none", "None", MethodKind.NONE),
        CookMethod("oven", "Oven", MethodKind.OVEN),
        CookMethod("grill", "Grill", MethodKind.GRILL),
        CookMethod("hob", "Hob", MethodKind.HOB),
        CookMethod("microwave", "Microwave", MethodKind.MICROWAVE),
    ),
    preps = listOf(
        NamedItem("wash", "Wash"),
        NamedItem("peel", "Peel"),
        NamedItem("chop", "Chop"),
        NamedItem("season", "Season"),
        NamedItem("out-of-the-fridge", "Out of the fridge", wait = true),
        NamedItem("defrost", "Defrost", wait = true),
    ),
    finishes = listOf(
        NamedItem("rest", "Rest"),
        NamedItem("cover-with-foil", "Cover with foil"),
        NamedItem("slice", "Slice"),
        NamedItem("drain", "Drain"),
    ),
    tagGroups = listOf(NamedItem("occasion", "Occasion"), NamedItem("type", "Type"), NamedItem("origin", "Origin")),
)
