package com.example.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color

var isDarkThemeLocal by mutableStateOf(false)

val BluePrimary: Color
    get() = if (isDarkThemeLocal) Color(0xFF9ECAFF) else Color(0xFF0061A4)

val BlueOnPrimary: Color
    get() = if (isDarkThemeLocal) Color(0xFF003258) else Color(0xFFFFFFFF)

val BluePrimaryContainer: Color
    get() = if (isDarkThemeLocal) Color(0xFF00497D) else Color(0xFFD1E4FF)

val BlueOnPrimaryContainer: Color
    get() = if (isDarkThemeLocal) Color(0xFFD1E4FF) else Color(0xFF001D36)

val AlertBg: Color
    get() = if (isDarkThemeLocal) Color(0xFF380E3F) else Color(0xFFFAD8FD)

val AlertText: Color
    get() = if (isDarkThemeLocal) Color(0xFFF7D2FF) else Color(0xFF2B1230)

val DangerRed: Color
    get() = if (isDarkThemeLocal) Color(0xFFFFB4AB) else Color(0xFFBA1A1A)

val BackgroundLight: Color
    get() = if (isDarkThemeLocal) Color(0xFF0F172A) else Color(0xFFFDFBFF)

val BorderLight: Color
    get() = if (isDarkThemeLocal) Color(0xFF334155) else Color(0xFFE0E2EC)

val CardLight: Color
    get() = if (isDarkThemeLocal) Color(0xFF1E293B) else Color(0xFFFFFFFF)

val TextDark: Color
    get() = if (isDarkThemeLocal) Color(0xFFF1F5F9) else Color(0xFF191C1E)

val TextGray: Color
    get() = if (isDarkThemeLocal) Color(0xFF94A3B8) else Color(0xFF74777F)

val SurfaceVariant: Color
    get() = if (isDarkThemeLocal) Color(0xFF1E293B) else Color(0xFFF0F1F5)

val QuickButtonBg: Color
    get() = if (isDarkThemeLocal) Color(0xFF334155) else Color(0xFFF7F9FB)
