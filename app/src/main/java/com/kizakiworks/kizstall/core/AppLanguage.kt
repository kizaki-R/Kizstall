package com.kizakiworks.kizstall.core

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** The languages the in-app switch offers. Each is labelled in its own language. */
enum class AppLanguage(val tag: String, val label: String, val shortLabel: String) {
    TRADITIONAL_CHINESE("zh-TW", "繁體中文", "中"),
    ENGLISH("en", "English", "EN");

    companion object {
        /**
         * The choice that matches the text on screen under [locale]. Null for Simplified
         * Chinese, which the app ships but the switch does not offer; any other unlisted
         * language falls back to the English strings.
         */
        fun matching(locale: Locale): AppLanguage? = when {
            locale.language != "zh" -> ENGLISH
            locale.script == "Hant" -> TRADITIONAL_CHINESE
            locale.script.isEmpty() && locale.country in TRADITIONAL_REGIONS -> TRADITIONAL_CHINESE
            else -> null
        }

        private val TRADITIONAL_REGIONS = setOf("TW", "HK", "MO")
    }
}

/**
 * Applies the chosen language. Android 13+ stores the choice itself (the same setting
 * as the system's per-app language page); older versions need it remembered here and
 * applied to every Context that resolves strings.
 */
object Language {

    private const val PREFS = "kizstall"
    private const val KEY_TAG = "language_tag"

    fun current(context: Context): AppLanguage? =
        AppLanguage.matching(wrap(context).resources.configuration.locales[0])

    /**
     * Stores the choice without restarting the screen. On Android 13+ the activity gets
     * a configuration change; below that the caller re-reads [wrap].
     */
    fun set(context: Context, language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                LocaleList.forLanguageTags(language.tag)
        } else {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_TAG, language.tag).apply()
        }
    }

    /** [context] in the chosen language. Unchanged on Android 13+ or when nothing was chosen. */
    fun wrap(context: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return context
        val tag = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TAG, null) ?: return context
        val locale = Locale.forLanguageTag(tag)
        // Dates and language names are formatted from the process default, not the resources.
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }
}
