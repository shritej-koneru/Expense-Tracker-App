package fm.mrc.expensetracker.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import fm.mrc.expensetracker.GITHUB_PROFILE
import fm.mrc.expensetracker.GITHUB_USER
import fm.mrc.expensetracker.R
import fm.mrc.expensetracker.UpdateState
import fm.mrc.expensetracker.Updates
import kotlinx.coroutines.launch

private fun openPage(context: Context, page: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page)))
    } catch (e: android.content.ActivityNotFoundException) {
        Toast.makeText(context, "No browser to open the page", Toast.LENGTH_LONG).show()
    }
}

/** The app's name and version, the update check, and who made it. */
@Composable
fun AboutCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = Updates.state
    SectionCard("About") {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleSmall)
        Text("Version ${Updates.installed(context)}", style = MaterialTheme.typography.bodyMedium)
        Text(
            when (state) {
                UpdateState.Checking -> "Checking for updates"
                UpdateState.UpToDate -> "Up to date"
                UpdateState.Failed -> "Could not check for updates. Try again when you are online."
                is UpdateState.Available -> "Version ${state.version} is available"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (state is UpdateState.Available) {
            Button(onClick = { openPage(context, state.page) }) { Text("Update") }
        } else {
            OutlinedButton(
                onClick = { scope.launch { Updates.check(context) } },
                enabled = state != UpdateState.Checking
            ) { Text("Check for update") }
        }
        TextButton(onClick = { openPage(context, GITHUB_PROFILE) }) { Text("GitHub: $GITHUB_USER") }
    }
}

/** Offers a newer release once each time the app is started. */
@Composable
fun UpdatePopup() {
    val context = LocalContext.current
    var dismissed by rememberSaveable { mutableStateOf(false) }
    val state = Updates.state
    if (dismissed || state !is UpdateState.Available) return
    AlertDialog(
        onDismissRequest = { dismissed = true },
        title = { Text("Update available") },
        text = { Text("Version ${state.version} is out. You have ${Updates.installed(context)}.") },
        confirmButton = { TextButton(onClick = { dismissed = true; openPage(context, state.page) }) { Text("Update") } },
        dismissButton = { TextButton(onClick = { dismissed = true }) { Text("Later") } }
    )
}
