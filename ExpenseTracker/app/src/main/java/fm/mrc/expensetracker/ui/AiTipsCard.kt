package fm.mrc.expensetracker.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.viewmodel.Tips

@Composable
fun AiTipsCard(ready: Boolean, tips: Tips, onGet: () -> Unit, onOpenSettings: () -> Unit) {
    SectionCard("AI tips") {
        if (!ready) {
            Text("Add an AI key to get tips about this month.")
            TextButton(onClick = onOpenSettings) { Text("Open Settings") }
            return@SectionCard
        }
        tips.text?.let { Text(it, Modifier.padding(bottom = 8.dp)) }
        tips.error?.let { Text(it, color = expenseColor(), modifier = Modifier.padding(bottom = 8.dp)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onGet, enabled = !tips.loading) {
                Text(if (tips.text == null) "Get tips" else "Refresh tips")
            }
            if (tips.loading) CircularProgressIndicator(Modifier.padding(start = 12.dp).size(24.dp))
        }
        Text(
            "Sends this month's and last month's totals, never your notes or client names. " +
                "AI can be wrong, and this is not financial advice.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
