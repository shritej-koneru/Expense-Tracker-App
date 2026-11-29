package fm.mrc.expensetracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Registry for live UI element bounds so the tutorial spotlight can highlight real components.
 */
val LocalTutorialTargetRegistry = staticCompositionLocalOf<(String, Rect) -> Unit> { { _, _ -> } }

fun Modifier.tutorialTarget(id: String): Modifier = composed {
    val register = LocalTutorialTargetRegistry.current
    onGloballyPositioned { coords ->
        if (coords.isAttached) {
            register(id, coords.boundsInWindow())
        }
    }
}

object TutorialTargets {
    const val HOME_SUMMARY = "home_summary"
    const val HOME_ADD_FAB = "home_add_fab"
    const val TAB_CHAT = "tab_chat"
    const val TAB_INSIGHTS = "tab_insights"
    const val TAB_BUDGETS = "tab_budgets"
    const val TAB_TOOLS = "tab_tools"
    const val TOP_SETTINGS = "top_settings"
}

data class OverlayTutorialStep(
    val targetId: String,
    val badge: String,
    val title: String,
    val description: String,
    val allowTapThrough: Boolean = false
)

val overlayTutorialSteps = listOf(
    OverlayTutorialStep(
        targetId = TutorialTargets.HOME_SUMMARY,
        badge = "Home Overview",
        title = "Your Monthly Snapshot",
        description = "See what is left this month, income vs. spending, and your all-time balance right on the live Home screen."
    ),
    OverlayTutorialStep(
        targetId = TutorialTargets.HOME_ADD_FAB,
        badge = "Quick Entry",
        title = "Add Expenses & Income",
        description = "Tap + Add anytime to record a transaction with the built-in + − × ÷ calculator. You can tap the glowing button now to try it!",
        allowTapThrough = true
    ),
    OverlayTutorialStep(
        targetId = TutorialTargets.TAB_CHAT,
        badge = "AI Chat",
        title = "Record by Chatting",
        description = "With your own AI key added, describe what happened (e.g. \"Paid 250 for lunch\") and the assistant saves it, with Undo."
    ),
    OverlayTutorialStep(
        targetId = TutorialTargets.TAB_INSIGHTS,
        badge = "Insights & Planning",
        title = "Safe-to-Spend & Trends",
        description = "Check your daily Safe-to-Spend allowance, What Changed vs. last month, 6-month trends, and Tax Set-Aside."
    ),
    OverlayTutorialStep(
        targetId = TutorialTargets.TAB_BUDGETS,
        badge = "Monthly Budgets",
        title = "Category Spending Limits",
        description = "On this tab, tap a category after the tour to set a monthly limit. A bar shows how much of it you have used."
    ),
    OverlayTutorialStep(
        targetId = TutorialTargets.TAB_TOOLS,
        badge = "Tools & Backups",
        title = "Recurring Bills & Exports",
        description = "Manage recurring rent or EMIs, track pending client payments, and export CSV spreadsheets or JSON backups."
    ),
    OverlayTutorialStep(
        targetId = TutorialTargets.TOP_SETTINGS,
        badge = "Settings",
        title = "AI Keys & Revisit Tutorial",
        description = "Open Settings anytime to connect an optional AI key, toggle Auto-categorise, or revisit this interactive tutorial."
    )
)

@Composable
fun PermissionsOnboardingScreen(
    isRevisiting: Boolean,
    onContinue: () -> Unit,
    onSkip: (() -> Unit)? = null
) {
    val tapHaptic = rememberTapHaptic()

    val infiniteTransition = rememberInfiniteTransition(label = "permPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = "Step 1 of ${1 + overlayTutorialSteps.size} · Privacy",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                if (isRevisiting && onSkip != null) {
                    TextButton(onClick = {
                        tapHaptic()
                        onSkip()
                    }) {
                        Text("Close")
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .graphicsLayer {
                                scaleX = pulseScale
                                scaleY = pulseScale
                            }
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.secondaryContainer
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                Text(
                    text = "Permissions & Privacy",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Before we tour the live app, here is what Expense Tracker uses and why. " +
                        "There is nothing to grant.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                PermissionCard(
                    icon = Icons.Default.Share,
                    title = "Internet Access (Optional AI)",
                    description = "Granted by Android when the app is installed. The app uses it only for " +
                        "AI, after you add a key in Settings. AI then sends the details it needs to your provider."
                )
                PermissionCard(
                    icon = Icons.Default.Info,
                    title = "System File Picker (Exports & Backups)",
                    description = "No storage permission needed. You choose each file with Android's own picker."
                )
                PermissionCard(
                    icon = Icons.Default.Lock,
                    title = "On-Device Database",
                    description = "Transactions, budgets, recurring bills and pending payments are stored on your phone."
                )
            }

            Spacer(Modifier.height(12.dp))

            val nextInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    tapHaptic()
                    onContinue()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .pressScale(nextInteraction),
                shape = RoundedCornerShape(16.dp),
                interactionSource = nextInteraction
            ) {
                Text(
                    "Next · Explore Live App",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(icon: ImageVector, title: String, description: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Interactive coach-mark spotlight overlay rendered directly on top of the live app UI.
 */
@Composable
fun LiveTutorialOverlay(
    stepIndex: Int,
    totalSteps: Int,
    step: OverlayTutorialStep,
    targetWindowBounds: Rect?,
    onTargetTap: (() -> Unit)? = null,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit
) {
    BackHandler(onBack = onBack)

    var overlayOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val tapHaptic = rememberTapHaptic()
    val haptic = LocalHapticFeedback.current

    val localTargetRect = targetWindowBounds?.let { bounds ->
        val pad = with(density) { 8.dp.toPx() }
        Rect(
            left = bounds.left - overlayOriginInWindow.x - pad,
            top = bounds.top - overlayOriginInWindow.y - pad,
            right = bounds.right - overlayOriginInWindow.x + pad,
            bottom = bounds.bottom - overlayOriginInWindow.y + pad
        )
    }

    val animatedTarget by animateRectAsState(
        targetValue = localTargetRect ?: Rect.Zero,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "spotlightRect"
    )

    val infinite = rememberInfiniteTransition(label = "spotlightPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val arrowBounce by infinite.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "arrowBounce"
    )

    val primary = MaterialTheme.colorScheme.primary
    val isLast = stepIndex == overlayTutorialSteps.lastIndex

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                overlayOriginInWindow = coords.positionInWindow()
            }
            // Intercept touches outside the spotlighted target so the user navigates via the overlay,
            // while optionally allowing taps inside the spotlighted target when allowTapThrough is true.
            // A tap detector runs after the buttons inside, so it only swallows what they leave.
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        val screenHeightPx = with(density) { maxHeight.toPx() }
        val screenWidthPx = with(density) { maxWidth.toPx() }
        val hasTarget = localTargetRect != null && animatedTarget.width > 10f && animatedTarget.height > 10f
        val targetInUpperHalf = hasTarget && animatedTarget.center.y < screenHeightPx * 0.48f

        // Dark translucent scrim with rounded spotlight cutout + pulsing border
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            drawRect(Color.Black.copy(alpha = 0.68f))
            if (hasTarget) {
                val radius = CornerRadius(22.dp.toPx(), 22.dp.toPx())
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(animatedTarget.left, animatedTarget.top),
                    size = Size(animatedTarget.width, animatedTarget.height),
                    cornerRadius = radius,
                    blendMode = BlendMode.Clear
                )
                val expand = (3.dp + 4.dp * pulse).toPx()
                drawRoundRect(
                    color = primary.copy(alpha = 0.9f - 0.35f * pulse),
                    topLeft = Offset(animatedTarget.left - expand, animatedTarget.top - expand),
                    size = Size(
                        animatedTarget.width + expand * 2,
                        animatedTarget.height + expand * 2
                    ),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }

        // Interactive hitbox over the spotlighted target when tap-through is enabled
        if (hasTarget && step.allowTapThrough && onTargetTap != null) {
            val targetWidthDp = with(density) { animatedTarget.width.toDp() }
            val targetHeightDp = with(density) { animatedTarget.height.toDp() }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            animatedTarget.left.roundToInt(),
                            animatedTarget.top.roundToInt()
                        )
                    }
                    .size(width = targetWidthDp, height = targetHeightDp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            tapHaptic()
                            onTargetTap()
                        }
                    )
            )
        }

        // Animated pointer arrow aimed at the spotlighted target
        if (hasTarget) {
            val arrowSizePx = with(density) { 40.dp.toPx() }
            val arrowX = (animatedTarget.center.x - arrowSizePx / 2f)
                .coerceIn(with(density) { 16.dp.toPx() }, screenWidthPx - arrowSizePx - with(density) { 16.dp.toPx() })
            val arrowY = if (targetInUpperHalf) {
                animatedTarget.bottom + with(density) { 10.dp.toPx() } + arrowBounce
            } else {
                animatedTarget.top - arrowSizePx - with(density) { 10.dp.toPx() } - arrowBounce
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(arrowX.roundToInt(), arrowY.roundToInt()) }
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (targetInUpperHalf) Icons.Default.KeyboardArrowUp
                    else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        // Coach-mark tooltip card placed opposite the spotlighted element
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = if (targetInUpperHalf) Alignment.BottomCenter else Alignment.TopCenter
        ) {
            val cardTopBottomPadding = if (hasTarget && targetInUpperHalf) {
                Modifier.padding(bottom = 8.dp)
            } else if (hasTarget) {
                Modifier.padding(top = 8.dp)
            } else {
                Modifier
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(cardTopBottomPadding),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = "Step ${stepIndex + 2} of $totalSteps · ${step.badge}",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        TextButton(onClick = {
                            tapHaptic()
                            onSkip()
                        }) {
                            Text("Skip")
                        }
                    }

                    AnimatedContent(
                        targetState = step,
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                        label = "coachText"
                    ) { current ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = current.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = current.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Animated progress dots
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
                    ) {
                        repeat(totalSteps) { idx ->
                            val active = idx == stepIndex + 1
                            val w by animateDpAsState(
                                targetValue = if (active) 22.dp else 7.dp,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "overlayDotW"
                            )
                            Box(
                                modifier = Modifier
                                    .height(7.dp)
                                    .width(w)
                                    .clip(CircleShape)
                                    .background(
                                        if (active) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant
                                    )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val backInteraction = remember { MutableInteractionSource() }
                        OutlinedButton(
                            onClick = {
                                tapHaptic()
                                onBack()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .pressScale(backInteraction),
                            shape = RoundedCornerShape(14.dp),
                            interactionSource = backInteraction
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Back")
                        }

                        val nextInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = {
                                tapHaptic()
                                if (isLast) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                onNext()
                            },
                            modifier = Modifier
                                .weight(1.3f)
                                .height(46.dp)
                                .pressScale(nextInteraction),
                            shape = RoundedCornerShape(14.dp),
                            interactionSource = nextInteraction
                        ) {
                            Text(if (isLast) "Finish" else "Next")
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                if (isLast) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TutorialCompletedOverlay(onDone: () -> Unit) {
    val badgeScale = remember { Animatable(0.2f) }
    val rippleProgress = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val infiniteTransition = rememberInfiniteTransition(label = "sparkles")
    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbitAngle"
    )

    LaunchedEffect(Unit) {
        badgeScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
        textAlpha.animateTo(1f, tween(350))
    }

    LaunchedEffect(Unit) {
        rippleProgress.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
    }

    LaunchedEffect(Unit) {
        delay(1900)
        onDone()
    }

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val income = incomeColor()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(180.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = size.minDimension / 2f

                    val rippleAlpha = (1f - rippleProgress.value).coerceIn(0f, 1f) * 0.35f
                    drawCircle(
                        color = primary.copy(alpha = rippleAlpha),
                        radius = maxRadius * (0.45f + 0.55f * rippleProgress.value),
                        center = center
                    )

                    val colors = listOf(primary, income, tertiary)
                    for (i in 0 until 8) {
                        val angleRad = Math.toRadians((orbitAngle + i * 45.0))
                        val dist = maxRadius * (0.68f + 0.12f * (i % 2))
                        val pos = Offset(
                            x = center.x + (cos(angleRad) * dist).toFloat(),
                            y = center.y + (sin(angleRad) * dist).toFloat()
                        )
                        drawCircle(
                            color = colors[i % colors.size].copy(alpha = 0.85f),
                            radius = if (i % 2 == 0) 6.dp.toPx() else 4.dp.toPx(),
                            center = pos
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .graphicsLayer {
                            scaleX = badgeScale.value
                            scaleY = badgeScale.value
                        }
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Completed",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(52.dp)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            Column(
                modifier = Modifier.graphicsLayer { alpha = textAlpha.value },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Tutorial Completed!",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "You're all ready to go",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(28.dp))
                TextButton(onClick = onDone) {
                    Text("Start Tracking")
                }
            }
        }
    }
}
