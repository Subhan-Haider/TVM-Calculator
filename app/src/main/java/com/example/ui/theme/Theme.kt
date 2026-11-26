package apps.subhanh.com.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class AppThemeMode(val displayName: String) {
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED Black"),
    SYSTEM("Follow System")
}

@Immutable
data class TvmSemanticColors(
    val cashInflow: Color,
    val cashOutflow: Color,
    val calculatedSurface: Color,
    val calcButtonContainer: Color,
    val calcButtonContent: Color,
    val positiveReturn: Color,
    val positiveReturnContainer: Color,
    val onPositiveReturnContainer: Color,
    val examActionNavyContainer: Color,
    val examActionNavyContent: Color,
    val isAmoled: Boolean
)

val LocalTvmColors = staticCompositionLocalOf {
    TvmSemanticColors(
        cashInflow = CashInflowLight,
        cashOutflow = CashOutflowLight,
        calculatedSurface = CalculatedHighlightLight,
        calcButtonContainer = LightPrimary,
        calcButtonContent = LightOnPrimary,
        positiveReturn = PositiveReturnLight,
        positiveReturnContainer = PositiveReturnContainerLight,
        onPositiveReturnContainer = OnPositiveReturnContainerLight,
        examActionNavyContainer = ExamActionNavyLight,
        examActionNavyContent = Color.White,
        isAmoled = false
    )
}

private val LightColors = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainer = LightSurfaceContainer,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant
)

private val DarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainer = DarkSurfaceContainer,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant
)

private val AmoledColors = DarkColors.copy(
    background = AmoledBackground,
    surface = AmoledSurface,
    surfaceVariant = AmoledSurfaceVariant,
    surfaceContainer = AmoledSurfaceContainer,
    outline = AmoledOutline,
    outlineVariant = AmoledOutlineVariant
)

private val TvmShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun TvmProTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK, AppThemeMode.AMOLED -> true
    }
    val colorScheme = when (themeMode) {
        AppThemeMode.LIGHT -> LightColors
        AppThemeMode.DARK -> DarkColors
        AppThemeMode.AMOLED -> AmoledColors
        AppThemeMode.SYSTEM -> if (systemDark) AmoledColors else LightColors
    }
    val semanticColors = TvmSemanticColors(
        cashInflow = if (useDark) CashInflowDark else CashInflowLight,
        cashOutflow = if (useDark) CashOutflowDark else CashOutflowLight,
        calculatedSurface = if (useDark) CalculatedHighlightDark else CalculatedHighlightLight,
        calcButtonContainer = if (useDark) Color(0xFF115E59) else LightPrimary,
        calcButtonContent = if (useDark) Color(0xFFE6FFFA) else LightOnPrimary,
        positiveReturn = if (useDark) PositiveReturnDark else PositiveReturnLight,
        positiveReturnContainer = if (useDark) PositiveReturnContainerDark else PositiveReturnContainerLight,
        onPositiveReturnContainer = if (useDark) OnPositiveReturnContainerDark else OnPositiveReturnContainerLight,
        examActionNavyContainer = if (useDark) ExamActionNavyDark else ExamActionNavyLight,
        examActionNavyContent = Color.White,
        isAmoled = themeMode == AppThemeMode.AMOLED || (themeMode == AppThemeMode.SYSTEM && systemDark)
    )

    CompositionLocalProvider(LocalTvmColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TvmTypography,
            shapes = TvmShapes,
            content = content
        )
    }
}
