package fm.mrc.expensetracker.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import fm.mrc.expensetracker.domain.BackgroundPattern
import fm.mrc.expensetracker.domain.BackgroundStyle
import fm.mrc.expensetracker.domain.ComponentStyle
import fm.mrc.expensetracker.domain.Customization
import fm.mrc.expensetracker.domain.DEFAULT_CORNER
import fm.mrc.expensetracker.domain.GradientDirection
import fm.mrc.expensetracker.domain.StyledComponent
import fm.mrc.expensetracker.domain.brutal
import fm.mrc.expensetracker.viewmodel.backgroundFolder
import java.io.File
import kotlin.math.roundToInt

val LocalCustomization = compositionLocalOf { Customization() }
private val LocalBackgroundImages = compositionLocalOf { emptyMap<String, ImageBitmap>() }

/** Makes the user's choices, and any picked images, available to everything inside. */
@Composable
fun ProvideCustomization(customization: Customization, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val names = customization.theme.components.values.mapNotNull { it.image }.toSet()
    // Loaded once here, so a long list of rows does not decode the same picture again.
    val images = remember(names) {
        names.mapNotNull { name ->
            BitmapFactory.decodeFile(File(backgroundFolder(context), name).path)
                ?.let { name to it.asImageBitmap() }
        }.toMap()
    }
    CompositionLocalProvider(
        LocalCustomization provides customization,
        LocalBackgroundImages provides images,
        content = content
    )
}

/** A card corner, scaled by the roundness the user chose. */
@Composable
fun cardShape(base: Dp): RoundedCornerShape =
    RoundedCornerShape(base * (LocalCustomization.current.theme.corner / DEFAULT_CORNER))

/** The colour each part has before any styling. */
@Composable
fun componentBase(component: StyledComponent): Color = if (LocalCustomization.current.theme.brutal) {
    // White parts on the yellow page, with a sage add button.
    if (component == StyledComponent.FAB) MaterialTheme.colorScheme.secondaryContainer
    else MaterialTheme.colorScheme.surfaceContainer
} else when (component) {
    StyledComponent.SUMMARY, StyledComponent.FAB -> MaterialTheme.colorScheme.primaryContainer
    StyledComponent.ROWS, StyledComponent.CHARTS -> MaterialTheme.colorScheme.surfaceContainerLow
    StyledComponent.TOP_BAR -> MaterialTheme.colorScheme.surface
    // The tint a navigation bar normally gets from its elevation.
    StyledComponent.NAV_BAR -> MaterialTheme.colorScheme.surfaceColorAtElevation(NavigationBarDefaults.Elevation)
}

/** Draws a part's chosen background and border. With no choices it is a plain [base] fill. */
@Composable
fun Modifier.componentBackground(
    component: StyledComponent,
    shape: Shape = RectangleShape,
    base: Color = componentBase(component),
    defaultBorder: BorderStroke? = null
): Modifier {
    val theme = LocalCustomization.current.theme
    val style = theme.style(component)
    val chosen = style.accent?.let { Color(it) }
    val accent = chosen ?: MaterialTheme.colorScheme.primary
    val end = (style.accent2 ?: LocalCustomization.current.theme.gradientEnd)?.let { Color(it) }
        ?: MaterialTheme.colorScheme.tertiary
    val image = style.image?.let { LocalBackgroundImages.current[it] }
    val outline = MaterialTheme.colorScheme.outlineVariant
    val border = when {
        style.border != null ->
            if (style.border > 0f) BorderStroke(style.border.dp, chosen ?: outline) else null
        chosen != null -> BorderStroke(1.dp, chosen.copy(alpha = 0.7f))
        style.background == BackgroundStyle.GLASS -> BorderStroke(1.dp, outline)
        else -> theme.edge ?: defaultBorder
    }
    val lifted = theme.brutal && shape != RectangleShape
    return (if (lifted) hardShadow(shape) else this).clip(shape)
        .drawBehind { drawComponent(style, base, accent, end, chosen != null, image) }
        .then(if (border != null) Modifier.border(border, shape) else Modifier)
}

private fun DrawScope.drawComponent(
    style: ComponentStyle,
    base: Color,
    accent: Color,
    end: Color,
    tinted: Boolean,
    image: ImageBitmap?
) {
    // A light tint, so text stays readable whatever colour is picked.
    val solid = if (tinted) accent.copy(alpha = 0.18f).compositeOver(base) else base
    val fill = solid.copy(alpha = solid.alpha * style.opacity)
    when (style.background) {
        BackgroundStyle.SOLID -> drawRect(fill)
        BackgroundStyle.GRADIENT -> {
            val from = lerp(solid, accent, style.strength).copy(alpha = fill.alpha)
            val to = lerp(solid, end, style.strength).copy(alpha = fill.alpha)
            drawRect(gradientBrush(style.direction, from, to, size))
        }
        BackgroundStyle.GLASS -> {
            drawRect(fill.copy(alpha = fill.alpha * 0.55f))
            drawRect(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.22f * style.opacity),
                        accent.copy(alpha = 0.04f),
                        accent.copy(alpha = 0.2f * style.opacity)
                    )
                )
            )
        }
        BackgroundStyle.IMAGE -> {
            drawRect(fill)
            if (style.pattern == BackgroundPattern.PHOTO) {
                if (image != null) {
                    drawCropped(image, style.opacity)
                    // A veil of the base colour keeps text readable over any photo.
                    drawRect(solid.copy(alpha = 0.8f))
                }
            } else {
                drawPattern(style.pattern, accent)
            }
        }
    }
}

private fun gradientBrush(direction: GradientDirection, from: Color, to: Color, size: Size): Brush =
    when (direction) {
        GradientDirection.DIAGONAL -> Brush.linearGradient(listOf(from, to))
        GradientDirection.VERTICAL -> Brush.verticalGradient(listOf(from, to))
        GradientDirection.HORIZONTAL -> Brush.horizontalGradient(listOf(from, to))
        GradientDirection.RADIAL ->
            Brush.radialGradient(listOf(from, to), center = Offset.Zero, radius = maxOf(size.width, size.height) * 1.1f)
    }

/** Fills the area with the middle of the picture, keeping its proportions. */
private fun DrawScope.drawCropped(image: ImageBitmap, alpha: Float) {
    val scale = maxOf(size.width / image.width, size.height / image.height)
    val width = (size.width / scale).roundToInt().coerceIn(1, image.width)
    val height = (size.height / scale).roundToInt().coerceIn(1, image.height)
    drawImage(
        image,
        srcOffset = IntOffset((image.width - width) / 2, (image.height - height) / 2),
        srcSize = IntSize(width, height),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        alpha = alpha
    )
}

private fun DrawScope.drawPattern(pattern: BackgroundPattern, accent: Color) {
    when (pattern) {
        BackgroundPattern.GRID -> {
            val step = 18.dp.toPx()
            var x = step
            while (x < size.width) {
                drawLine(accent.copy(alpha = 0.16f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(accent.copy(alpha = 0.16f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                y += step
            }
        }
        BackgroundPattern.WAVES -> listOf(0.55f, 0.75f).forEach { level ->
            val wave = Path().apply {
                moveTo(0f, size.height * level)
                quadraticBezierTo(
                    size.width * 0.25f, size.height * (level - 0.35f),
                    size.width * 0.5f, size.height * level
                )
                quadraticBezierTo(
                    size.width * 0.75f, size.height * (level + 0.35f),
                    size.width, size.height * level
                )
            }
            drawPath(wave, accent.copy(alpha = 0.22f), style = Stroke(width = 2.dp.toPx()))
        }
        BackgroundPattern.MESH -> {
            val radius = maxOf(size.width, size.height) * 0.45f
            listOf(Offset(size.width * 0.9f, 0f), Offset(size.width * 0.1f, size.height)).forEach {
                drawCircle(
                    Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.28f), Color.Transparent), center = it, radius = radius
                    ),
                    radius = radius,
                    center = it
                )
            }
        }
        BackgroundPattern.NONE, BackgroundPattern.PHOTO -> Unit
    }
}
