package com.mapgie.kitchensync.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mapgie.kitchensync.alarm.DEFAULT_DING_SECONDS
import com.mapgie.kitchensync.alarm.DingSound
import com.mapgie.kitchensync.data.model.HelpIntro
import com.mapgie.kitchensync.data.model.MealLook
import com.mapgie.kitchensync.data.model.SwipeAction
import com.mapgie.kitchensync.data.model.SwipeDirection
import com.mapgie.kitchensync.data.model.SwipeList
import com.mapgie.kitchensync.data.model.SwipePair
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.prefsDataStore by preferencesDataStore(name = "kitchensync_prefs")

data class AppPreferences(
    val theme: String = "PEACH_LILAC",
    val wcagMode: Boolean = false,
    /** The quick timers on the Timers screen, in minutes. */
    val timerPresets: List<Int> = DEFAULT_TIMER_PRESETS,
    /** How long before a step its bell dings. */
    val dingSeconds: Int = DEFAULT_DING_SECONDS,
    val dingSound: DingSound = DingSound.USUAL,
    // Custom theme: legacy HSL hues, kept as fallback for pre-ARGB installs
    val customPrimaryHue: Float = 0f,
    val customSecondaryHue: Float = 120f,
    val customTertiaryHue: Float = 240f,
    // Custom theme: exact picked colours (0 = unset, fall back to the hue above)
    val customPrimaryArgb: Int = 0,
    val customSecondaryArgb: Int = 0,
    val customTertiaryArgb: Int = 0,
    // Custom theme: background overrides per mode (0 = derived from primary)
    val customLightBackgroundArgb: Int = 0,
    val customDarkBackgroundArgb: Int = 0,
    // Custom theme: "LIGHT", "DARK", or "SYSTEM"
    val customThemeMode: String = "SYSTEM",
    // ID of the active saved custom colour profile (-1 = none)
    val customActiveProfileId: Long = -1L,
    // Timeline: bar to colour, by name, for the ones that aren't the usual colour
    val timelineColours: Map<String, String> = emptyMap(),
    // Timeline: bar to pattern, by name, for the ones that aren't the usual pattern
    val timelinePatterns: Map<String, String> = emptyMap(),
    // Timeline: bars with their pattern on while wcagMode is off. What comes before and after cooking starts with one
    val timelinePatternsOn: Set<String> = setOf("PREHEATING", "WAITING", "RESTING"),
    // Timeline: bars whose pattern was turned off, used while wcagMode is on
    val timelinePatternsOff: Set<String> = emptySet(),
    /** What swiping a card does. */
    val swipes: Map<SwipeList, SwipePair> = SwipeList.entries.associateWith { it.usual },
    /** What the meal cards show with colour. */
    val mealLook: MealLook = MealLook(),
    /** Whether meals can be labelled breakfast, lunch and so on, and show it. */
    val showMealtimes: Boolean = false,
    /** Foods' and meals' cards say when they were last cooked, as well as their details. */
    val showLastCooked: Boolean = false,
    /** Set once someone chooses to skip the welcome. */
    val welcomed: Boolean = false,
    /** Whether this phone has been told how the app works. */
    val helpIntro: HelpIntro = HelpIntro.CARD,
    // Add more user-configurable preferences here
) {
    /** Turns the patterns of these bars on or off, for as long as the WCAG setting stays as it is now. */
    fun withTimelinePatterns(bars: Set<String>, on: Boolean): AppPreferences =
        if (wcagMode) copy(timelinePatternsOff = if (on) timelinePatternsOff - bars else timelinePatternsOff + bars)
        else copy(timelinePatternsOn = if (on) timelinePatternsOn + bars else timelinePatternsOn - bars)
}

/** Where this household's shared database is. Typed in on each phone, and never part of the app itself. */
data class SharingPreferences(
    val url: String = "",
    val key: String = "",
    /** The address this phone's foods and meals were last shared with, or blank if they never have been. */
    val sharedWith: String = "",
)

val DEFAULT_TIMER_PRESETS = listOf(5, 10, 15, 20)

class AppPreferencesStore(private val context: Context) {

    private object Keys {
        val THEME                    = stringPreferencesKey("theme")
        val WCAG_MODE                = booleanPreferencesKey("wcag_mode")
        val TIMER_PRESETS            = stringPreferencesKey("timer_presets")
        val DING_SECONDS             = intPreferencesKey("ding_seconds")
        val DING_SOUND               = stringPreferencesKey("ding_sound")
        val CUSTOM_PRIMARY_HUE       = floatPreferencesKey("custom_primary_hue")
        val CUSTOM_SECONDARY_HUE     = floatPreferencesKey("custom_secondary_hue")
        val CUSTOM_TERTIARY_HUE      = floatPreferencesKey("custom_tertiary_hue")
        val CUSTOM_PRIMARY_ARGB      = intPreferencesKey("custom_primary_argb")
        val CUSTOM_SECONDARY_ARGB    = intPreferencesKey("custom_secondary_argb")
        val CUSTOM_TERTIARY_ARGB     = intPreferencesKey("custom_tertiary_argb")
        val CUSTOM_LIGHT_BG_ARGB     = intPreferencesKey("custom_light_bg_argb")
        val CUSTOM_DARK_BG_ARGB      = intPreferencesKey("custom_dark_bg_argb")
        val CUSTOM_THEME_MODE        = stringPreferencesKey("custom_theme_mode")
        val SHARING_URL              = stringPreferencesKey("sharing_url")
        val SHARING_KEY              = stringPreferencesKey("sharing_key")
        val SESSION                  = stringPreferencesKey("sharing_session")
        val SESSION_URL              = stringPreferencesKey("sharing_session_url")
        val SHARED_WITH              = stringPreferencesKey("shared_with")
        val CUSTOM_ACTIVE_PROFILE_ID = longPreferencesKey("custom_active_profile_id")
        fun swipe(list: SwipeList, direction: SwipeDirection) = stringPreferencesKey("swipe_${list.name}_${direction.name}".lowercase())
        val MEAL_TIME_DOTS           = booleanPreferencesKey("meal_time_dots")
        val MEAL_COLOUR_BY_TAG       = booleanPreferencesKey("meal_colour_by_tag")
        val MEAL_TAG_GROUP           = stringPreferencesKey("meal_tag_group")
        val MEAL_TAG_BADGES          = booleanPreferencesKey("meal_tag_badges")
        val SHOW_MEALTIMES           = booleanPreferencesKey("show_mealtimes")
        val SHOW_LAST_COOKED         = booleanPreferencesKey("show_last_cooked")
        val TIMELINE_COLOURS         = stringSetPreferencesKey("timeline_colours")
        val TIMELINE_PATTERNS        = stringSetPreferencesKey("timeline_patterns")
        val TIMELINE_PATTERNS_ON     = stringSetPreferencesKey("timeline_patterns_on")
        val HELP_INTRO               = stringPreferencesKey("help_intro")
        val WELCOMED                 = booleanPreferencesKey("welcomed")
        val TIMELINE_PATTERNS_OFF    = stringSetPreferencesKey("timeline_patterns_off")
    }

    val preferences: Flow<AppPreferences> = context.prefsDataStore.data.map { prefs ->
        AppPreferences(
            theme                     = prefs[Keys.THEME] ?: "PEACH_LILAC",
            wcagMode                  = prefs[Keys.WCAG_MODE] ?: false,
            timerPresets              = prefs[Keys.TIMER_PRESETS]?.split(",")?.mapNotNull(String::toIntOrNull) ?: DEFAULT_TIMER_PRESETS,
            dingSeconds               = prefs[Keys.DING_SECONDS] ?: DEFAULT_DING_SECONDS,
            dingSound                 = DingSound.named(prefs[Keys.DING_SOUND]),
            customPrimaryHue          = prefs[Keys.CUSTOM_PRIMARY_HUE] ?: 0f,
            customSecondaryHue        = prefs[Keys.CUSTOM_SECONDARY_HUE] ?: 120f,
            customTertiaryHue         = prefs[Keys.CUSTOM_TERTIARY_HUE] ?: 240f,
            customPrimaryArgb         = prefs[Keys.CUSTOM_PRIMARY_ARGB] ?: 0,
            customSecondaryArgb       = prefs[Keys.CUSTOM_SECONDARY_ARGB] ?: 0,
            customTertiaryArgb        = prefs[Keys.CUSTOM_TERTIARY_ARGB] ?: 0,
            customLightBackgroundArgb = prefs[Keys.CUSTOM_LIGHT_BG_ARGB] ?: 0,
            customDarkBackgroundArgb  = prefs[Keys.CUSTOM_DARK_BG_ARGB] ?: 0,
            customThemeMode           = prefs[Keys.CUSTOM_THEME_MODE] ?: "SYSTEM",
            customActiveProfileId     = prefs[Keys.CUSTOM_ACTIVE_PROFILE_ID] ?: -1L,
            timelineColours           = prefs[Keys.TIMELINE_COLOURS].choices(),
            timelinePatterns          = prefs[Keys.TIMELINE_PATTERNS].choices(),
            timelinePatternsOn        = prefs[Keys.TIMELINE_PATTERNS_ON] ?: AppPreferences().timelinePatternsOn,
            timelinePatternsOff       = prefs[Keys.TIMELINE_PATTERNS_OFF].orEmpty(),
            swipes                    = SwipeList.entries.associateWith { it.saved(prefs[Keys.swipe(it, SwipeDirection.LEFT)], prefs[Keys.swipe(it, SwipeDirection.RIGHT)]) },
            mealLook                  = MealLook(
                timeDots    = prefs[Keys.MEAL_TIME_DOTS] ?: false,
                colourByTag = prefs[Keys.MEAL_COLOUR_BY_TAG] ?: false,
                group       = prefs[Keys.MEAL_TAG_GROUP].orEmpty(),
                badges      = prefs[Keys.MEAL_TAG_BADGES] ?: false,
            ),
            showMealtimes             = prefs[Keys.SHOW_MEALTIMES] ?: false,
            showLastCooked            = prefs[Keys.SHOW_LAST_COOKED] ?: false,
            welcomed                  = prefs[Keys.WELCOMED] ?: false,
            helpIntro                 = HelpIntro.entries.find { it.name == prefs[Keys.HELP_INTRO] } ?: HelpIntro.CARD,
        )
    }

    val sharing: Flow<SharingPreferences> = context.prefsDataStore.data.map { prefs ->
        SharingPreferences(
            url        = prefs[Keys.SHARING_URL].orEmpty(),
            key        = prefs[Keys.SHARING_KEY].orEmpty(),
            sharedWith = prefs[Keys.SHARED_WITH].orEmpty(),
        )
    }

    suspend fun setSharing(url: String, key: String) {
        context.prefsDataStore.edit { prefs ->
            prefs[Keys.SHARING_URL] = url
            prefs[Keys.SHARING_KEY] = key
        }
    }

    suspend fun setSharedWith(url: String) {
        context.prefsDataStore.edit { it[Keys.SHARED_WITH] = url }
    }

    /** The sign-in for the database at [url], or null. Kept apart by address so one is never sent to another. */
    suspend fun session(url: String): String? =
        context.prefsDataStore.data.first().let { prefs -> prefs[Keys.SESSION].takeIf { prefs[Keys.SESSION_URL] == url } }

    suspend fun setSession(url: String, session: String?) {
        context.prefsDataStore.edit { prefs ->
            if (session == null) {
                prefs.remove(Keys.SESSION)
                prefs.remove(Keys.SESSION_URL)
            } else {
                prefs[Keys.SESSION] = session
                prefs[Keys.SESSION_URL] = url
            }
        }
    }

    suspend fun setWelcomed(welcomed: Boolean) {
        context.prefsDataStore.edit { it[Keys.WELCOMED] = welcomed }
    }

    suspend fun setHelpIntro(intro: HelpIntro) {
        context.prefsDataStore.edit { it[Keys.HELP_INTRO] = intro.name }
    }

    suspend fun setTheme(theme: String) {
        context.prefsDataStore.edit { it[Keys.THEME] = theme }
    }

    suspend fun setWcagMode(enabled: Boolean) {
        context.prefsDataStore.edit { prefs ->
            prefs[Keys.WCAG_MODE] = enabled
            // Turning it on always starts with every pattern on
            if (enabled) prefs.remove(Keys.TIMELINE_PATTERNS_OFF)
        }
    }

    /** Sets a bar's colour on the timeline, or goes back to the usual one with null. */
    suspend fun setTimelineColour(bar: String, colour: String?) {
        context.prefsDataStore.edit { prefs ->
            prefs[Keys.TIMELINE_COLOURS] = prefs[Keys.TIMELINE_COLOURS].choosing(bar, colour)
        }
    }

    /** Sets a bar's pattern on the timeline and turns it on. Null goes back to the usual pattern. */
    suspend fun setTimelinePattern(bar: String, pattern: String?) {
        context.prefsDataStore.edit { prefs ->
            prefs[Keys.TIMELINE_PATTERNS] = prefs[Keys.TIMELINE_PATTERNS].choosing(bar, pattern)
            prefs.switchTimelinePatterns(setOf(bar), true)
        }
    }

    /** Goes back to the usual colours and patterns, and leaves the patterns that are on switched on. */
    suspend fun clearTimelineLook() {
        context.prefsDataStore.edit {
            it.remove(Keys.TIMELINE_COLOURS)
            it.remove(Keys.TIMELINE_PATTERNS)
        }
    }

    /** Turns the patterns of these bars on or off, for as long as the WCAG setting stays as it is now. */
    suspend fun setTimelinePatterns(bars: Set<String>, on: Boolean) {
        context.prefsDataStore.edit { it.switchTimelinePatterns(bars, on) }
    }

    private fun MutablePreferences.switchTimelinePatterns(bars: Set<String>, on: Boolean) {
        val picked = AppPreferences(
            wcagMode = this[Keys.WCAG_MODE] ?: false,
            timelinePatternsOn = this[Keys.TIMELINE_PATTERNS_ON] ?: AppPreferences().timelinePatternsOn,
            timelinePatternsOff = this[Keys.TIMELINE_PATTERNS_OFF].orEmpty(),
        ).withTimelinePatterns(bars, on)
        this[Keys.TIMELINE_PATTERNS_ON] = picked.timelinePatternsOn
        this[Keys.TIMELINE_PATTERNS_OFF] = picked.timelinePatternsOff
    }

    /** What was picked for each bar. Saved as "HOB=GOLD". */
    private fun Set<String>?.choices(): Map<String, String> = orEmpty().associate { it.substringBefore('=') to it.substringAfter('=') }

    private fun Set<String>?.choosing(bar: String, choice: String?): Set<String> {
        val others = orEmpty().filterNot { it.substringBefore('=') == bar }.toSet()
        return if (choice == null) others else others + "$bar=$choice"
    }

    suspend fun setSwipe(list: SwipeList, direction: SwipeDirection, action: SwipeAction) {
        context.prefsDataStore.edit { it[Keys.swipe(list, direction)] = action.name }
    }

    suspend fun setMealLook(look: MealLook) {
        context.prefsDataStore.edit { prefs ->
            prefs[Keys.MEAL_TIME_DOTS]     = look.timeDots
            prefs[Keys.MEAL_COLOUR_BY_TAG] = look.colourByTag
            prefs[Keys.MEAL_TAG_GROUP]     = look.group
            prefs[Keys.MEAL_TAG_BADGES]    = look.badges
        }
    }

    suspend fun setShowLastCooked(show: Boolean) {
        context.prefsDataStore.edit { it[Keys.SHOW_LAST_COOKED] = show }
    }

    suspend fun setShowMealtimes(show: Boolean) {
        context.prefsDataStore.edit { it[Keys.SHOW_MEALTIMES] = show }
    }

    suspend fun setTimerPresets(minutes: List<Int>) {
        context.prefsDataStore.edit { it[Keys.TIMER_PRESETS] = minutes.joinToString(",") }
    }

    suspend fun setDingSeconds(seconds: Int) {
        context.prefsDataStore.edit { it[Keys.DING_SECONDS] = seconds }
    }

    suspend fun setDingSound(sound: DingSound) {
        context.prefsDataStore.edit { it[Keys.DING_SOUND] = sound.name }
    }

    suspend fun setCustomHues(primaryHue: Float, secondaryHue: Float, tertiaryHue: Float) {
        context.prefsDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_PRIMARY_HUE]   = primaryHue
            prefs[Keys.CUSTOM_SECONDARY_HUE] = secondaryHue
            prefs[Keys.CUSTOM_TERTIARY_HUE]  = tertiaryHue
        }
    }

    suspend fun setCustomArgbs(primaryArgb: Int, secondaryArgb: Int, tertiaryArgb: Int) {
        context.prefsDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_PRIMARY_ARGB]   = primaryArgb
            prefs[Keys.CUSTOM_SECONDARY_ARGB] = secondaryArgb
            prefs[Keys.CUSTOM_TERTIARY_ARGB]  = tertiaryArgb
        }
    }

    suspend fun setCustomBackgroundArgbs(lightArgb: Int, darkArgb: Int) {
        context.prefsDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_LIGHT_BG_ARGB] = lightArgb
            prefs[Keys.CUSTOM_DARK_BG_ARGB]  = darkArgb
        }
    }

    suspend fun setCustomThemeMode(mode: String) {
        context.prefsDataStore.edit { it[Keys.CUSTOM_THEME_MODE] = mode }
    }

    suspend fun setCustomActiveProfileId(id: Long) {
        context.prefsDataStore.edit { it[Keys.CUSTOM_ACTIVE_PROFILE_ID] = id }
    }
}
