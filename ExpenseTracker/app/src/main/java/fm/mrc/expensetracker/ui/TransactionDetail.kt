@file:OptIn(ExperimentalMaterial3Api::class)

package fm.mrc.expensetracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.data.Transaction
import fm.mrc.expensetracker.domain.localDateTime
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A read-only view of one transaction. Nothing changes unless the user chooses Edit. */
@Composable
fun TransactionDetail(transaction: Transaction, onEdit: () -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val tapHaptic = rememberTapHaptic()
    val moment = transaction.localDateTime()
    val color = if (transaction.isIncome) incomeColor() else expenseColor()

    val heroScale = remember { Animatable(0.88f) }
    val heroAlpha = remember { Animatable(0f) }
    val cardsAlpha = remember { Animatable(0f) }
    val cardsOffset = remember { Animatable(24f) }

    LaunchedEffect(transaction.id) {
        heroAlpha.animateTo(1f, tween(220))
        heroScale.animateTo(
            1f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        )
    }
    LaunchedEffect(transaction.id) {
        delay(80)
        cardsAlpha.animateTo(1f, tween(260))
    }
    LaunchedEffect(transaction.id) {
        delay(80)
        cardsOffset.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Details") },
                navigationIcon = {
                    IconButton(onClick = {
                        tapHaptic()
                        onClose()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    val editInteraction = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = {
                            tapHaptic()
                            onEdit()
                        },
                        interactionSource = editInteraction,
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .pressScale(editInteraction, pressedScale = 0.94f)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Edit")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp)
                    .graphicsLayer {
                        scaleX = heroScale.value
                        scaleY = heroScale.value
                        alpha = heroAlpha.value
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(
                    text = if (transaction.isIncome) "Income" else "Expense",
                    containerColor = if (transaction.isIncome) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    contentColor = if (transaction.isIncome) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    }
                )
                AnimatedMoneyText(
                    amountMinor = transaction.amountMinor,
                    prefix = if (transaction.isIncome) "+" else "−",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
            }
            Column(
                modifier = Modifier.graphicsLayer {
                    alpha = cardsAlpha.value
                    translationY = cardsOffset.value
                },
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionCard("Details") {
                    LabelledAmount("Category", transaction.category)
                    LabelledAmount(
                        "Date",
                        moment.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
                    )
                    LabelledAmount(
                        "Time",
                        moment.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
                    )
                }
                SectionCard("Note") {
                    if (transaction.description.isBlank()) {
                        Text("No note", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        // Shown in full here, and can be selected to copy.
                        SelectionContainer { Text(transaction.description) }
                    }
                }
            }
        }
    }
}
