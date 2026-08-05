package com.example.ui.context

import androidx.compose.runtime.staticCompositionLocalOf

data class I18nContext(
    val locale: String,
    val t: (String) -> String,
    val setLocale: (String) -> Unit
)

val LocalI18n = staticCompositionLocalOf<I18nContext> {
    error("No I18nContext provided")
}
