package com.kimia.appstore.util

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

object LocaleManager {
    fun apply(language: String) {
        val locale = if (language.equals("fa", ignoreCase = true)) Locale.forLanguageTag("fa") else Locale.ENGLISH
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.create(locale))
    }

    fun isPersian(language: String): Boolean = language.equals("fa", ignoreCase = true)

    fun attach(context: Context, language: String): Context {
        val locale = if (isPersian(language)) Locale.forLanguageTag("fa") else Locale.ENGLISH
        val configuration = context.resources.configuration
        configuration.setLocale(locale)
        configuration.setLayoutDirection(if (isPersian(language)) android.view.View.LAYOUT_DIRECTION_RTL else android.view.View.LAYOUT_DIRECTION_LTR)
        return context.createConfigurationContext(configuration)
    }
}
