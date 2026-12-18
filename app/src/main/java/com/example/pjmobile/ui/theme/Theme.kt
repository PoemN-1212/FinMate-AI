package com.example.pjmobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val label: String) {
    SYSTEM("Hệ thống"),
    LIGHT("Sáng"),
    DARK("Tối");

    companion object {
        fun fromName(name: String?): AppThemeMode =
            entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

@Immutable
data class FinMateExtendedColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val aiAccent: Color,
    val aiAccentContainer: Color,
    val cardBorder: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val festiveRed: Color,
    val festiveRedContainer: Color,
    val festiveGold: Color,
    val festiveGoldContainer: Color,
    val isDark: Boolean,
    val isChristmasMode: Boolean,
)

private val LightExtendedColors = FinMateExtendedColors(
    income = IncomeLight,
    incomeContainer = IncomeContainerLight,
    expense = ExpenseLight,
    expenseContainer = ExpenseContainerLight,
    warning = WarningLight,
    warningContainer = WarningContainerLight,
    aiAccent = AiAccentLight,
    aiAccentContainer = AiAccentContainerLight,
    cardBorder = Slate200,
    heroStart = Emerald800,
    heroEnd = Emerald900,
    festiveRed = CranberryLight,
    festiveRedContainer = CranberryContainerLight,
    festiveGold = ChampagneGoldLight,
    festiveGoldContainer = ChampagneGoldContainerLight,
    isDark = false,
    isChristmasMode = false,
)

private val DarkExtendedColors = FinMateExtendedColors(
    income = IncomeDark,
    incomeContainer = IncomeContainerDark,
    expense = ExpenseDark,
    expenseContainer = ExpenseContainerDark,
    warning = WarningDark,
    warningContainer = WarningContainerDark,
    aiAccent = AiAccentDark,
    aiAccentContainer = AiAccentContainerDark,
    cardBorder = Color(0xFF1F2B42),
    heroStart = Color(0xFF0F4C4A),
    heroEnd = Color(0xFF0B2F3A),
    festiveRed = CranberryDark,
    festiveRedContainer = CranberryContainerDark,
    festiveGold = ChampagneGoldDark,
    festiveGoldContainer = ChampagneGoldContainerDark,
    isDark = true,
    isChristmasMode = false,
)

private val ChristmasLightExtendedColors = LightExtendedColors.copy(
    cardBorder = Color(0xFFD9E6E2),
    heroStart = FestiveHeroStartLight,
    heroEnd = FestiveHeroEndLight,
    isChristmasMode = true,
)

private val ChristmasDarkExtendedColors = DarkExtendedColors.copy(
    cardBorder = Color(0xFF1B333A),
    heroStart = FestiveHeroStartDark,
    heroEnd = FestiveHeroEndDark,
    isChristmasMode = true,
)

val LocalFinMateColors = staticCompositionLocalOf { LightExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = Emerald700,
    onPrimary = Color.White,
    primaryContainer = Emerald100,
    onPrimaryContainer = Emerald900,
    secondary = Slate700,
    onSecondary = Color.White,
    secondaryContainer = Slate200,
    onSecondaryContainer = Slate900,
    tertiary = AiAccentLight,
    onTertiary = Color.White,
    tertiaryContainer = AiAccentContainerLight,
    onTertiaryContainer = Color(0xFF075985),
    background = Slate50,
    onBackground = Slate900,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate600,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFBFD),
    surfaceContainer = Slate100,
    surfaceContainerHigh = Color(0xFFE9EEF4),
    outline = Slate300,
    outlineVariant = Slate200,
    error = ExpenseLight,
    onError = Color.White,
    errorContainer = ExpenseContainerLight,
    onErrorContainer = Color(0xFF7F1D1D),
)

private val ChristmasLightColorScheme = LightColorScheme.copy(
    primary = Pine700,
    primaryContainer = Pine100,
    onPrimaryContainer = Pine900,
    secondary = CranberryLight,
    secondaryContainer = CranberryContainerLight,
    onSecondaryContainer = Color(0xFF7F1D1D),
    background = SnowBackgroundLight,
    surfaceVariant = Color(0xFFEBF2F0),
    surfaceContainer = Color(0xFFEDF4F2),
    outlineVariant = Color(0xFFD9E6E2),
)

private val DarkColorScheme = darkColorScheme(
    primary = Emerald300,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Emerald900,
    onPrimaryContainer = Emerald100,
    secondary = Slate300,
    onSecondary = Slate900,
    secondaryContainer = Slate800,
    onSecondaryContainer = Slate100,
    tertiary = AiAccentDark,
    onTertiary = Color(0xFF082F49),
    tertiaryContainer = AiAccentContainerDark,
    onTertiaryContainer = AiAccentContainerLight,
    background = Slate950,
    onBackground = Slate100,
    surface = Color(0xFF111A2B),
    onSurface = Slate100,
    surfaceVariant = Slate800,
    onSurfaceVariant = Slate400,
    surfaceContainerLowest = Slate950,
    surfaceContainerLow = Color(0xFF111A2B),
    surfaceContainer = Color(0xFF162033),
    surfaceContainerHigh = Color(0xFF1D2940),
    outline = Slate700,
    outlineVariant = Color(0xFF1F2B42),
    error = ExpenseDark,
    onError = Color(0xFF450A0A),
    errorContainer = ExpenseContainerDark,
    onErrorContainer = Color(0xFFFECACA),
)

private val ChristmasDarkColorScheme = DarkColorScheme.copy(
    primary = Pine300,
    primaryContainer = Pine900,
    onPrimaryContainer = Pine100,
    secondary = CranberryDark,
    secondaryContainer = CranberryContainerDark,
    onSecondaryContainer = CranberryContainerLight,
    background = SnowBackgroundDark,
    surface = SnowSurfaceDark,
    surfaceVariant = Color(0xFF162B32),
    surfaceContainerLowest = SnowBackgroundDark,
    surfaceContainerLow = SnowSurfaceDark,
    surfaceContainer = Color(0xFF13252C),
    surfaceContainerHigh = Color(0xFF1A313A),
    outlineVariant = Color(0xFF1B333A),
)

object FinMateThemeDefaults {
    val colors: FinMateExtendedColors
        @Composable get() = LocalFinMateColors.current
}

@Composable
fun FinMateTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    christmasMode: Boolean = true,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val colorScheme = when {
        darkTheme && christmasMode -> ChristmasDarkColorScheme
        darkTheme -> DarkColorScheme
        christmasMode -> ChristmasLightColorScheme
        else -> LightColorScheme
    }
    val extendedColors = when {
        darkTheme && christmasMode -> ChristmasDarkExtendedColors
        darkTheme -> DarkExtendedColors
        christmasMode -> ChristmasLightExtendedColors
        else -> LightExtendedColors
    }

    CompositionLocalProvider(LocalFinMateColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
