package fm.mrc.expensetracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CustomizationTest {
    @Test
    fun everyChoiceSurvivesSavingAndLoading() {
        var layout = LayoutConfig(
            NavStyle.RAIL, StartScreen.INSIGHTS, SpacingDensity.SPACIOUS, rows = RowStyle.DETAILED
        ).move(HomeSection.SUMMARY, -1).move(HomeSection.FILTERS, -1)
        layout = layout.update(SectionConfig(HomeSection.SEARCH, visible = false, variant = 1))
        val theme = ThemeConfig(AppearanceMode.DARK, true, ThemePreset.OCEAN, 8f)
            .with(
                StyledComponent.FAB,
                ComponentStyle(
                    BackgroundStyle.IMAGE, BackgroundPattern.PHOTO, 0xFF123456, 0.5f, 2.5f, "FAB-1.jpg"
                )
            )
            .with(StyledComponent.ROWS, ComponentStyle(border = 0f))
        val saved = Customization(theme, layout)

        assertEquals(saved, customizationFromJson(saved.toJson()))
        assertEquals(Customization(), customizationFromJson(Customization().toJson()))
    }

    @Test
    fun damagedSettingsFallBackToDefaults() {
        listOf(null, "", "not json", "[]", """{"theme":5,"layout":{"sections":"x"}}""").forEach {
            assertEquals(Customization(), customizationFromJson(it))
        }
        val odd = customizationFromJson(
            """{"theme":{"preset":"NEON","corner":900,"components":{"FAB":{"opacity":-4,
            "image":"../../databases/x.jpg"}}},"layout":{"sections":[{"id":"FILTERS","variant":99},
            {"id":"MONTH","visible":false},{"id":"MONTH"},{"id":"GONE"}]}}"""
        )
        assertEquals(ThemePreset.EMERALD, odd.theme.preset)
        assertEquals(28f, odd.theme.corner)
        assertEquals(0.2f, odd.theme.style(StyledComponent.FAB).opacity)
        assertNull(odd.theme.style(StyledComponent.FAB).image)
        // Every section once, those above History first.
        assertEquals(HomeSection.values().size, odd.layout.sections.map { it.section }.toSet().size)
        assertEquals(HomeSection.MONTH, odd.layout.sections.first().section)
        assertEquals(false, odd.layout.section(HomeSection.MONTH).visible)
        assertEquals(
            listOf(HomeSection.FILTERS, HomeSection.SEARCH),
            odd.layout.sections.filter { it.section.inHistory }.map { it.section }
        )
        assertEquals(1, odd.layout.section(HomeSection.FILTERS).variant)
    }

    @Test
    fun sectionsCannotCrossTheHistoryHeading() {
        val layout = LayoutConfig()
        assertEquals(layout, layout.move(HomeSection.OVER_BUDGET, 1))
        assertEquals(layout, layout.move(HomeSection.SEARCH, -1))
        assertEquals(layout, layout.move(HomeSection.REMINDER, -1))
        assertEquals(layout, layout.move(HomeSection.FILTERS, 1))
    }

    @Test
    fun resettingAComponentRemovesItsOverride() {
        val theme = ThemeConfig().with(StyledComponent.CHARTS, ComponentStyle(opacity = 0.4f))
        assertEquals(ThemeConfig(), theme.with(StyledComponent.CHARTS, ComponentStyle()))
    }

    @Test
    fun onlyFullHexColoursAreAccepted() {
        assertEquals(0xFF1565C0, parseHexColor("#1565c0"))
        listOf("1565C0", "#15", "#GGGGGG", "red", "#801565C0").forEach { assertNull(parseHexColor(it)) }
        assertEquals("#1565C0", hexColor(0xFF1565C0))
    }
}
