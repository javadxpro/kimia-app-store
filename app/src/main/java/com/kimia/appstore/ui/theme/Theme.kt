package com.kimia.appstore.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.kimia.appstore.data.AccentColor
import com.kimia.appstore.data.ThemeMode
import com.kimia.appstore.util.LocaleManager

private val Purple = Color(0xFF6750A4)
private val Blue = Color(0xFF315C9B)
private val Teal = Color(0xFF00696D)
private val Orange = Color(0xFF8B4A00)
private val Pink = Color(0xFF8E4585)

@Composable
fun KimiaTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    accent: AccentColor = AccentColor.PURPLE,
    language: String = "en",
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val primary = when (accent) {
        AccentColor.PURPLE -> Purple
        AccentColor.BLUE -> Blue
        AccentColor.TEAL -> Teal
        AccentColor.ORANGE -> Orange
        AccentColor.PINK -> Pink
    }
    val colors = if (dark) darkColorScheme(primary = primary) else lightColorScheme(primary = primary)
    MaterialTheme(colorScheme = colors, typography = Typography()) {
        CompositionLocalProvider(
            LocalLayoutDirection provides if (LocaleManager.isPersian(language)) LayoutDirection.Rtl else LayoutDirection.Ltr,
            content = content,
        )
    }
}
