package com.mapgie.kitchensync.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mapgie.kitchensync.R

/** The app's own lettering, for its name and the title of each screen. Everything else uses the phone's font. */
val BrandFontFamily = FontFamily(Font(R.font.comfortaa_bold, FontWeight.Bold))

// ── App typography ────────────────────────────────────────────────────────────
// Omit `color` from all TextStyle entries — let MaterialTheme propagate it.
// Hardcoded colours break contrast in non-default themes.
//
// Each size has one job, so the same kind of thing looks the same on every screen:
//   headlineMedium  the title of a screen
//   titleLarge      a section of a screen, or the name of a meal
//   titleMedium     the name of anything smaller: a food, a job, a setting
//   titleSmall      a label above a group
//   bodyLarge       things to read and fill in
//   bodyMedium      details
//   bodySmall       small print
//   label*          buttons, chips and tags

val KitchenSyncTypography = Typography(
    displayMedium  = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 40.sp, lineHeight = 48.sp),
    headlineLarge  = TextStyle(fontWeight = FontWeight.Bold,     fontSize = 32.sp, lineHeight = 40.sp, fontFamily = BrandFontFamily),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold,     fontSize = 26.sp, lineHeight = 34.sp, fontFamily = BrandFontFamily),
    titleLarge     = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium    = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall     = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge      = TextStyle(fontWeight = FontWeight.Normal,   fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium     = TextStyle(fontWeight = FontWeight.Normal,   fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall      = TextStyle(fontWeight = FontWeight.Normal,   fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge     = TextStyle(fontWeight = FontWeight.Medium,   fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium    = TextStyle(fontWeight = FontWeight.Medium,   fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall     = TextStyle(fontWeight = FontWeight.Medium,   fontSize = 12.sp, lineHeight = 16.sp),
)
