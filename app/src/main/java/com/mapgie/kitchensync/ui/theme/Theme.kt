package com.mapgie.kitchensync.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun KitchenSyncTheme(
    appTheme:   AppTheme  = AppTheme.PEACH_LILAC,
    wcag:       Boolean   = false,
    timeline:   TimelineLook = TimelineLook(),
    customHues: Triple<Float, Float, Float>? = null,
    customArgbs: Triple<Int, Int, Int>? = null,
    customThemeMode: String = "SYSTEM",
    customLightBackgroundArgb: Int = 0,
    customDarkBackgroundArgb: Int = 0,
    content:    @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val customIsDark = when (customThemeMode) {
        "DARK"  -> true
        "LIGHT" -> false
        else    -> systemDark
    }
    val colorScheme = if (appTheme == AppTheme.CUSTOM && customHues != null) {
        val background = if (customIsDark) customDarkBackgroundArgb else customLightBackgroundArgb
        val build = { backgroundArgb: Int ->
            buildCustomColorScheme(
                primaryHue     = customHues.first,
                secondaryHue   = customHues.second,
                tertiaryHue    = customHues.third,
                primaryArgb    = customArgbs?.first ?: 0,
                secondaryArgb  = customArgbs?.second ?: 0,
                tertiaryArgb   = customArgbs?.third ?: 0,
                backgroundArgb = backgroundArgb,
                isDark         = customIsDark,
            )
        }
        if (wcag) accessibleCustomColorScheme(build, background) else build(background)
    } else {
        colorSchemeFor(appTheme, systemDark, wcag)
    }

    val effectivelyDark = when (appTheme) {
        AppTheme.CUSTOM       -> customIsDark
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
        AppTheme.MIDNIGHT_NEON_SYSTEM -> systemDark
        else                  -> appTheme.isDark
    }

    val chartColors = chartColorsFor(appTheme, colorScheme)
        .let { if (wcag) it.withWcagContrast() else it }
        .withLook(timeline)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            // The phone's own bars carry on from the band at the top and the tabs at the bottom
            @Suppress("DEPRECATION")
            window.statusBarColor = chartColors.deck.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = colorScheme.surfaceContainer.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !effectivelyDark
                isAppearanceLightNavigationBars = !effectivelyDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography  = KitchenSyncTypography,
        shapes      = KitchenSyncShapes,
    ) {
        CompositionLocalProvider(
            LocalChartColors provides chartColors,
            LocalBeyondColour provides wcag,
            LocalTimelineLook provides timeline,
            content = content,
        )
    }
}
