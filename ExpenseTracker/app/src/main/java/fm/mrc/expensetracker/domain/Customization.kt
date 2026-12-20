package fm.mrc.expensetracker.domain

import org.json.JSONArray
import org.json.JSONObject

/** The user's theme and layout choices. The defaults look exactly like the app without them. */
data class Customization(
    val theme: ThemeConfig = ThemeConfig(),
    val layout: LayoutConfig = LayoutConfig()
)

enum class AppearanceMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class ThemePreset(val label: String, val seed: Long) {
    EMERALD("Emerald", 0xFF0B6E4F),
    OCEAN("Ocean", 0xFF1565C0),
    INDIGO("Indigo", 0xFF4527A0),
    TERRACOTTA("Terracotta", 0xFFBF360C),
    SLATE("Slate", 0xFF2E3B4E),
    ROSEWOOD("Rosewood", 0xFF880E4F),
    AURORA("Aurora", 0xFF5B4BDB),
    SUNSET("Sunset", 0xFFC2410C),
    LAGOON("Lagoon", 0xFF006978),
    BERRY("Berry", 0xFFB0237A),
    GOLD("Gold", 0xFF8A5A00),
    NEO("Neo", 0xFF171E19)
}

/** What sits behind the whole app. The gradients run from the theme colour to the gradient colour. */
enum class AppBackground(val label: String) {
    PLAIN("Plain"), SOFT("Soft"), VIBRANT("Vibrant")
}

enum class GradientDirection(val label: String) {
    DIAGONAL("Diagonal"), VERTICAL("Vertical"), HORIZONTAL("Horizontal"), RADIAL("Radial")
}

enum class StyledComponent(val label: String) {
    SUMMARY("Summary cards"),
    ROWS("Transaction rows"),
    TOP_BAR("Top bar"),
    NAV_BAR("Navigation bar"),
    FAB("Add button"),
    CHARTS("Charts")
}

enum class BackgroundStyle(val label: String) {
    SOLID("Solid"), GRADIENT("Gradient"), GLASS("Glass"), IMAGE("Image / Pattern")
}

enum class BackgroundPattern(val label: String) {
    NONE("None"), GRID("Grid"), WAVES("Waves"), MESH("Soft mesh"), PHOTO("Custom image")
}

data class ComponentStyle(
    val background: BackgroundStyle = BackgroundStyle.SOLID,
    val pattern: BackgroundPattern = BackgroundPattern.NONE,
    /** ARGB, or null to follow the theme. */
    val accent: Long? = null,
    val opacity: Float = 1f,
    /** In dp, or null to keep the component's own border. */
    val border: Float? = null,
    /** File name of the picked image inside the app's backgrounds folder. */
    val image: String? = null,
    /** Where a gradient ends, ARGB, or null to use the theme's gradient colour. */
    val accent2: Long? = null,
    val direction: GradientDirection = GradientDirection.DIAGONAL,
    /** How far a gradient moves away from the plain fill. */
    val strength: Float = DEFAULT_STRENGTH
)

const val DEFAULT_CORNER = 18f
val CORNER_RANGE = 4f..28f
val OPACITY_RANGE = 0.2f..1f
val BORDER_RANGE = 0f..3f
const val DEFAULT_STRENGTH = 0.3f
val STRENGTH_RANGE = 0.1f..0.8f
val TEXT_RANGE = 0.85f..1.3f

data class ThemeConfig(
    val mode: AppearanceMode = AppearanceMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val preset: ThemePreset = ThemePreset.EMERALD,
    /** Roundness of cards, in dp. */
    val corner: Float = DEFAULT_CORNER,
    val appBackground: AppBackground = AppBackground.PLAIN,
    /** ARGB the gradients end in, or null to use the theme's third colour. */
    val gradientEnd: Long? = null,
    /** True black surfaces in dark mode. */
    val amoled: Boolean = false,
    /** Multiplies the size of all text. */
    val textScale: Float = 1f,
    val components: Map<StyledComponent, ComponentStyle> = emptyMap()
) {
    fun style(component: StyledComponent) = components[component] ?: ComponentStyle()

    fun with(component: StyledComponent, style: ComponentStyle) = copy(
        components = if (style == ComponentStyle()) components - component
        else components + (component to style)
    )
}

/** Neo-Brutalism: its own colours, black edges and hard shadows. Wallpaper colours turn it off. */
val ThemeConfig.brutal: Boolean get() = preset == ThemePreset.NEO && !dynamicColor

enum class NavStyle(val label: String) { BOTTOM("Bottom bar"), PILL("Floating pill"), RAIL("Side rail") }

enum class StartScreen(val label: String) {
    HOME("Home"), CHAT("Chat"), INSIGHTS("Insights"), BUDGETS("Budgets"), TOOLS("Tools")
}

/** [gap] is the space between cards and [pad] the padding inside them, in dp. */
enum class SpacingDensity(val label: String, val gap: Int, val pad: Int) {
    COMPACT("Compact", 6, 12), BALANCED("Balanced", 10, 18), SPACIOUS("Spacious", 16, 22)
}

/**
 * Home sections that can be moved, hidden or restyled. Total balance always comes first and the
 * History heading always sits between the two groups, so neither is listed.
 */
enum class HomeSection(val label: String, val inHistory: Boolean, val variants: List<String>) {
    REMINDER("Reminders", false, listOf("Card", "Compact strip")),
    MONTH("Month selector", false, listOf("Bar", "Header")),
    SUMMARY("This month", false, listOf("Full", "Compact", "Split")),
    OVER_BUDGET("Over-budget alert", false, listOf("Card", "Compact line")),
    SEARCH("Search", true, listOf("Full width", "Icon only")),
    FILTERS("Type filters", true, listOf("Chips", "Segmented"))
}

data class SectionConfig(val section: HomeSection, val visible: Boolean = true, val variant: Int = 0)

enum class RowStyle(val label: String) { STANDARD("Standard"), COMPACT("Compact"), DETAILED("Detailed") }

data class LayoutConfig(
    val nav: NavStyle = NavStyle.BOTTOM,
    val start: StartScreen = StartScreen.HOME,
    val density: SpacingDensity = SpacingDensity.BALANCED,
    val sections: List<SectionConfig> = HomeSection.values().map { SectionConfig(it) },
    /** The transaction list is always shown, last; only its look can change. */
    val rows: RowStyle = RowStyle.STANDARD
) {
    fun section(section: HomeSection) = sections.first { it.section == section }

    fun update(changed: SectionConfig) =
        copy(sections = sections.map { if (it.section == changed.section) changed else it })

    /** Moves a section one place up or down within its own group. */
    fun move(section: HomeSection, by: Int): LayoutConfig {
        val from = sections.indexOfFirst { it.section == section }
        val to = from + by
        if (from < 0 || to !in sections.indices) return this
        if (sections[to].section.inHistory != section.inHistory) return this
        return copy(sections = sections.toMutableList().apply { add(to, removeAt(from)) })
    }
}

/** Each section exactly once, with the sections above History first. */
private fun tidy(sections: List<SectionConfig>): List<SectionConfig> {
    val known = sections.distinctBy { it.section }
    val missing = HomeSection.values().filter { s -> known.none { it.section == s } }
    return (known + missing.map { SectionConfig(it) }).sortedBy { it.section.inHistory }
}

fun Customization.toJson(): String = JSONObject()
    .put(
        "theme",
        JSONObject()
            .put("mode", theme.mode.name)
            .put("dynamicColor", theme.dynamicColor)
            .put("preset", theme.preset.name)
            .put("corner", theme.corner.toDouble())
            .put("appBackground", theme.appBackground.name)
            .put("gradientEnd", theme.gradientEnd)
            .put("amoled", theme.amoled)
            .put("textScale", theme.textScale.toDouble())
            .put(
                "components",
                JSONObject().also { all ->
                    theme.components.forEach { (component, s) ->
                        all.put(
                            component.name,
                            JSONObject()
                                .put("background", s.background.name)
                                .put("pattern", s.pattern.name)
                                .put("accent", s.accent)
                                .put("opacity", s.opacity.toDouble())
                                .put("border", s.border?.toDouble())
                                .put("image", s.image)
                                .put("accent2", s.accent2)
                                .put("direction", s.direction.name)
                                .put("strength", s.strength.toDouble())
                        )
                    }
                }
            )
    )
    .put(
        "layout",
        JSONObject()
            .put("nav", layout.nav.name)
            .put("start", layout.start.name)
            .put("density", layout.density.name)
            .put("rows", layout.rows.name)
            .put(
                "sections",
                JSONArray().also { list ->
                    layout.sections.forEach {
                        list.put(
                            JSONObject().put("id", it.section.name)
                                .put("visible", it.visible).put("variant", it.variant)
                        )
                    }
                }
            )
    )
    .toString()

private inline fun <reified T : Enum<T>> JSONObject.choice(key: String): T? =
    enumValues<T>().firstOrNull { it.name == optString(key) }

private fun JSONObject.number(key: String, range: ClosedFloatingPointRange<Float>): Float? {
    val value = optDouble(key)
    return if (value.isNaN()) null else value.toFloat().coerceIn(range)
}

private val IMAGE_NAME = Regex("[A-Za-z0-9_-]+\\.jpg")

private fun readStyle(json: JSONObject) = ComponentStyle(
    background = json.choice<BackgroundStyle>("background") ?: BackgroundStyle.SOLID,
    pattern = json.choice<BackgroundPattern>("pattern") ?: BackgroundPattern.NONE,
    accent = if (json.has("accent")) json.optLong("accent") else null,
    opacity = json.number("opacity", OPACITY_RANGE) ?: 1f,
    border = json.number("border", BORDER_RANGE),
    // A plain file name only, so saved settings can never point outside the folder.
    image = json.optString("image").takeIf { IMAGE_NAME.matches(it) },
    accent2 = if (json.has("accent2")) json.optLong("accent2") else null,
    direction = json.choice<GradientDirection>("direction") ?: GradientDirection.DIAGONAL,
    strength = json.number("strength", STRENGTH_RANGE) ?: DEFAULT_STRENGTH
)

/** Never fails: anything missing or unreadable falls back to its default. */
fun customizationFromJson(text: String?): Customization {
    val root = runCatching { JSONObject(text.orEmpty()) }.getOrNull() ?: return Customization()
    val theme = root.optJSONObject("theme") ?: JSONObject()
    val layout = root.optJSONObject("layout") ?: JSONObject()
    val components = theme.optJSONObject("components") ?: JSONObject()
    val sections = layout.optJSONArray("sections") ?: JSONArray()
    return Customization(
        ThemeConfig(
            mode = theme.choice<AppearanceMode>("mode") ?: AppearanceMode.SYSTEM,
            dynamicColor = theme.optBoolean("dynamicColor", true),
            preset = theme.choice<ThemePreset>("preset") ?: ThemePreset.EMERALD,
            corner = theme.number("corner", CORNER_RANGE) ?: DEFAULT_CORNER,
            appBackground = theme.choice<AppBackground>("appBackground") ?: AppBackground.PLAIN,
            gradientEnd = if (theme.has("gradientEnd")) theme.optLong("gradientEnd") else null,
            amoled = theme.optBoolean("amoled", false),
            textScale = theme.number("textScale", TEXT_RANGE) ?: 1f,
            components = StyledComponent.values().mapNotNull { component ->
                components.optJSONObject(component.name)?.let { component to readStyle(it) }
            }.toMap()
        ),
        LayoutConfig(
            nav = layout.choice<NavStyle>("nav") ?: NavStyle.BOTTOM,
            start = layout.choice<StartScreen>("start") ?: StartScreen.HOME,
            density = layout.choice<SpacingDensity>("density") ?: SpacingDensity.BALANCED,
            rows = layout.choice<RowStyle>("rows") ?: RowStyle.STANDARD,
            sections = tidy(
                (0 until sections.length()).mapNotNull { index ->
                    val item = sections.optJSONObject(index) ?: return@mapNotNull null
                    val section = item.choice<HomeSection>("id") ?: return@mapNotNull null
                    SectionConfig(
                        section,
                        item.optBoolean("visible", true),
                        item.optInt("variant", 0).coerceIn(0, section.variants.lastIndex)
                    )
                }
            )
        )
    )
}

/** "#RRGGBB" to an opaque ARGB value, or null when it is not a colour. */
fun parseHexColor(text: String): Long? =
    if (Regex("#[0-9A-Fa-f]{6}").matches(text)) 0xFF000000L or text.substring(1).toLong(16) else null

fun hexColor(argb: Long): String = "#%06X".format(argb and 0xFFFFFF)
