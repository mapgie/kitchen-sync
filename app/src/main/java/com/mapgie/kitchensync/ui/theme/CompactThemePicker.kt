package com.mapgie.kitchensync.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mapgie.kitchensync.ui.components.AppCard
import com.mapgie.kitchensync.ui.components.Segmented
import com.mapgie.kitchensync.ui.screens.settings.GroupLabel
import com.mapgie.kitchensync.ui.screens.settings.SwitchRow

// ── Theme mode ────────────────────────────────────────────────────────────────

private enum class ThemeMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark")
}

// ── Standard palette catalogue ────────────────────────────────────────────────
//
// Maps named palettes to their light, dark, and system AppTheme variants.

private enum class StandardPalette(
    val displayName: String,
    val lightTheme: AppTheme,
    val darkTheme: AppTheme,
    val systemTheme: AppTheme,
) {
    // Classic
    PEACH_LILAC  ("Peach & Lilac",       AppTheme.PEACH_LILAC,  AppTheme.PEACH_LILAC_DARK,  AppTheme.PEACH_LILAC_SYSTEM),
    CORAL        ("Coral",               AppTheme.CORAL,        AppTheme.CORAL_DARK,        AppTheme.CORAL_SYSTEM),
    TEAL         ("Teal",                AppTheme.TURQUOISE,    AppTheme.TURQUOISE_DARK,    AppTheme.SYSTEM),
    SAGE         ("Sage",                AppTheme.GREEN,        AppTheme.GREEN_DARK,        AppTheme.GREEN_SYSTEM),
    // Fun
    SUMMER_CANDY ("Summer Candy",        AppTheme.SUMMER_CANDY, AppTheme.SUMMER_CANDY_DARK, AppTheme.SUMMER_CANDY_SYSTEM),
    BEACH_VIBES  ("Beach Vibes",         AppTheme.BEACH_VIBES,  AppTheme.BEACH_VIBES_DARK,  AppTheme.BEACH_VIBES_SYSTEM),
    PEACH_MELBA  ("Peach Melba",         AppTheme.PEACH_MELBA,  AppTheme.PEACH_MELBA_DARK,  AppTheme.PEACH_MELBA_SYSTEM),
    DISCO        ("Disco Party",         AppTheme.DISCO,        AppTheme.DISCO_DARK,        AppTheme.DISCO_SYSTEM),
    METAL_CHICK  ("Metal Chic",          AppTheme.METAL_CHICK,  AppTheme.METAL_CHICK_DARK,  AppTheme.METAL_CHICK_SYSTEM),
    WHIMSY       ("Whimsy",              AppTheme.WHIMSY,       AppTheme.WHIMSY_DARK,       AppTheme.WHIMSY_SYSTEM),
    COLOUR_HAPPY ("Colour Me Happy",     AppTheme.COLOUR_HAPPY, AppTheme.COLOUR_HAPPY_DARK, AppTheme.COLOUR_HAPPY_SYSTEM),
    DRAGON_FIRE  ("Dragon Fire",         AppTheme.DRAGON_FIRE,  AppTheme.DRAGON_FIRE_DARK,  AppTheme.DRAGON_FIRE_SYSTEM),
    MIDNIGHT_NEON("Midnight Neon",       AppTheme.MIDNIGHT_NEON,AppTheme.MIDNIGHT_NEON_DARK,AppTheme.MIDNIGHT_NEON_SYSTEM),
    // Accessibility
    MAX_CONTRAST ("Max Contrast",        AppTheme.HIGH_CONTRAST_LIGHT, AppTheme.HIGH_CONTRAST_DARK, AppTheme.HIGH_CONTRAST_LIGHT),
    BLUE_ORANGE  ("Blue & Orange",       AppTheme.BLUE_ORANGE,  AppTheme.BLUE_ORANGE,       AppTheme.BLUE_ORANGE),
}

private fun StandardPalette.inMode(mode: ThemeMode) = when (mode) {
    ThemeMode.DARK   -> darkTheme
    ThemeMode.SYSTEM -> systemTheme
    ThemeMode.LIGHT  -> lightTheme
}

// ── ThemeMode extension — derived from AppTheme ───────────────────────────────

private val AppTheme.themeMode: ThemeMode? get() = when (this) {
    AppTheme.SYSTEM,
    AppTheme.PEACH_LILAC_SYSTEM,
    AppTheme.CORAL_SYSTEM,
    AppTheme.GREEN_SYSTEM,
    AppTheme.SUMMER_CANDY_SYSTEM,
    AppTheme.BEACH_VIBES_SYSTEM,
    AppTheme.PEACH_MELBA_SYSTEM,
    AppTheme.DISCO_SYSTEM,
    AppTheme.METAL_CHICK_SYSTEM,
    AppTheme.WHIMSY_SYSTEM,
    AppTheme.COLOUR_HAPPY_SYSTEM,
    AppTheme.DRAGON_FIRE_SYSTEM,
    AppTheme.MIDNIGHT_NEON_SYSTEM,
    AppTheme.HIGH_CONTRAST_LIGHT -> ThemeMode.SYSTEM
    AppTheme.PEACH_LILAC_DARK,
    AppTheme.CORAL_DARK,
    AppTheme.TURQUOISE_DARK,
    AppTheme.GREEN_DARK,
    AppTheme.SUMMER_CANDY_DARK,
    AppTheme.BEACH_VIBES_DARK,
    AppTheme.PEACH_MELBA_DARK,
    AppTheme.DISCO_DARK,
    AppTheme.METAL_CHICK_DARK,
    AppTheme.WHIMSY_DARK,
    AppTheme.COLOUR_HAPPY_DARK,
    AppTheme.DRAGON_FIRE_DARK,
    AppTheme.MIDNIGHT_NEON_DARK,
    AppTheme.HIGH_CONTRAST_DARK  -> ThemeMode.DARK
    else                         -> ThemeMode.LIGHT
}

private val AppTheme.standardPalette: StandardPalette? get() = when (this) {
    AppTheme.PEACH_LILAC, AppTheme.PEACH_LILAC_DARK, AppTheme.PEACH_LILAC_SYSTEM           -> StandardPalette.PEACH_LILAC
    AppTheme.CORAL, AppTheme.CORAL_DARK, AppTheme.CORAL_SYSTEM                             -> StandardPalette.CORAL
    AppTheme.TURQUOISE, AppTheme.TURQUOISE_DARK, AppTheme.SYSTEM                           -> StandardPalette.TEAL
    AppTheme.GREEN, AppTheme.GREEN_DARK, AppTheme.GREEN_SYSTEM                             -> StandardPalette.SAGE
    AppTheme.SUMMER_CANDY, AppTheme.SUMMER_CANDY_DARK, AppTheme.SUMMER_CANDY_SYSTEM        -> StandardPalette.SUMMER_CANDY
    AppTheme.BEACH_VIBES, AppTheme.BEACH_VIBES_DARK, AppTheme.BEACH_VIBES_SYSTEM           -> StandardPalette.BEACH_VIBES
    AppTheme.PEACH_MELBA, AppTheme.PEACH_MELBA_DARK, AppTheme.PEACH_MELBA_SYSTEM           -> StandardPalette.PEACH_MELBA
    AppTheme.DISCO, AppTheme.DISCO_DARK, AppTheme.DISCO_SYSTEM                             -> StandardPalette.DISCO
    AppTheme.METAL_CHICK, AppTheme.METAL_CHICK_DARK, AppTheme.METAL_CHICK_SYSTEM           -> StandardPalette.METAL_CHICK
    AppTheme.WHIMSY, AppTheme.WHIMSY_DARK, AppTheme.WHIMSY_SYSTEM                         -> StandardPalette.WHIMSY
    AppTheme.COLOUR_HAPPY, AppTheme.COLOUR_HAPPY_DARK, AppTheme.COLOUR_HAPPY_SYSTEM        -> StandardPalette.COLOUR_HAPPY
    AppTheme.DRAGON_FIRE, AppTheme.DRAGON_FIRE_DARK, AppTheme.DRAGON_FIRE_SYSTEM           -> StandardPalette.DRAGON_FIRE
    AppTheme.MIDNIGHT_NEON, AppTheme.MIDNIGHT_NEON_DARK, AppTheme.MIDNIGHT_NEON_SYSTEM     -> StandardPalette.MIDNIGHT_NEON
    AppTheme.HIGH_CONTRAST_LIGHT, AppTheme.HIGH_CONTRAST_DARK                             -> StandardPalette.MAX_CONTRAST
    AppTheme.BLUE_ORANGE                                                                   -> StandardPalette.BLUE_ORANGE
    AppTheme.CUSTOM                                                                        -> null
}

// ── CompactThemePicker ────────────────────────────────────────────────────────

/**
 * A self-contained theme picker for use in Settings > Appearance.
 *
 * Shows a System / Light / Dark row, a WCAG accessibility toggle, and a tile for
 * each palette in the colours it would really use. Changing the mode re-selects the same palette in the
 * new mode; while the custom theme is active the mode row drives the custom
 * theme's own light/dark/system preference instead. Changing the palette keeps
 * the current mode.
 *
 * The custom section shows one row per colour role (primary, secondary,
 * tertiary) plus light/dark background overrides. Each row opens the shared
 * [ColorPickerDialog]; the exact picked colour is what the applied theme uses.
 *
 * @param customExtra      Sits under the custom colours, for saving them.
 * @param currentTheme     The currently active [AppTheme].
 * @param wcagMode         Whether WCAG high-contrast adjustment is enabled.
 * @param onThemeSelected  Called when the user taps a palette or switches mode.
 * @param onWcagToggled    Called when the user toggles the WCAG switch.
 */
@Composable
fun CompactThemePicker(
    currentTheme: AppTheme,
    wcagMode: Boolean,
    onThemeSelected: (AppTheme) -> Unit,
    onWcagToggled: (Boolean) -> Unit,
    customPrimaryHue: Float = 0f,
    customSecondaryHue: Float = 120f,
    customTertiaryHue: Float = 240f,
    customPrimaryArgb: Int = 0,
    customSecondaryArgb: Int = 0,
    customTertiaryArgb: Int = 0,
    customLightBackgroundArgb: Int = 0,
    customDarkBackgroundArgb: Int = 0,
    customThemeMode: String = "SYSTEM",
    onCustomHuesChange: (Float, Float, Float) -> Unit = { _, _, _ -> },
    onCustomArgbsChange: (Int, Int, Int) -> Unit = { _, _, _ -> },
    onCustomBackgroundArgbsChange: (Int, Int) -> Unit = { _, _ -> },
    onCustomThemeModeChange: (String) -> Unit = {},
    customExtra: @Composable () -> Unit = {},
) {
    val isCustom       = currentTheme == AppTheme.CUSTOM
    val currentMode    = currentTheme.themeMode ?: ThemeMode.LIGHT
    val currentPalette = currentTheme.standardPalette
    val systemDark     = isSystemInDarkTheme()
    val customIsDark   = when (customThemeMode) {
        "DARK"  -> true
        "LIGHT" -> false
        else    -> systemDark
    }

    Column(verticalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {

        // ── Brightness ────────────────────────────────────────────────────────
        val mode = if (isCustom) ThemeMode.entries.find { it.name == customThemeMode } ?: ThemeMode.SYSTEM else currentMode
        GroupLabel("Brightness")
        Segmented(ThemeMode.entries.map { it to it.label }, mode, {
            // A custom theme stays chosen, and has its own light, dark or system setting
            if (isCustom) onCustomThemeModeChange(it.name) else onThemeSelected((currentPalette ?: StandardPalette.TEAL).inMode(it))
        })

        // ── WCAG toggle (standard palettes only — custom colours are exact) ───
        if (!isCustom) {
            SwitchRow(
                label           = "WCAG accessible colours",
                supportingText  = "Increases contrast for text and interactive elements",
                checked         = wcagMode,
                onCheckedChange = onWcagToggled,
            )
        }

        // ── Palette tiles ─────────────────────────────────────────────────────
        GroupLabel("Colour palette", Modifier.padding(top = Dimens.cardGap))

        // Swatches show exactly what the applied theme will use for the
        // currently selected custom mode.
        val customPrimaryPreview   = resolveCustomRoleColor(customPrimaryArgb,   customPrimaryHue,   isPrimary = true,  isDark = customIsDark)
        val customSecondaryPreview = resolveCustomRoleColor(customSecondaryArgb, customSecondaryHue, isPrimary = false, isDark = customIsDark)
        val customTertiaryPreview  = resolveCustomRoleColor(customTertiaryArgb,  customTertiaryHue,  isPrimary = false, isDark = customIsDark)

        val tiles = StandardPalette.entries.map { palette ->
            val theme = palette.inMode(mode)
            val scheme = remember(theme, systemDark, wcagMode) { colorSchemeFor(theme, systemDark, wcagMode) }
            Tile(palette.displayName, listOf(scheme.primary, scheme.secondary, scheme.tertiary), palette == currentPalette, theme)
        } + Tile("Custom", listOf(customPrimaryPreview, customSecondaryPreview, customTertiaryPreview), isCustom, AppTheme.CUSTOM)
        Column(Modifier.selectableGroup(), Arrangement.spacedBy(Dimens.related)) {
            tiles.chunked(3).forEach { row ->
                // As tall as the longest name in the row needs
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(Dimens.related)) {
                    row.forEach { tile -> PaletteTile(tile, { onThemeSelected(tile.theme) }, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        AnimatedVisibility(visible = isCustom) {
            Column(Modifier.padding(top = Dimens.cardGap), Arrangement.spacedBy(Dimens.related)) {
                GroupLabel("Your colours")
                AppCard {
                    Column(Modifier.padding(horizontal = Dimens.card, vertical = Dimens.related)) {
                        CustomColorRow(
                            label        = "Primary",
                            color        = customPrimaryPreview,
                            onArgbChange = { argb ->
                                onCustomArgbsChange(argb, customSecondaryArgb, customTertiaryArgb)
                                onCustomHuesChange(argb.hueDegrees(), customSecondaryHue, customTertiaryHue)
                            },
                        )
                        CustomColorRow(
                            label        = "Secondary",
                            color        = customSecondaryPreview,
                            onArgbChange = { argb ->
                                onCustomArgbsChange(customPrimaryArgb, argb, customTertiaryArgb)
                                onCustomHuesChange(customPrimaryHue, argb.hueDegrees(), customTertiaryHue)
                            },
                        )
                        CustomColorRow(
                            label        = "Tertiary",
                            color        = customTertiaryPreview,
                            onArgbChange = { argb ->
                                onCustomArgbsChange(customPrimaryArgb, customSecondaryArgb, argb)
                                onCustomHuesChange(customPrimaryHue, customSecondaryHue, argb.hueDegrees())
                            },
                        )
                        CustomColorRow(
                            label         = "Background (light)",
                            color         = if (customLightBackgroundArgb != 0) Color(customLightBackgroundArgb) else null,
                            autoFallback  = Color.hsl(customPrimaryPreview.hueDegreesOf(), 0.08f, 0.98f),
                            onArgbChange  = { argb -> onCustomBackgroundArgbsChange(argb, customDarkBackgroundArgb) },
                            onReset       = { onCustomBackgroundArgbsChange(0, customDarkBackgroundArgb) },
                        )
                        CustomColorRow(
                            label         = "Background (dark)",
                            color         = if (customDarkBackgroundArgb != 0) Color(customDarkBackgroundArgb) else null,
                            autoFallback  = Color.hsl(customPrimaryPreview.hueDegreesOf(), 0.05f, 0.10f),
                            onArgbChange  = { argb -> onCustomBackgroundArgbsChange(customLightBackgroundArgb, argb) },
                            onReset       = { onCustomBackgroundArgbsChange(customLightBackgroundArgb, 0) },
                        )
                        customExtra()
                    }
                }
            }
        }
    }
}

// ── Colour helpers ────────────────────────────────────────────────────────────

private fun Int.hueDegrees(): Float {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(this, hsv)
    return hsv[0]
}

private fun Color.hueDegreesOf(): Float = toArgb().hueDegrees()

// ── Palette tile ──────────────────────────────────────────────────────────────

private class Tile(val name: String, val colours: List<Color>, val selected: Boolean, val theme: AppTheme)

/** A palette's three colours and its name. The chosen one is filled, outlined and ticked. */
@Composable
private fun PaletteTile(tile: Tile, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val selected = tile.selected
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier
            .clip(shape)
            .background(if (selected) scheme.primaryContainer else scheme.surfaceContainer)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) scheme.primary else scheme.outlineVariant, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Dimens.line, vertical = Dimens.cardGap),
        Arrangement.spacedBy(Dimens.related, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.line)) {
            tile.colours.forEachIndexed { index, colour ->
                Swatch(colour, 22.dp) {
                    if (selected && index == 1) Icon(Icons.Default.Check, contentDescription = null, Modifier.size(16.dp), tint = PlannerColors.on(colour))
                }
            }
        }
        Text(
            tile.name,
            color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/** One colour of a theme. Outlined, so a pale one still shows. */
@Composable
internal fun Swatch(colour: Color, size: Dp, content: @Composable () -> Unit = {}) {
    Box(
        Modifier.size(size).background(colour, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .4f), CircleShape),
        Alignment.Center,
    ) { content() }
}

// ── Custom colour row (opens the shared picker dialog) ───────────────────────

/**
 * One row per customisable colour. Shows the resolved swatch and hex, and opens
 * [ColorPickerDialog] on tap. For background rows [color] may be null, meaning
 * "Auto" (derived from the primary colour); [autoFallback] seeds the picker and
 * [onReset] restores Auto.
 */
@Composable
private fun CustomColorRow(
    label:        String,
    color:        Color?,
    onArgbChange: (Int) -> Unit,
    autoFallback: Color? = null,
    onReset:      (() -> Unit)? = null,
) {
    var showPicker by remember { mutableStateOf(false) }
    val displayColor = color ?: autoFallback ?: Color.Gray
    val isAuto       = color == null

    if (showPicker) {
        ColorPickerDialog(
            label       = label,
            currentArgb = displayColor.toArgb(),
            onDismiss   = { showPicker = false },
            onConfirm   = { newArgb ->
                onArgbChange(newArgb)
                showPicker = false
            },
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { role = Role.Button }
            .clickable { showPicker = true }
            .padding(vertical = 10.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Swatch(displayColor, 32.dp)
        Text(
            text     = label,
            modifier = Modifier.weight(1f),
            style    = MaterialTheme.typography.bodyMedium,
        )
        if (isAuto) {
            Text(
                text  = "Auto",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text  = "#%06X".format(displayColor.toArgb() and 0xFFFFFF),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onReset != null) {
                TextButton(onClick = onReset) { Text("Auto") }
            }
        }
        Icon(
            imageVector        = Icons.Default.ChevronRight,
            contentDescription = null,
            tint               = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
