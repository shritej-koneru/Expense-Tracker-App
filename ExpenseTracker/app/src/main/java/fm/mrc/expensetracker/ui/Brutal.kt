package fm.mrc.expensetracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.domain.ThemeConfig
import fm.mrc.expensetracker.domain.brutal

// The Neo-Brutalist parts: 2dp black edges and hard shadows with no blur. These Card and Button
// wrappers are the Material ones unchanged for every other theme.

val ThemeConfig.edge: BorderStroke? get() = if (brutal) BorderStroke(2.dp, Color.Black) else null

fun Modifier.hardShadow(shape: Shape, depth: Dp = 4.dp): Modifier = drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    translate(depth.toPx(), depth.toPx()) { drawOutline(outline, Color.Black) }
}

@Composable
private fun cardModifier(modifier: Modifier, shape: Shape): Modifier =
    if (LocalCustomization.current.theme.brutal) Modifier.hardShadow(shape).then(modifier) else modifier

@Composable
fun Card(
    modifier: Modifier = Modifier,
    shape: Shape = CardDefaults.shape,
    colors: CardColors = CardDefaults.cardColors(),
    elevation: CardElevation = CardDefaults.cardElevation(),
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit
) = androidx.compose.material3.Card(
    cardModifier(modifier, shape), shape, colors, elevation,
    LocalCustomization.current.theme.edge ?: border, content
)

@Composable
fun Card(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CardDefaults.shape,
    colors: CardColors = CardDefaults.cardColors(),
    elevation: CardElevation = CardDefaults.cardElevation(),
    border: BorderStroke? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable ColumnScope.() -> Unit
) = androidx.compose.material3.Card(
    onClick, cardModifier(modifier, shape), enabled, shape, colors, elevation,
    LocalCustomization.current.theme.edge ?: border, interactionSource, content
)

/** A pressed button moves into its shadow, like a physical key. */
@Composable
fun pressModifier(modifier: Modifier, shape: Shape, source: MutableInteractionSource, enabled: Boolean): Modifier {
    if (!LocalCustomization.current.theme.brutal || !enabled) return modifier
    val pressed by source.collectIsPressedAsState()
    return modifier.then(if (pressed) Modifier.offset(4.dp, 4.dp) else Modifier.hardShadow(shape))
}

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = cardShape(12.dp),
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit
) {
    val theme = LocalCustomization.current.theme
    val actual = if (theme.brutal) shape else ButtonDefaults.shape
    androidx.compose.material3.Button(
        onClick, pressModifier(modifier, actual, interactionSource, enabled), enabled, actual, colors,
        border = theme.edge, contentPadding = contentPadding, interactionSource = interactionSource, content = content
    )
}

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = cardShape(12.dp),
    colors: ButtonColors? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit
) {
    val theme = LocalCustomization.current.theme
    val actual = if (theme.brutal) shape else ButtonDefaults.outlinedShape
    val fill = colors ?: if (theme.brutal) ButtonDefaults.outlinedButtonColors(
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer,
        contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
    ) else ButtonDefaults.outlinedButtonColors()
    androidx.compose.material3.OutlinedButton(
        onClick, pressModifier(modifier, actual, interactionSource, enabled), enabled, actual, fill,
        border = theme.edge ?: ButtonDefaults.outlinedButtonBorder,
        contentPadding = contentPadding, interactionSource = interactionSource, content = content
    )
}
