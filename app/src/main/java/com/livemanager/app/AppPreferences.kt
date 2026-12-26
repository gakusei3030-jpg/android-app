package com.livemanager.app

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

internal object AppPreferences {
    private const val FILE_NAME = "live_manager_preferences"
    private const val KEY_DARK_THEME = "dark_theme"
    private const val KEY_LANGUAGE = "language"

    fun isDarkTheme(context: Context): Boolean =
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE).getBoolean(KEY_DARK_THEME, false)

    fun setDarkTheme(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_DARK_THEME, enabled).apply()
    }

    fun setLanguage(context: Context, language: String) {
        require(language in setOf("ar", "en", "ja", "es", "tr"))
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE).edit().putString(KEY_LANGUAGE, language).apply()
    }

    fun wrap(base: Context): Context {
        val tag = base.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE).getString(KEY_LANGUAGE, "ar") ?: "ar"
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale)
        return base.createConfigurationContext(configuration)
    }
}
