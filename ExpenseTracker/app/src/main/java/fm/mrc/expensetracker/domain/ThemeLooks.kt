package fm.mrc.expensetracker.domain

/**
 * A ready-made theme. [mode] is set only for looks that need dark mode; others keep the
 * light, dark or system choice the user already made.
 */
class ThemeLook(
    val name: String,
    val blurb: String,
    val gradient: Boolean,
    val mode: AppearanceMode?,
    val theme: ThemeConfig
) {
    /** What applying this look gives, keeping the person's own light/dark choice when it has none. */
    fun applyTo(current: ThemeConfig): ThemeConfig = theme.copy(mode = mode ?: current.mode)

    fun matches(current: ThemeConfig) = current == applyTo(current)
}

private fun glow(strength: Float, direction: GradientDirection = GradientDirection.DIAGONAL) =
    ComponentStyle(background = BackgroundStyle.GRADIENT, strength = strength, direction = direction)

/** Gradient summary cards and add button, the parts that carry the most colour. */
private fun gradientParts() = mapOf(
    StyledComponent.SUMMARY to glow(0.55f),
    StyledComponent.FAB to glow(0.6f)
)

private fun glass() = mapOf(
    StyledComponent.SUMMARY to ComponentStyle(background = BackgroundStyle.GLASS),
    StyledComponent.ROWS to ComponentStyle(background = BackgroundStyle.GLASS),
    StyledComponent.CHARTS to ComponentStyle(background = BackgroundStyle.GLASS)
)

val THEME_LOOKS: List<ThemeLook> = listOf(
    ThemeLook("Emerald", "The original green look", false, null, ThemeConfig(dynamicColor = false)),
    ThemeLook(
        "Aurora", "Violet fading into cyan", true, null,
        ThemeConfig(
            dynamicColor = false, preset = ThemePreset.AURORA, corner = 24f,
            appBackground = AppBackground.SOFT, gradientEnd = 0xFF00B8D4, components = gradientParts()
        )
    ),
    ThemeLook(
        "Sunset", "Warm orange into pink", true, null,
        ThemeConfig(
            dynamicColor = false, preset = ThemePreset.SUNSET, corner = 24f,
            appBackground = AppBackground.SOFT, gradientEnd = 0xFFE91E63, components = gradientParts()
        )
    ),
    ThemeLook(
        "Lagoon", "Deep teal into fresh green", true, null,
        ThemeConfig(
            dynamicColor = false, preset = ThemePreset.LAGOON, corner = 24f,
            appBackground = AppBackground.SOFT, gradientEnd = 0xFF43A047, components = gradientParts()
        )
    ),
    ThemeLook(
        "Berry Blush", "Berry into soft peach", true, null,
        ThemeConfig(
            dynamicColor = false, preset = ThemePreset.BERRY, corner = 26f,
            appBackground = AppBackground.SOFT, gradientEnd = 0xFFFF8A65, components = gradientParts()
        )
    ),
    ThemeLook(
        "Neon Night", "Black with a violet and pink glow", true, AppearanceMode.DARK,
        ThemeConfig(
            mode = AppearanceMode.DARK, dynamicColor = false, preset = ThemePreset.AURORA, corner = 24f,
            amoled = true, appBackground = AppBackground.VIBRANT, gradientEnd = 0xFFFF4081,
            components = gradientParts()
        )
    ),
    ThemeLook(
        "Midnight Gold", "Pure black with warm gold", false, AppearanceMode.DARK,
        ThemeConfig(
            mode = AppearanceMode.DARK, dynamicColor = false, preset = ThemePreset.GOLD, amoled = true
        )
    ),
    ThemeLook(
        "Ocean Glass", "Frosted glass on blue", false, null,
        ThemeConfig(
            dynamicColor = false, preset = ThemePreset.OCEAN, corner = 26f,
            appBackground = AppBackground.SOFT, components = glass()
        )
    ),
    ThemeLook(
        "Paper", "Quiet, flat and sharp", false, null,
        ThemeConfig(dynamicColor = false, preset = ThemePreset.SLATE, corner = 10f)
    ),
    ThemeLook(
        "Neo Brutalism", "Yellow, black edges and hard shadows", false, AppearanceMode.LIGHT,
        ThemeConfig(mode = AppearanceMode.LIGHT, dynamicColor = false, preset = ThemePreset.NEO, corner = 8f)
    )
)
