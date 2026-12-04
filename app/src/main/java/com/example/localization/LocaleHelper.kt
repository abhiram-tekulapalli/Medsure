package com.example.localization

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.domain.model.AppLanguage
import java.util.Locale

object LocaleHelper {

    fun localeFor(language: AppLanguage): Locale = when (language) {
        AppLanguage.ENGLISH -> Locale.ENGLISH
        AppLanguage.HINDI -> Locale.forLanguageTag("hi")
        AppLanguage.TELUGU -> Locale.forLanguageTag("te")
    }

    fun localizedContext(base: Context, language: AppLanguage): Context {
        val locale = localeFor(language)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }

val LocalLocalizedResources = staticCompositionLocalOf<Resources> {
    error("LocalLocalizedResources not provided")
}

@Composable
@ReadOnlyComposable
fun tr(@StringRes id: Int): String = LocalLocalizedResources.current.getString(id)

@Composable
@ReadOnlyComposable
fun tr(@StringRes id: Int, vararg formatArgs: Any): String =
    LocalLocalizedResources.current.getString(id, *formatArgs)

@Composable
@ReadOnlyComposable
fun trPlural(@PluralsRes id: Int, quantity: Int, vararg formatArgs: Any): String =
    LocalLocalizedResources.current.getQuantityString(id, quantity, *formatArgs)
