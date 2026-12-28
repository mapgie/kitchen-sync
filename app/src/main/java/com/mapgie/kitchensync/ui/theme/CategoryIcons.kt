package com.mapgie.kitchensync.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.data.model.CategoryIcon

/**
 * The drawings for [CategoryIcon]: rounded lines to go with the app's lettering, and a
 * soft wash inside each shape. Drawn in one colour, so `Icon(tint = ...)` recolours
 * the lines and the wash together.
 */
object CategoryIcons {
    private val drawn = mutableMapOf<CategoryIcon, ImageVector>()

    operator fun get(icon: CategoryIcon): ImageVector = drawn.getOrPut(icon) { draw(icon.id, pathsOf(icon)) }

    /** [shapes] are outlined and washed, [lines] only outlined. SVG path data on a 24 by 24 grid. */
    private class Paths(val shapes: List<String>, val lines: List<String> = emptyList())

    private fun draw(name: String, paths: Paths) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        val ink = SolidColor(Color.Black)
        (paths.shapes.map { it to ink } + paths.lines.map { it to null }).forEach { (data, wash) ->
            addPath(
                PathParser().parsePathString(data).toNodes(),
                fill = wash,
                fillAlpha = .22f,
                stroke = ink,
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

    private fun circle(x: Double, y: Double, r: Double) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun dot(x: Double, y: Double) = "M$x ${y}h.1"

    private fun pathsOf(icon: CategoryIcon): Paths = when (icon) {
        CategoryIcon.STEAK -> Paths(
            listOf("M6.5 5.5C9.5 2.8 16 3 19 6.5C22 10 21.5 14.5 18.5 16.5C15.5 18.5 14 17.5 11.5 19.5C8.5 21.8 4 20.5 3 16.5C2 12.5 3.5 8.2 6.5 5.5z"),
            listOf(circle(15.2, 10.0, 2.2), "M6.8 14.6C7.4 12.4 8.8 11 10.4 10.4"),
        )
        CategoryIcon.DRUMSTICK -> Paths(
            listOf("M10.2 13.8C8.2 11 9 7 11.8 4.9C14.6 2.8 18.3 2.9 20 4.9C21.7 6.9 21.3 10.2 19 12.6C16.6 15.1 12.8 15.9 10.2 13.8z"),
            listOf("M9.4 12.6L6.2 15.8A2.3 2.3 0 1 0 4.6 19.4A2.3 2.3 0 1 0 8.2 17.8L11.4 14.6", "M14 7C15 6.2 16.2 5.9 17.4 6.3"),
        )
        CategoryIcon.SAUSAGE -> Paths(
            listOf("M3.4 8.6C3.2 4.8 8.4 4.2 9.2 7.6C10 11.2 12.6 13.8 16.2 14.4C20 15 19.4 20.4 15.6 20.2C9 19.8 3.8 15 3.4 8.6z"),
            listOf("M5.2 5.4L4.6 3.2", "M18.6 18.2L21 18.8", "M7 13.6L9.4 11.8", "M11 17.2L12.8 14.8"),
        )
        CategoryIcon.FISH -> Paths(
            listOf("M2.2 12C5 6.8 12.6 4.8 17 12C12.6 19.2 5 17.2 2.2 12z", "M17 12L21.8 7.6C21 10.4 21 13.6 21.8 16.4z"),
            listOf(dot(6.6, 11.2), "M10.2 8.9C11.4 10.8 11.4 13.2 10.2 15.1"),
        )
        CategoryIcon.PRAWN -> Paths(
            listOf("M18.5 6.5C12 3.5 4 7 4 13.5C4 18 8 20.5 11.5 20C10.5 18 11.5 16.6 13 16C10 16 9.2 13.6 10.5 12C12 10.3 15.5 11 18.5 11C20.5 11 20.5 7.5 18.5 6.5z"),
            listOf("M19.4 7L21.6 3.6", dot(16.8, 8.4), "M10 6.2L11.6 11", "M5 10L9.8 13.2", "M5 16.4L10.4 15.2"),
        )
        CategoryIcon.EGG -> Paths(
            listOf(
                "M8 4.5C11 2.5 14 4.5 16.5 5.5C20 6.8 22 10 20.5 13.5C19.3 16.3 16.5 16.2 14.5 18C12 20.3 7.5 21 5 18C2.8 15.3 4.2 13 4 10.5C3.9 8 5.8 6 8 4.5z",
                circle(11.8, 11.4, 3.4),
            ),
        )
        CategoryIcon.CHEESE -> Paths(
            listOf("M3 12L15 5C18.5 5.4 21 8.2 21 12V18a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1z"),
            listOf("M3 12h18", circle(8.2, 15.6, 1.2), circle(15.6, 15.4, 1.5)),
        )
        CategoryIcon.PIE -> Paths(
            listOf("M3 13C3 8.8 7 6.8 12 6.8S21 8.8 21 13z", "M4.4 13h15.2l-1.5 5.2a2 2 0 0 1-1.9 1.4H7.8a2 2 0 0 1-1.9-1.4z"),
            listOf("M8.6 10.4l.7-.9", "M12 10.2V9.2", "M15.4 10.4l-.7-.9", "M9.6 4.4C8.8 3.4 10.4 2.8 9.6 1.6", "M14.4 4.4C13.6 3.4 15.2 2.8 14.4 1.6"),
        )
        CategoryIcon.PIZZA -> Paths(
            listOf("M3.5 6.5C9 3.2 15 3.2 20.5 6.5L12.8 20.6a.9.9 0 0 1-1.6 0z"),
            listOf("M5.3 9.7C9.8 7.3 14.2 7.3 18.7 9.7", circle(10.2, 12.0, 1.1), circle(13.4, 14.6, 1.1)),
        )
        CategoryIcon.BREAD -> Paths(
            listOf("M7 4.5H17a4 4 0 0 1 2.5 7.1V18a1.8 1.8 0 0 1-1.8 1.8H6.3A1.8 1.8 0 0 1 4.5 18V11.6A4 4 0 0 1 7 4.5z"),
            listOf("M9 10.6l1.6-1.8", "M12.2 13.8l3-3.4"),
        )
        CategoryIcon.POTATO -> Paths(
            listOf("M3.2 14.8C2.8 11 6.2 9.6 8.4 7.2C10.8 4.6 14.8 3 18 4.6C21.8 6.4 22 10.8 19.8 13.6C17.8 16 14.8 16 12.4 18C9.2 20.6 3.8 19.8 3.2 14.8z"),
            listOf("M8 12.6C8.5 11.9 9.3 11.9 9.8 12.6", "M14.4 8.6C14.9 7.9 15.7 7.9 16.2 8.6", dot(8.4, 16.4), dot(13.2, 13.0), dot(17.6, 11.8)),
        )
        CategoryIcon.CARROT -> Paths(
            listOf("M13.4 7.4C15.4 7.2 16.8 8.6 16.6 10.6C16 14.6 10 19.5 4.6 20.4a.9.9 0 0 1-1-1C4.5 14 9.4 8 13.4 7.4z"),
            listOf("M16 8C15.4 5.8 15.8 4 17 2.8", "M16 8C18.2 8.6 20 8.2 21.2 7", "M16 8L20.2 3.8", "M9.4 11l1.9 1.9", "M7 14.8l1.7 1.7"),
        )
        CategoryIcon.LEAF -> Paths(
            listOf("M6.4 18.4C2.4 12 6.6 4.4 20 4C20.6 15.6 14 21.4 6.4 18.4z"),
            listOf("M3.8 21C6.8 15.4 10.4 11.6 15 9", "M9.4 13.4V9.6", "M9.4 13.4H13.6"),
        )
        CategoryIcon.PEAS -> Paths(
            listOf("M2.4 7.6C5 9.6 8.6 10.6 12 10.6S19 9.6 21.6 7.6C21.8 14.4 17.6 18.6 12 18.6S2.2 14.4 2.4 7.6z"),
            listOf(circle(7.6, 13.0, 1.3), circle(12.0, 14.4, 1.3), circle(16.4, 13.0, 1.3)),
        )
        CategoryIcon.MUSHROOM -> Paths(
            listOf(
                "M3 12.4C3 7.4 7 3.8 12 3.8S21 7.4 21 12.4c0 .9-.6 1.4-1.4 1.4H4.4C3.6 13.8 3 13.3 3 12.4z",
                "M9.2 13.8C9.4 16 9 17.4 8.7 18.6a1.5 1.5 0 0 0 1.4 1.9h3.8a1.5 1.5 0 0 0 1.4-1.9C15 17.4 14.6 16 14.8 13.8z",
            ),
            listOf(circle(9.0, 9.0, 1.1), dot(14.6, 7.8), dot(16.4, 11.0)),
        )
        CategoryIcon.BOWL -> Paths(
            listOf("M3 12.4h18c0 4.4-3 7.6-7 7.6h-4c-4 0-7-3.2-7-7.6z", "M5.4 12.4C5.4 8.6 8.4 6.4 12 6.4s6.6 2.2 6.6 6z"),
            listOf(dot(9.2, 9.8), dot(12.4, 9.0), dot(15.0, 10.2)),
        )
        CategoryIcon.NOODLES -> Paths(
            listOf("M3 12.4h18c0 4.4-3 7.6-7 7.6h-4c-4 0-7-3.2-7-7.6z"),
            listOf("M5.8 12.4V9.4a1.7 1.7 0 0 1 3.4 0v3", "M9.2 12.4V8.4a1.7 1.7 0 0 1 3.4 0v4", "M15 12.4L18 3.4", "M18.2 12.4L21.2 4.6"),
        )
        CategoryIcon.POT -> Paths(
            listOf("M5 11h14v6a3 3 0 0 1-3 3H8a3 3 0 0 1-3-3z", "M6.4 11C6.8 8.2 9 6.8 12 6.8s5.2 1.4 5.6 4.2z"),
            listOf("M3.6 11h16.8", "M12 6.8V4.6", "M5 14H2.6", "M19 14h2.4"),
        )
        CategoryIcon.JUG -> Paths(
            listOf("M2.4 6.6C5.4 6.4 7 8.4 9.6 8.4H17C17 13.8 14.6 17 11 17C7 17 4.2 13 2.4 6.6z"),
            listOf("M16.8 10C20 7.6 22.8 10.4 20.8 12.8C19.6 14.2 17.6 14.4 15.8 13.8", "M11 17v2.8", "M7.6 19.8h6.8"),
        )
        CategoryIcon.SHAKER -> Paths(
            listOf("M8 9h8l1.5 9.3a1.9 1.9 0 0 1-1.9 2.2H8.4a1.9 1.9 0 0 1-1.9-2.2z"),
            listOf("M8 9V7.2a4 4 0 0 1 8 0V9", dot(10.6, 6.4), dot(13.4, 6.4), "M10 13.6h4"),
        )
        CategoryIcon.APPLE -> Paths(
            listOf("M12 7.5C10 5.8 4 5.8 4 12.5C4 17 7 21 9.5 21C10.7 21 11 20.4 12 20.4S13.3 21 14.5 21C17 21 20 17 20 12.5C20 5.8 14 5.8 12 7.5z"),
            listOf("M12 7.5C12 5.4 12.6 3.8 14.4 2.8", "M7.2 12.6C7.2 11 7.8 10 8.8 9.6"),
        )
        CategoryIcon.CHERRIES -> Paths(
            listOf(circle(7.2, 16.4, 4.0), circle(16.8, 15.4, 4.0), "M14.4 3C17 2.2 19.8 3.4 20.8 6C18.2 7 15.4 5.8 14.4 3z"),
            listOf("M7.6 12.4C8.2 8.4 10.6 5 14.4 3", "M16.6 11.4C16.4 8.4 15.6 5.4 14.4 3"),
        )
        CategoryIcon.PUDDING -> Paths(
            listOf("M5.6 17C5.6 10.6 7.8 7 12 7s6.4 3.6 6.4 10z"),
            listOf(
                "M6.6 11.4C7.4 13.6 9 13.6 9.6 12C10.4 14.8 13.2 14.8 14 12C14.8 13.6 16.6 13.6 17.4 11.4",
                circle(12.0, 5.0, 1.6), "M2.8 17h18.4C20.6 19 19.4 20 17.6 20H6.4C4.6 20 3.4 19 2.8 17z",
            ),
        )
        CategoryIcon.CUPCAKE -> Paths(
            listOf(
                "M6.2 13.6a2.5 2.5 0 0 1 .3-4.8C7 6.2 9.3 5.2 12 5.2s5 1 5.5 3.6a2.5 2.5 0 0 1 .3 4.8z",
                "M6.2 13.6h11.6l-1.3 5.9a1.6 1.6 0 0 1-1.6 1.2H9.1a1.6 1.6 0 0 1-1.6-1.2z",
            ),
            listOf("M12 5.2V3", "M10.3 16.4l.3 1.8", "M13.7 16.4l-.3 1.8"),
        )
        CategoryIcon.PLATE -> Paths(
            listOf(circle(12.0, 12.0, 5.4)),
            listOf(circle(12.0, 12.0, 2.4), "M1.9 5v3.6a1.5 1.5 0 0 0 3 0V5", "M3.4 10.1V19", "M21.2 19V5C19.6 6.6 19.2 9.6 19.4 12.6h1.8"),
        )
    }
}
