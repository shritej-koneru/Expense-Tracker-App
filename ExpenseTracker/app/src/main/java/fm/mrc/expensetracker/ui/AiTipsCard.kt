package fm.mrc.expensetracker.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.viewmodel.Tips

@Composable
fun AiTipsCard(ready: Boolean, tips: Tips, onGet: () -> Unit, onOpenSettings: () -> Unit) {
    val tapHaptic = rememberTapHaptic()
    SectionCard("AI tips", modifier = Modifier.animateContentSize()) {
        if (!ready) {
            Text(
                "Add an AI key to get tips about this month.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = {
                tapHaptic()
                onOpenSettings()
            }) { Text("Open Settings") }
            return@SectionCard
        }
        tips.text?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }
        tips.error?.let {
            Text(
                it,
                color = expenseColor(),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val interaction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    tapHaptic()
                    onGet()
                },
                enabled = !tips.loading,
                shape = RoundedCornerShape(14.dp),
                interactionSource = interaction,
                modifier = Modifier.pressScale(interaction)
            ) {
                Text(if (tips.text == null) "Get tips" else "Refresh tips")
            }
            if (tips.loading) CircularProgressIndicator(Modifier.padding(start = 12.dp).size(24.dp))
        }
        Text(
            "Sends this month's and last month's totals, never your notes or client names. " +
                "AI can be wrong, and this is not financial advice.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp)
        )
    }
}
