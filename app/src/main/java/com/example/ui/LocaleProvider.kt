package com.example.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.example.domain.AppLanguage
import java.util.Locale

fun AppLanguage.toJavaLocale(): Locale? = when (this) {
    AppLanguage.ZH_TW -> Locale("zh", "TW")
    AppLanguage.EN -> Locale.ENGLISH
    AppLanguage.ZH_CN -> Locale("zh", "CN")
    AppLanguage.JA -> Locale.JAPANESE
    AppLanguage.KO -> Locale.KOREAN
    AppLanguage.SYSTEM -> null
}

/**
 * Provides an instantly switchable localized Context & Configuration without restarting the Activity
 * or interrupting the CameraX viewfinder session.
 */
@Composable
fun LocalizedAppContainer(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current

    val (localizedContext, localizedConfig) = remember(language, baseContext, baseConfig) {
        val targetLocale = language.toJavaLocale()
        if (targetLocale == null) {
            baseContext to baseConfig
        } else {
            val newConfig = Configuration(baseConfig).apply {
                setLocale(targetLocale)
            }
            val wrappedContext: Context = baseContext.createConfigurationContext(newConfig)
            wrappedContext to newConfig
        }
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
        content = content
    )
}
