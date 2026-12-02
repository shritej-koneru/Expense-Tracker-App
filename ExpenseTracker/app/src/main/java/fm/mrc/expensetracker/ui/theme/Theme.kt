package fm.mrc.expensetracker.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import fm.mrc.expensetracker.domain.AppBackground
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import fm.mrc.expensetracker.domain.AppearanceMode
import fm.mrc.expensetracker.domain.ThemeConfig
import fm.mrc.expensetracker.domain.ThemePreset

private val DarkColorScheme = darkColorScheme(
    primary = Emerald80,
    onPrimary = Color(0xFF003826),
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldContainerLight,
    secondary = Slate80,
    onSecondary = Color(0xFF1D352E),
    secondaryContainer = SlateContainerDark,
    onSecondaryContainer = SlateContainerLight,
    tertiary = Amber80,
    onTertiary = Color(0xFF492900),
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = AmberContainerLight,
    background = SurfaceDark,
    surface = SurfaceDark,
    surfaceVariant = SurfaceContainerDark,
    surfaceContainerLow = Color(0xFF151C19),
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = Color(0xFF212B26)
)

private val LightColorScheme = lightColorScheme(
    primary = Emerald40,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = Color(0xFF002115),
    secondary = Slate40,
    onSecondary = Color.White,
    secondaryContainer = SlateContainerLight,
    onSecondaryContainer = Color(0xFF072019),
    tertiary = Amber40,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = Color(0xFF2C1600),
    background = SurfaceLight,
    surface = SurfaceLight,
    surfaceVariant = SurfaceContainerLight,
    surfaceContainerLow = Color(0xFFF1F6F3),
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = Color(0xFFE5ECE8)
)

/** Emerald keeps its hand-picked colours. The other presets are mixed from their one colour. */
fun presetColors(preset: ThemePreset, dark: Boolean): ColorScheme {
    val base = if (dark) DarkColorScheme else LightColorScheme
    if (preset == ThemePreset.EMERALD) return base
    val seed = Color(preset.seed)
    val muted = lerp(seed, Color(0xFF666666), 0.55f)
    fun paper(amount: Float) =
        lerp(if (dark) Color(0xFF111111) else Color(0xFFFBFBFB), seed, amount)
    return if (dark) {
        base.copy(
            primary = lerp(seed, Color.White, 0.6f),
            onPrimary = lerp(seed, Color.Black, 0.65f),
            primaryContainer = lerp(seed, Color.Black, 0.45f),
            onPrimaryContainer = lerp(seed, Color.White, 0.86f),
            inversePrimary = seed,
            surfaceTint = lerp(seed, Color.White, 0.6f),
            secondary = lerp(muted, Color.White, 0.55f),
            onSecondary = lerp(muted, Color.Black, 0.65f),
            secondaryContainer = lerp(muted, Color.Black, 0.45f),
            onSecondaryContainer = lerp(muted, Color.White, 0.86f),
            background = paper(0.04f),
            surface = paper(0.04f),
            surfaceVariant = paper(0.12f),
            surfaceContainerLow = paper(0.08f),
            surfaceContainer = paper(0.12f),
            surfaceContainerHigh = paper(0.18f)
        )
    } else {
        base.copy(
            primary = seed,
            onPrimary = Color.White,
            primaryContainer = lerp(Color.White, seed, 0.17f),
            onPrimaryContainer = lerp(seed, Color.Black, 0.6f),
            inversePrimary = lerp(seed, Color.White, 0.6f),
            surfaceTint = seed,
            secondary = muted,
            onSecondary = Color.White,
            secondaryContainer = lerp(Color.White, muted, 0.2f),
            onSecondaryContainer = lerp(muted, Color.Black, 0.65f),
            background = paper(0.015f),
            surface = paper(0.015f),
            surfaceVariant = paper(0.065f),
            surfaceContainerLow = paper(0.04f),
            surfaceContainer = paper(0.065f),
            surfaceContainerHigh = paper(0.1f)
        )
    }
}

@Composable
fun isDarkTheme(mode: AppearanceMode): Boolean = when (mode) {
    AppearanceMode.SYSTEM -> isSystemInDarkTheme()
    AppearanceMode.LIGHT -> false
    AppearanceMode.DARK -> true
}

/** True black surfaces for dark mode, which save power on OLED screens. */
fun amoledColors(scheme: ColorScheme) = scheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF141414),
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF1A1A1A)
)

/** The colours behind the whole app, top to bottom: the theme colour, then the gradient colour. */
fun backdropColors(scheme: ColorScheme, config: ThemeConfig): List<Color>? {
    val (a, b) = when (config.appBackground) {
        AppBackground.PLAIN -> return null
        AppBackground.SOFT -> 0.12f to 0.10f
        AppBackground.VIBRANT -> 0.32f to 0.28f
    }
    val end = config.gradientEnd?.let { Color(it) } ?: scheme.tertiary
    return listOf(lerp(scheme.background, scheme.primary, a), lerp(scheme.background, end, b))
}

/**
 * [behindEverything] lets the main screen show a gradient behind its content. Other screens, such
 * as the quick entry window, keep a plain background.
 */
@Composable
fun ExpenseTrackerTheme(
    config: ThemeConfig = ThemeConfig(),
    behindEverything: Boolean = false,
    content: @Composable () -> Unit
) {
    val dark = isDarkTheme(config.mode)
    // Wallpaper colours are off unless chosen, and need Android 12 or newer.
    var colorScheme = if (config.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        presetColors(config.preset, dark)
    }
    if (dark && config.amoled) colorScheme = amoledColors(colorScheme)
    val colors = if (behindEverything) backdropColors(colorScheme, config) else null
    if (colors != null) colorScheme = colorScheme.copy(background = Color.Transparent, surface = Color.Transparent)

    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * config.textScale)
    ) {
        MaterialTheme(colorScheme = colorScheme, typography = Typography) {
            if (colors == null) content()
            else Box(
                Modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(colors)) }
            ) { content() }
        }
    }
}
