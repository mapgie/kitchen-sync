package com.mapgie.kitchensync.data.model

/**
 * The pictures a food category can have, in the order they're offered. [id] is saved
 * with the category and shared between phones, so never change one. The drawings are
 * in `ui/theme/CategoryIcons.kt`.
 */
enum class CategoryIcon(val id: String, val label: String) {
    STEAK("steak", "Meat"),
    DRUMSTICK("drumstick", "Chicken"),
    SAUSAGE("sausage", "Sausage"),
    FISH("fish", "Fish"),
    PRAWN("prawn", "Prawn"),
    EGG("egg", "Egg"),
    CHEESE("cheese", "Cheese"),
    PIE("pie", "Pie"),
    PIZZA("pizza", "Pizza"),
    BREAD("bread", "Bread"),
    POTATO("potato", "Potato"),
    CARROT("carrot", "Carrot"),
    LEAF("leaf", "Salad leaf"),
    PEAS("peas", "Peas"),
    MUSHROOM("mushroom", "Mushroom"),
    BOWL("bowl", "Full bowl"),
    NOODLES("noodles", "Noodles"),
    POT("pot", "Cooking pot"),
    JUG("jug", "Gravy boat"),
    SHAKER("shaker", "Salt shaker"),
    APPLE("apple", "Apple"),
    CHERRIES("cherries", "Cherries"),
    PUDDING("pudding", "Pudding"),
    CUPCAKE("cupcake", "Cupcake"),
    PLATE("plate", "Plate"),
}
