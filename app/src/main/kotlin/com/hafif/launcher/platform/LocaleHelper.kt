package com.hafif.launcher.platform

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.text.NumberFormat
import java.util.Locale

object LocaleHelper {
    val SUPPORTED_TAGS = setOf("", "en", "tr")

    fun normalizeTag(tag: String): String = when (tag) {
        "en", "tr" -> tag
        else -> ""
    }

    /**
     * Wraps base context for API 29-32 using the cached locale tag before Rust state finishes loading.
     * On API 33+, the framework LocaleManager manages per-app locale automatically.
     */
    fun wrapBaseContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = runCatching { UiPreferences(base).appLocaleCache }.getOrDefault("")
        if (tag.isEmpty()) return base
        val locale = Locale.forLanguageTag(tag)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    /**
     * Applies per-app locale tag ("", "en", "tr") without androidx.appcompat.
     * Returns true when an API 29-32 caller should recreate the Activity.
     */
    fun applyLocale(context: Context, rawTag: String): Boolean {
        val tag = normalizeTag(rawTag)
        UiPreferences(context).appLocaleCache = tag
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = context.getSystemService(LocaleManager::class.java)
            lm?.applicationLocales = if (tag.isEmpty()) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(tag)
            }
            false
        } else {
            (context as? Activity)?.recreate()
            true
        }
    }

    fun activeLocale(context: Context): Locale {
        val tag = runCatching { UiPreferences(context).appLocaleCache }.getOrDefault("")
        if (tag.isNotEmpty()) return Locale.forLanguageTag(tag)
        return context.resources.configuration.locales.takeIf { !it.isEmpty }?.get(0)
            ?: Locale.getDefault()
    }

    fun formatPercent(percent: Int, locale: Locale): String {
        val safe = percent.coerceIn(0, 100)
        return NumberFormat.getPercentInstance(locale).apply {
            maximumFractionDigits = 0
        }.format(safe / 100.0)
    }
}
