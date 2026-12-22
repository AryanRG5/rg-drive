package com.drdisagree.teledrive.presentation.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import com.drdisagree.teledrive.domain.model.ThemeColor
import com.drdisagree.teledrive.domain.model.ThemeStyle
import com.materialkolor.rememberDynamicColorScheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TeleDriveTheme(
    darkTheme: Boolean = systemDarkTheme(),
    themeColor: ThemeColor? = null,
    themeStyle: ThemeStyle = ThemeStyle.VIBRANT,
    content: @Composable () -> Unit
) {
    // Teldra: sem escolha feita usa o azul do Teldra; as cores do sistema só com «Automático».
    val useSystem = themeColor == ThemeColor.AUTO
    val teldra = darkTheme && (themeColor == null || themeColor == ThemeColor.BLUE)
    val colorScheme = (if (useSystem) platformColorScheme(darkTheme) else null)
        ?: (if (teldra) TeldraDarkScheme else null)
        ?: (if (!darkTheme && (themeColor == null || themeColor == ThemeColor.BLUE)) RgDriveLightScheme else null)
        ?: rememberDynamicColorScheme(
            seedColor = (themeColor ?: ThemeColor.BLUE).seedColor,
            isDark = darkTheme,
            style = themeStyle.paletteStyle
        )

    PlatformThemeSideEffects(darkTheme)

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = TeleDriveTypography,
        shapes = TeleDriveShapes,
        content = content
    )
}

/** As cores do painel do PC (fundo #0D1117, azul #3B9EFF), iguais às do leitor de música. */
val TeldraDarkScheme = androidx.compose.material3.darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF3B9EFF),
    onPrimary = androidx.compose.ui.graphics.Color(0xFF04121F),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF1E3A8A),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFBFD7FF),
    secondary = androidx.compose.ui.graphics.Color(0xFF8BB8FF),
    onSecondary = androidx.compose.ui.graphics.Color(0xFF04121F),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF1E3A8A),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFBFD7FF),
    tertiary = androidx.compose.ui.graphics.Color(0xFF4ADE80),
    onTertiary = androidx.compose.ui.graphics.Color(0xFF052E16),
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFF14532D),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFFBBF7D0),
    error = androidx.compose.ui.graphics.Color(0xFFF87171),
    onError = androidx.compose.ui.graphics.Color(0xFF2A0707),
    errorContainer = androidx.compose.ui.graphics.Color(0xFF7F1D1D),
    onErrorContainer = androidx.compose.ui.graphics.Color(0xFFFECACA),
    background = androidx.compose.ui.graphics.Color(0xFF0D1117),
    onBackground = androidx.compose.ui.graphics.Color(0xFFE6EDF6),
    surface = androidx.compose.ui.graphics.Color(0xFF0D1117),
    onSurface = androidx.compose.ui.graphics.Color(0xFFE6EDF6),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF1C2532),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF8B9BB4),
    surfaceTint = androidx.compose.ui.graphics.Color(0xFF3B9EFF),
    inverseSurface = androidx.compose.ui.graphics.Color(0xFFE6EDF6),
    inverseOnSurface = androidx.compose.ui.graphics.Color(0xFF0D1117),
    inversePrimary = androidx.compose.ui.graphics.Color(0xFF2563EB),
    outline = androidx.compose.ui.graphics.Color(0xFF2A3441),
    outlineVariant = androidx.compose.ui.graphics.Color(0xFF1F2937),
    scrim = androidx.compose.ui.graphics.Color(0xFF000000),
    surfaceBright = androidx.compose.ui.graphics.Color(0xFF233042),
    surfaceDim = androidx.compose.ui.graphics.Color(0xFF0D1117),
    surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFF0A0E13),
    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFF11161D),
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFF141B24),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFF161B22),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFF1C2532),
)

/** RG Drive: safed background, neela accent — Drive jaisa saaf light style. */
val RgDriveLightScheme = androidx.compose.material3.lightColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF0B57D0),
    onPrimary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFFD3E3FD),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF041E49),
    secondary = androidx.compose.ui.graphics.Color(0xFF00639B),
    onSecondary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFFC2E7FF),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFF001D35),
    tertiary = androidx.compose.ui.graphics.Color(0xFF146C2E),
    onTertiary = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    tertiaryContainer = androidx.compose.ui.graphics.Color(0xFFC4EED0),
    onTertiaryContainer = androidx.compose.ui.graphics.Color(0xFF072711),
    background = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    onBackground = androidx.compose.ui.graphics.Color(0xFF1F1F1F),
    surface = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    onSurface = androidx.compose.ui.graphics.Color(0xFF1F1F1F),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFFF0F4F9),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF444746),
    surfaceTint = androidx.compose.ui.graphics.Color(0xFF0B57D0),
    outline = androidx.compose.ui.graphics.Color(0xFF747775),
    outlineVariant = androidx.compose.ui.graphics.Color(0xFFC4C7C5),
    surfaceContainerLowest = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    surfaceContainerLow = androidx.compose.ui.graphics.Color(0xFFF8FAFD),
    surfaceContainer = androidx.compose.ui.graphics.Color(0xFFF0F4F9),
    surfaceContainerHigh = androidx.compose.ui.graphics.Color(0xFFE9EEF6),
    surfaceContainerHighest = androidx.compose.ui.graphics.Color(0xFFDDE3EA),
)
