package com.naeemhashmi.pdfeditor.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight

// Brand palette: every text/background pair meets WCAG AA (4.5:1) contrast.
private val Light = lightColorScheme(
    primary = Color(0xFFB3261E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD6),
    onPrimaryContainer = Color(0xFF410002),
    secondary = Color(0xFF775652),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDAD6),
    onSecondaryContainer = Color(0xFF2C1512),
    tertiary = Color(0xFF6F5C2E),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFAE0A6),
    onTertiaryContainer = Color(0xFF241A00),
    background = Color(0xFFFFFBFF),
    onBackground = Color(0xFF201A19),
    surface = Color(0xFFFFFBFF),
    onSurface = Color(0xFF201A19),
    surfaceVariant = Color(0xFFF5DDDA),
    onSurfaceVariant = Color(0xFF534341),
    outline = Color(0xFF857371),
    surfaceContainerHigh = Color(0xFFF9EBE9),
    surfaceContainer = Color(0xFFFCF0EE),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB4AB),
    onPrimary = Color(0xFF690005),
    primaryContainer = Color(0xFF93000A),
    onPrimaryContainer = Color(0xFFFFDAD6),
    secondary = Color(0xFFE7BDB7),
    onSecondary = Color(0xFF442926),
    secondaryContainer = Color(0xFF5D3F3B),
    onSecondaryContainer = Color(0xFFFFDAD6),
    tertiary = Color(0xFFDDC48C),
    onTertiary = Color(0xFF3D2E04),
    tertiaryContainer = Color(0xFF554419),
    onTertiaryContainer = Color(0xFFFAE0A6),
    background = Color(0xFF050506),
    onBackground = Color(0xFFF7F8FC),
    surface = Color(0xFF050506),
    onSurface = Color(0xFFF7F8FC),
    surfaceVariant = Color(0xFF111318),
    onSurfaceVariant = Color(0xFFBDC2CE),
    outline = Color(0xFFA08C8A),
    surfaceContainerHigh = Color(0xFF201C1E),
    surfaceContainer = Color(0xFF141214),
)

private val AppTypography = Typography().let { t ->
    t.copy(
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Main buttons keep the brand red in both themes; white text on it passes AA (5.6:1 and 6.4:1). */
data class CtaColors(val container: Color, val content: Color)

/** Null with wallpaper colors, so buttons follow the wallpaper palette instead. */
val LocalCtaColors = staticCompositionLocalOf<CtaColors?> { null }

@Composable
fun PdfEditorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> Dark
        else -> Light
    }
    val dynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val cta = if (dynamic) null else CtaColors(if (darkTheme) Color(0xFFC62828) else Color(0xFFB3261E), Color.White)
    val menuOrigin = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    CompositionLocalProvider(LocalCtaColors provides cta,com.naeemhashmi.pdfeditor.ui.common.LocalMenuOrigin provides menuOrigin) {
        MaterialTheme(colorScheme = if (darkTheme) colors.copy(background = Color(0xFF050506),surface = Color(0xFF050506),surfaceContainerLowest = Color.Black,surfaceContainerLow = Color(0xFF0D0C0E),surfaceContainer = Color(0xFF141214),surfaceContainerHigh = Color(0xFF201C1E),surfaceContainerHighest = Color(0xFF20232A),surfaceVariant = Color(0xFF111318),primaryContainer = Color(0xFF20202B),secondaryContainer = Color(0xFF171B24),tertiaryContainer = Color(0xFF242116),onSurface = Color(0xFFF7F8FC),onBackground = Color(0xFFF7F8FC),onSurfaceVariant = Color(0xFFBDC2CE),onPrimaryContainer = Color(0xFFF7F8FC),onSecondaryContainer = Color(0xFFF7F8FC),onTertiaryContainer = Color(0xFFFFEDBA)) else colors, typography = AppTypography, content = content)
    }
}
