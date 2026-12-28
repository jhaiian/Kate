package com.jhaiian.kate.ui.theme

import android.content.Context
import androidx.preference.PreferenceManager

object GlassPreferences {
    private const val KEY_ENABLED = "glass_enabled"
    private const val KEY_LEVEL = "glass_level"
    private const val KEY_SURFACES = "glass_surfaces"
    private const val KEY_SURFACES_KNOWN = "glass_surfaces_known"
    private const val KEY_BLUR = "glass_blur"
    private const val KEY_TINT = "glass_tint"
    private const val KEY_HIGHLIGHT = "glass_highlight"
    private const val KEY_SHADOW = "glass_shadow"
    private const val KEY_REFRACTION = "glass_refraction"
    private const val KEY_DEPTH = "glass_depth"
    private const val KEY_FRINGE = "glass_fringe"
    private const val KEY_AMBIENT = "glass_ambient"
    private const val KEY_AMBIENT_STRENGTH = "glass_ambient_strength"
    private const val KEY_SAVER = "glass_saver"
    private const val LIST_SEPARATOR = ","

    const val LEVEL_FROSTED = 1
    const val LEVEL_GLOSSY = 2
    const val LEVEL_LIQUID = 3

    const val SURFACE_NAVIGATION = "navigation"
    const val SURFACE_TOP_BARS = "top_bars"
    const val SURFACE_MINI_PLAYER = "mini_player"
    const val SURFACE_DIALOGS = "dialogs"
    const val SURFACE_PLAYER_CONTROLS = "player_controls"
    const val SURFACE_ARTWORK = "artwork"
    const val SURFACE_LIST_CARDS = "list_cards"
    const val SURFACE_SETTINGS_CARDS = "settings_cards"

    val ALL_SURFACES = listOf(
        SURFACE_NAVIGATION,
        SURFACE_TOP_BARS,
        SURFACE_MINI_PLAYER,
        SURFACE_DIALOGS,
        SURFACE_PLAYER_CONTROLS,
        SURFACE_ARTWORK,
        SURFACE_LIST_CARDS,
        SURFACE_SETTINGS_CARDS
    )

    const val DEFAULT_ENABLED = false
    const val DEFAULT_LEVEL = LEVEL_GLOSSY
    val DEFAULT_SURFACES = setOf(SURFACE_NAVIGATION, SURFACE_TOP_BARS, SURFACE_MINI_PLAYER, SURFACE_DIALOGS, SURFACE_PLAYER_CONTROLS)
    private val FIRST_SURFACES = ALL_SURFACES - SURFACE_TOP_BARS
    const val DEFAULT_BLUR = 16
    const val DEFAULT_TINT = 45
    const val DEFAULT_HIGHLIGHT = 60
    const val DEFAULT_SHADOW = 35
    const val DEFAULT_REFRACTION = 50
    const val DEFAULT_DEPTH = true
    const val DEFAULT_FRINGE = false
    const val DEFAULT_AMBIENT = true
    const val DEFAULT_AMBIENT_STRENGTH = 60
    const val DEFAULT_SAVER = true

    const val MAX_BLUR = 40
    const val MAX_PERCENT = 100

    private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)

    private fun percent(context: Context, key: String, default: Int): Int =
        prefs(context).getInt(key, default).coerceIn(0, MAX_PERCENT)

    fun getEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, DEFAULT_ENABLED)

    fun getLevel(context: Context): Int = prefs(context).getInt(KEY_LEVEL, DEFAULT_LEVEL).coerceIn(LEVEL_FROSTED, LEVEL_LIQUID)

    fun getSurfaces(context: Context): Set<String> {
        val prefs = prefs(context)
        val raw = prefs.getString(KEY_SURFACES, null) ?: return DEFAULT_SURFACES
        val known = prefs.getString(KEY_SURFACES_KNOWN, null)?.split(LIST_SEPARATOR) ?: FIRST_SURFACES
        val added = DEFAULT_SURFACES.filter { it !in known }
        return (raw.split(LIST_SEPARATOR) + added).filter { it in ALL_SURFACES }.toSet()
    }

    fun getBlur(context: Context): Int = prefs(context).getInt(KEY_BLUR, DEFAULT_BLUR).coerceIn(0, MAX_BLUR)

    fun getTint(context: Context): Int = percent(context, KEY_TINT, DEFAULT_TINT)

    fun getHighlight(context: Context): Int = percent(context, KEY_HIGHLIGHT, DEFAULT_HIGHLIGHT)

    fun getShadow(context: Context): Int = percent(context, KEY_SHADOW, DEFAULT_SHADOW)

    fun getRefraction(context: Context): Int = percent(context, KEY_REFRACTION, DEFAULT_REFRACTION)

    fun getDepth(context: Context): Boolean = prefs(context).getBoolean(KEY_DEPTH, DEFAULT_DEPTH)

    fun getFringe(context: Context): Boolean = prefs(context).getBoolean(KEY_FRINGE, DEFAULT_FRINGE)

    fun getAmbient(context: Context): Boolean = prefs(context).getBoolean(KEY_AMBIENT, DEFAULT_AMBIENT)

    fun getAmbientStrength(context: Context): Int = percent(context, KEY_AMBIENT_STRENGTH, DEFAULT_AMBIENT_STRENGTH)

    fun getSaver(context: Context): Boolean = prefs(context).getBoolean(KEY_SAVER, DEFAULT_SAVER)

    fun save(
        context: Context,
        enabled: Boolean,
        level: Int,
        surfaces: Set<String>,
        blur: Int,
        tint: Int,
        highlight: Int,
        shadow: Int,
        refraction: Int,
        depth: Boolean,
        fringe: Boolean,
        ambient: Boolean,
        ambientStrength: Int,
        saver: Boolean
    ) {
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putInt(KEY_LEVEL, level)
            .putString(KEY_SURFACES, ALL_SURFACES.filter { it in surfaces }.joinToString(LIST_SEPARATOR))
            .putString(KEY_SURFACES_KNOWN, ALL_SURFACES.joinToString(LIST_SEPARATOR))
            .putInt(KEY_BLUR, blur)
            .putInt(KEY_TINT, tint)
            .putInt(KEY_HIGHLIGHT, highlight)
            .putInt(KEY_SHADOW, shadow)
            .putInt(KEY_REFRACTION, refraction)
            .putBoolean(KEY_DEPTH, depth)
            .putBoolean(KEY_FRINGE, fringe)
            .putBoolean(KEY_AMBIENT, ambient)
            .putInt(KEY_AMBIENT_STRENGTH, ambientStrength)
            .putBoolean(KEY_SAVER, saver)
            .apply()
    }
}
