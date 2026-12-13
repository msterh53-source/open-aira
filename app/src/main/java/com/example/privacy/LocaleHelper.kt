package com.example.privacy

import android.content.Context
import android.content.res.Configuration
import com.example.data.model.AppLanguage
import java.util.Locale

object LocaleHelper {
    fun wrapContext(base: Context, language: AppLanguage): Context {
        val locale = Locale.forLanguageTag(language.tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return base.createConfigurationContext(config)
    }
}
