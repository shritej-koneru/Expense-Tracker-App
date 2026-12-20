@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package fm.mrc.expensetracker.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.R
import fm.mrc.expensetracker.domain.StyledComponent
import fm.mrc.expensetracker.domain.formatMoney
import fm.mrc.expensetracker.domain.rollingAmount
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val isDark: Boolean
    @Composable get() = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f

/** Green and red that stay readable on both light and dark surfaces. */
@Composable
fun incomeColor(): Color = if (isDark) Color(0xFF81C784) else Color(0xFF1B5E20)

/** Blue for money moved between Spaces. */
@Composable
fun transferColor(): Color = fm.mrc.expensetracker.ui.theme.transferColor(isDark)

@Composable
fun expenseColor(): Color = if (isDark) Color(0xFFEF9A9A) else Color(0xFFB71C1C)

/**
 * Scales a composable down slightly with a spring curve while pressed so taps feel tactile.
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pressScale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** A gentle pulse for warnings. It only runs while something using it is on screen. */
fun Modifier.alertPulse(): Modifier = composed {
    val scale = rememberInfiniteTransition(label = "alertPulse").animateFloat(
        initialValue = 0.93f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alertScale"
    )
    // Read while drawing, so the pulse does not recompose anything.
    graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

@Composable
fun rememberTapHaptic(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) {
        { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }
}

@Composable
fun PressableCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: CardColors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ),
    border: BorderStroke? = null,
    /** Set to give this card the user's style for that part of the app. */
    component: StyledComponent? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val tapHaptic = rememberTapHaptic()
    val shape = cardShape(24.dp)
    Card(
        onClick = {
            tapHaptic()
            onClick()
        },
        modifier = modifier.pressScale(interactionSource).then(
            if (component == null) Modifier
            else Modifier.componentBackground(component, shape, defaultBorder = border)
        ),
        shape = shape,
        colors = if (component == null) colors else CardDefaults.cardColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = if (component == null) border else null,
        interactionSource = interactionSource,
        content = content
    )
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Text(
            text = text,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun MonthSelector(month: YearMonth, onChange: (YearMonth) -> Unit, plain: Boolean = false) {
    val tapHaptic = rememberTapHaptic()
    var picking by rememberSaveable { mutableStateOf(false) }
    if (picking) {
        MonthPickerDialog(
            selected = month,
            onPick = {
                picking = false
                onChange(it)
            },
            onDismiss = { picking = false }
        )
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = cardShape(16.dp),
        color = if (plain) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer,
        border = if (plain) null else LocalCustomization.current.theme.edge
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = {
                tapHaptic()
                onChange(month.minusMonths(1))
            }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
            }
            TextButton(onClick = {
                tapHaptic()
                picking = true
            }) {
                AnimatedContent(
                    targetState = month,
                    transitionSpec = {
                        val forward = targetState > initialState
                        val slideIn = slideInHorizontally(tween(220)) { if (forward) it / 3 else -it / 3 } +
                            fadeIn(tween(220))
                        val slideOut = slideOutHorizontally(tween(180)) { if (forward) -it / 3 else it / 3 } +
                            fadeOut(tween(180))
                        slideIn togetherWith slideOut
                    },
                    label = "monthLabel"
                ) { targetMonth ->
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            targetMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose month")
            }
            IconButton(onClick = {
                tapHaptic()
                onChange(month.plusMonths(1))
            }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
            }
        }
    }
}

@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    component: StyledComponent? = null,
    content: @Composable () -> Unit
) {
    val shape = cardShape(26.dp)
    val line: BorderStroke? = null
    Card(
        modifier = modifier.fillMaxWidth().then(
            if (component == null) Modifier
            else Modifier.componentBackground(component, shape, defaultBorder = line)
        ),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = if (component == null) MaterialTheme.colorScheme.surfaceContainer
            else Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = if (component == null) line else null
    ) {
        Column(Modifier.padding(LocalCustomization.current.layout.density.pad.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

/**
 * Smoothly rolls/interpolates monetary amounts when values change (e.g. switching months).
 */
@Composable
fun AnimatedMoneyText(
    amountMinor: Long,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    fontWeight: FontWeight? = null,
    prefix: String = "",
    textAlign: TextAlign? = null
) {
    // A Float holds only about 7 digits, so the animation runs from 0 to 1, never on the money.
    var from by remember { mutableLongStateOf(amountMinor) }
    var to by remember { mutableLongStateOf(amountMinor) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(amountMinor) {
        if (amountMinor == to) return@LaunchedEffect
        from = rollingAmount(from, to, progress.value)
        progress.snapTo(0f)
        to = amountMinor
        progress.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
    }
    Text(
        text = prefix + formatMoney(rollingAmount(from, to, progress.value)),
        color = color,
        style = style,
        fontWeight = fontWeight,
        textAlign = textAlign,
        modifier = modifier
    )
}

@Composable
fun LabelledAmount(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Text(
            value,
            color = color,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun AmountBar(value: Long, max: Long, color: Color) {
    val targetProgress = if (max > 0) (value.toFloat() / max).coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "amountBarProgress"
    )
    val animatedColor by animateColorAsState(
        targetValue = color,
        animationSpec = tween(250),
        label = "amountBarColor"
    )
    LinearProgressIndicator(
        progress = { animatedProgress },
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .height(8.dp)
            .clip(RoundedCornerShape(50)),
        color = animatedColor,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        strokeCap = StrokeCap.Round
    )
}

@Composable
fun TypeToggle(isIncome: Boolean, onChange: (Boolean) -> Unit) {
    val tapHaptic = rememberTapHaptic()
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(false to "Expense", true to "Income").forEachIndexed { index, (income, label) ->
            SegmentedButton(
                selected = isIncome == income,
                onClick = {
                    if (isIncome != income) {
                        tapHaptic()
                        onChange(income)
                    }
                },
                shape = SegmentedButtonDefaults.itemShape(index, 2)
            ) { Text(label) }
        }
    }
}

@Composable
fun CategoryChips(categories: List<String>, selected: String, onSelect: (String) -> Unit) {
    val tapHaptic = rememberTapHaptic()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Category", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            categories.forEach {
                val isSelected = selected == it
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        tapHaptic()
                        onSelect(it)
                    },
                    label = { Text(it) },
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }
    }
}

/** [onPicked] receives the picker's value: the chosen day as midnight UTC. */
@Composable
fun DayPickerDialog(initial: LocalDate, onDismiss: () -> Unit, onPicked: (Long) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let(onPicked)
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    ) { DatePicker(state = state) }
}

/**
 * Animated opening splash featuring the redesigned emerald ledger logo.
 */
@Composable
fun AppOpeningSplash(onFinished: () -> Unit) {
    val logoScale = remember { Animatable(0.55f) }
    val logoAlpha = remember { Animatable(0f) }
    val titleOffset = remember { Animatable(24f) }
    val titleAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        logoAlpha.animateTo(1f, tween(220))
        logoScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }
    LaunchedEffect(Unit) {
        delay(180)
        titleAlpha.animateTo(1f, tween(280))
    }
    LaunchedEffect(Unit) {
        delay(180)
        titleOffset.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        delay(900)
        onFinished()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .graphicsLayer {
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                        alpha = logoAlpha.value
                    }
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF0E7C5A), Color(0xFF064733))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground_vector),
                    contentDescription = "Expense Tracker Logo",
                    modifier = Modifier.size(104.dp)
                )
            }
            Spacer(Modifier.height(20.dp))
            Column(
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = titleOffset.value
                },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Expense Tracker",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Private · Smart · Effortless",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/**
 * Shimmering skeleton placeholder matching the Home screen layout while Room loads.
 */
@Composable
fun HomeSkeletonLoader() {
    val infinite = rememberInfiniteTransition(label = "skeletonShimmer")
    val shimmerX by infinite.animateFloat(
        initialValue = -400f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerX"
    )
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.surfaceContainerLow
    val brush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(shimmerX, 0f),
        end = Offset(shimmerX + 350f, 350f)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Search bar skeleton
        Box(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(brush)
        )
        // Month selector skeleton
        Box(
            Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(brush)
        )
        // Summary card skeleton
        Box(
            Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(brush)
        )
        // Filter chips skeleton
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(64.dp, 92.dp, 82.dp).forEach { w ->
                Box(
                    Modifier
                        .width(w)
                        .height(34.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(brush)
                )
            }
        }
        // Transaction row skeletons
        repeat(4) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(brush)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.55f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(brush)
                    )
                    Box(
                        Modifier
                            .fillMaxWidth(0.35f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(brush)
                    )
                }
                Box(
                    Modifier
                        .width(72.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(brush)
                )
            }
        }
    }
}
