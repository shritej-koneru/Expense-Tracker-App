package fm.mrc.expensetracker

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import fm.mrc.expensetracker.domain.isNewer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

const val GITHUB_USER = "shritej-koneru"
const val GITHUB_PROFILE = "https://github.com/$GITHUB_USER"
private const val REPO = "$GITHUB_USER/Expense-Tracker-App"

sealed interface UpdateState {
    object Checking : UpdateState
    object UpToDate : UpdateState
    object Failed : UpdateState
    class Available(val version: String, val page: String) : UpdateState
}

/** Looks for a newer release on GitHub. Nothing about the user or their money is sent. */
object Updates {
    var state by mutableStateOf<UpdateState>(UpdateState.Checking)
        private set

    fun installed(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName

    suspend fun check(context: Context) {
        state = UpdateState.Checking
        val installed = installed(context)
        state = withContext(Dispatchers.IO) {
            try {
                val connection = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 8_000
                    connection.readTimeout = 8_000
                    connection.setRequestProperty("Accept", "application/vnd.github+json")
                    connection.setRequestProperty("User-Agent", "ExpenseTracker")
                    val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                    val tag = release.getString("tag_name")
                    // The page is built from the tag, so a reply can never send the user elsewhere.
                    if (!isNewer(tag, installed)) UpdateState.UpToDate
                    else UpdateState.Available(tag.removePrefix("v"), "https://github.com/$REPO/releases/tag/${android.net.Uri.encode(tag)}")
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                UpdateState.Failed
            }
        }
    }
}
