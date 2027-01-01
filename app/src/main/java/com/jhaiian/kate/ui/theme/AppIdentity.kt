package com.jhaiian.kate.ui.theme

import android.app.Activity
import android.app.LocaleManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import com.jhaiian.kate.R
import com.jhaiian.kate.attempt
import java.util.Locale

object AppIcons {
    const val DEFAULT = "default"
    val Variants = listOf(DEFAULT, "midnight", "sunset", "ocean", "mint", "light", "christmas", "doomsday")

    fun backgroundRes(variant: String): Int = when (variant) {
        "midnight" -> R.drawable.ic_launcher_background_midnight
        "sunset" -> R.drawable.ic_launcher_background_sunset
        "ocean" -> R.drawable.ic_launcher_background_ocean
        "mint" -> R.drawable.ic_launcher_background_mint
        "light" -> R.drawable.ic_launcher_background_light
        "christmas" -> R.drawable.ic_launcher_background_christmas
        "doomsday" -> R.drawable.ic_launcher_background_doomsday
        else -> R.drawable.ic_launcher_background
    }

    fun foregroundRes(variant: String): Int = when (variant) {
        "midnight" -> R.drawable.ic_launcher_foreground_midnight
        "sunset" -> R.drawable.ic_launcher_foreground_sunset
        "ocean" -> R.drawable.ic_launcher_foreground_ocean
        "mint" -> R.drawable.ic_launcher_foreground_mint
        "light" -> R.drawable.ic_launcher_foreground_light
        "christmas" -> R.drawable.ic_launcher_foreground_christmas
        "doomsday" -> R.drawable.ic_launcher_foreground_doomsday
        else -> R.drawable.ic_launcher_foreground
    }

    fun drawableRes(variant: String): Int = when (variant) {
        "midnight" -> R.mipmap.ic_launcher_midnight
        "sunset" -> R.mipmap.ic_launcher_sunset
        "ocean" -> R.mipmap.ic_launcher_ocean
        "mint" -> R.mipmap.ic_launcher_mint
        "light" -> R.mipmap.ic_launcher_light
        "christmas" -> R.mipmap.ic_launcher_christmas
        "doomsday" -> R.mipmap.ic_launcher_doomsday
        else -> R.mipmap.ic_launcher
    }

    private fun component(context: Context, variant: String): ComponentName =
        ComponentName(context.packageName, "com.jhaiian.kate.Launcher" + variant.replaceFirstChar { it.uppercase() })

    fun current(context: Context): String {
        val pm = context.packageManager
        return Variants.firstOrNull { variant ->
            val state = runCatching { pm.getComponentEnabledSetting(component(context, variant)) }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && variant == DEFAULT)
        } ?: DEFAULT
    }

    fun apply(context: Context, variant: String) {
        if (variant !in Variants) return
        val pm = context.packageManager
        attempt {
            pm.setComponentEnabledSetting(component(context, variant), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            Variants.filter { it != variant }.forEach { other ->
                pm.setComponentEnabledSetting(component(context, other), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
        }
    }
}

object AppLanguage {
    const val SYSTEM = ""
    val Tags = listOf(SYSTEM, "en", "zh-CN", "zh-TW", "fil", "hi", "id", "pt-BR", "ru", "es", "vi", "fr", "de", "ar")
    private const val PREFS_NAME = "app_language"
    private const val KEY_TAG = "tag"

    fun get(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            val locale = locales?.takeIf { !it.isEmpty }?.get(0) ?: return SYSTEM
            val candidates = Tags.filter { it.isNotEmpty() && Locale.forLanguageTag(it).language == locale.language }
            return candidates.firstOrNull { Locale.forLanguageTag(it).country == locale.country } ?: candidates.firstOrNull() ?: SYSTEM
        }
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_TAG, SYSTEM)?.takeIf { it in Tags } ?: SYSTEM
    }

    fun set(activity: Activity, tag: String) {
        if (tag !in Tags) return
        activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString(KEY_TAG, tag).apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.getSystemService(LocaleManager::class.java)?.applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            activity.recreate()
        }
    }

    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = base.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_TAG, SYSTEM).orEmpty()
        if (tag.isEmpty()) return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(locale)
        return base.createConfigurationContext(configuration)
    }
}
