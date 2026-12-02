package fm.mrc.expensetracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeLooksTest {
    @Test
    fun looksAreDistinctAndHaveGradientAndSolidChoices() {
        assertEquals(THEME_LOOKS.size, THEME_LOOKS.map { it.name }.toSet().size)
        assertTrue(THEME_LOOKS.count { it.gradient } >= 4)
        assertTrue(THEME_LOOKS.count { !it.gradient } >= 3)
    }

    @Test
    fun applyingALookKeepsYourLightOrDarkChoiceUnlessItNeedsDark() {
        val light = ThemeConfig(mode = AppearanceMode.LIGHT)
        val aurora = THEME_LOOKS.first { it.name == "Aurora" }
        assertEquals(AppearanceMode.LIGHT, aurora.applyTo(light).mode)
        assertTrue(aurora.matches(aurora.applyTo(light)))
        val neon = THEME_LOOKS.first { it.name == "Neon Night" }
        assertEquals(AppearanceMode.DARK, neon.applyTo(light).mode)
    }

    @Test
    fun gradientLooksReallyUseGradients() {
        THEME_LOOKS.filter { it.gradient }.forEach { look ->
            assertTrue(look.name, look.theme.gradientEnd != null)
            assertTrue(look.name, look.theme.components.values.any { it.background == BackgroundStyle.GRADIENT })
        }
    }

    @Test
    fun newOptionsSurviveSaveAndLoad() {
        val theme = ThemeConfig(
            appBackground = AppBackground.VIBRANT, gradientEnd = 0xFFFF4081, amoled = true, textScale = 1.15f
        ).with(
            StyledComponent.SUMMARY,
            ComponentStyle(
                background = BackgroundStyle.GRADIENT, accent2 = 0xFF00B8D4,
                direction = GradientDirection.RADIAL, strength = 0.6f
            )
        )
        val loaded = customizationFromJson(Customization(theme = theme).toJson()).theme
        assertEquals(theme, loaded)
    }

    @Test
    fun oldSavedSettingsLoadWithPlainDefaults() {
        val loaded = customizationFromJson("""{"theme":{"preset":"OCEAN","dynamicColor":false}}""").theme
        assertEquals(AppBackground.PLAIN, loaded.appBackground)
        assertFalse(loaded.amoled)
        assertEquals(1f, loaded.textScale, 0f)
        assertEquals(ThemePreset.OCEAN, loaded.preset)
    }

    @Test
    fun outOfRangeValuesAreClamped() {
        val loaded = customizationFromJson("""{"theme":{"textScale":9.0,"components":{"SUMMARY":{"strength":5.0}}}}""").theme
        assertEquals(TEXT_RANGE.endInclusive, loaded.textScale, 0f)
        assertEquals(STRENGTH_RANGE.endInclusive, loaded.style(StyledComponent.SUMMARY).strength, 0f)
    }
}
