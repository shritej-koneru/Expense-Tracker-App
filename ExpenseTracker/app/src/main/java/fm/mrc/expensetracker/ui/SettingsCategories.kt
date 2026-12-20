package fm.mrc.expensetracker.ui

/** The settings categories, in the order they are listed on the Settings home. */
enum class SettingsPage(val title: String, val blurb: String) {
    APPEARANCE("Appearance", "Theme, colours, card corners, backgrounds and layout"),
    AI_PRIVACY("AI and privacy", "Processing mode, memory, auto-categorise, what AI sends"),
    AI_PROVIDERS("AI providers", "API keys and models for NVIDIA, Claude, OpenAI and more"),
    WIDGETS("Widgets", "Home screen widgets, hiding amounts, screen lock"),
    GENERAL("General", "Swipe actions and the app tutorial")
}

/** One searchable setting. [words] are extra terms a person might type to find it. */
class SettingEntry(val title: String, val page: SettingsPage, val words: String = "")

val SETTING_INDEX = listOf(
    SettingEntry("Theme and appearance", SettingsPage.APPEARANCE, "colour color preset wallpaper dark light theme"),
    SettingEntry("Card corners", SettingsPage.APPEARANCE, "round radius shape"),
    SettingEntry("Ready-made looks", SettingsPage.APPEARANCE, "themes prebuilt aurora sunset lagoon neon midnight glass paper neo brutalism"),
    SettingEntry("Gradient colours", SettingsPage.APPEARANCE, "gradient direction strength blend fade end colour"),
    SettingEntry("App background", SettingsPage.APPEARANCE, "gradient plain wallpaper backdrop"),
    SettingEntry("Pure black in dark mode", SettingsPage.APPEARANCE, "amoled oled black battery"),
    SettingEntry("Text size", SettingsPage.APPEARANCE, "font scale larger smaller bigger accessibility"),
    SettingEntry("Background and pattern", SettingsPage.APPEARANCE, "image picture opacity border style"),
    SettingEntry("App and component layout", SettingsPage.APPEARANCE, "home sections order show hide"),
    SettingEntry("Reset theme or layout", SettingsPage.APPEARANCE, "default restore"),
    SettingEntry("AI processing mode", SettingsPage.AI_PRIVACY, "local only hybrid cloud offline phone"),
    SettingEntry("Ask before sending to the cloud", SettingsPage.AI_PRIVACY, "confirm request"),
    SettingEntry("Memory", SettingsPage.AI_PRIVACY, "remember preferences assistant"),
    SettingEntry("Auto-categorise", SettingsPage.AI_PRIVACY, "category suggest note"),
    SettingEntry("What AI sends", SettingsPage.AI_PRIVACY, "privacy data disclosure share"),
    SettingEntry("API keys", SettingsPage.AI_PROVIDERS, "nvidia claude anthropic openai gemini google openrouter groq model key provider"),
    SettingEntry("Choose a model", SettingsPage.AI_PROVIDERS, "provider active"),
    SettingEntry("Hide balance", SettingsPage.WIDGETS, "mask widget amount"),
    SettingEntry("Hide income and spending", SettingsPage.WIDGETS, "mask widget amount flows"),
    SettingEntry("Ask for screen lock", SettingsPage.WIDGETS, "unlock pin fingerprint widget authenticate"),
    SettingEntry("Add a widget to the home screen", SettingsPage.WIDGETS, "pin overview compact actions"),
    SettingEntry("Edit your widgets", SettingsPage.WIDGETS, "space content type overview compact graph actions switch with the app all spaces"),
    SettingEntry("Swipe to copy or delete", SettingsPage.GENERAL, "gesture transactions micro actions"),
    SettingEntry("Revisit tutorial", SettingsPage.GENERAL, "walkthrough help permissions onboarding")
)

/**
 * Settings that match every word typed, in the title, the extra terms or the category name.
 * A blank query matches nothing; the home screen then lists the categories instead.
 */
fun searchSettings(query: String, index: List<SettingEntry> = SETTING_INDEX): List<SettingEntry> {
    val terms = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (terms.isEmpty()) return emptyList()
    return index.filter { e ->
        val haystack = "${e.title} ${e.words} ${e.page.title}".lowercase()
        terms.all { it in haystack }
    }
}
