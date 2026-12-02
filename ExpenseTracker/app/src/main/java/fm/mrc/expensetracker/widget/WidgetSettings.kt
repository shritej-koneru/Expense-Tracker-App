package fm.mrc.expensetracker.widget

import android.content.Context

/** What the widgets may show. Stored apart from the app's other settings. */
class WidgetSettings(context: Context) {
    private val prefs = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

    /** [FOLLOW_APP], or a Space id, or 0 for All Spaces. */
    var space: Long
        get() = prefs.getLong("space", FOLLOW_APP)
        set(v) = prefs.edit().putLong("space", v).apply()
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
    }
}
