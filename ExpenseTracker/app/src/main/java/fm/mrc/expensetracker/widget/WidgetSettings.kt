package fm.mrc.expensetracker.widget

import android.content.Context

/** What one widget can draw. Any placed widget can be switched to any of these. */
enum class WidgetKind(val title: String) {
    OVERVIEW("Overview"), COMPACT("Compact"), GRAPH("Spending graph"), ACTIONS("Quick actions")
}

/** What the widgets may show. Stored apart from the app's other settings. */
class WidgetSettings(context: Context) {
    private val prefs = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

    /** [FOLLOW_APP], or a Space id, or 0 for All Spaces. */
    var space: Long
        get() = prefs.getLong("space", FOLLOW_APP)
        set(v) = prefs.edit().putLong("space", v).apply()
    /** The content chosen for one placed widget, or null for the one it was added as. */
    fun kind(widget: Int): WidgetKind? =
        prefs.getString("kind_$widget", null)?.let { name -> WidgetKind.values().firstOrNull { it.name == name } }

    fun setKind(widget: Int, kind: WidgetKind) = prefs.edit().putString("kind_$widget", kind.name).apply()

    /** The Space chosen for one placed widget. Falls back to [space], the choice from before 2.6. */
    fun spaceFor(widget: Int): Long = prefs.getLong("space_$widget", space)

    fun setSpace(widget: Int, id: Long) = prefs.edit().putLong("space_$widget", id).apply()

    fun forget(widget: Int) = prefs.edit().remove("kind_$widget").remove("space_$widget").apply()

    var hideBalance: Boolean
        get() = prefs.getBoolean("hideBalance", false)
        set(v) = prefs.edit().putBoolean("hideBalance", v).apply()
    var hideFlows: Boolean
        get() = prefs.getBoolean("hideFlows", false)
        set(v) = prefs.edit().putBoolean("hideFlows", v).apply()
    var requireAuth: Boolean
        get() = prefs.getBoolean("requireAuth", false)
        set(v) = prefs.edit().putBoolean("requireAuth", v).apply()

    /** Epoch millis until which amounts are shown after the phone was unlocked from the widget. */
    var revealUntil: Long
        get() = prefs.getLong("revealUntil", 0)
        set(v) = prefs.edit().putLong("revealUntil", v).apply()

    /** True when amounts must be masked right now because the phone has not been unlocked. */
    fun locked(now: Long = System.currentTimeMillis()) = requireAuth && now >= revealUntil

    companion object {
        const val FOLLOW_APP = -1L
        const val REVEAL_MILLIS = 30_000L

        /**
         * The Space a widget shows: the one [chosen] for it, or the app's [selected] one when it
         * follows the app or the chosen Space has been deleted. 0 is All Spaces.
         */
        fun resolve(chosen: Long, selected: Long, known: List<Long>): Long =
            if (chosen == 0L || chosen in known) chosen else selected
    }
}
