package fm.mrc.expensetracker.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import fm.mrc.expensetracker.domain.AppearanceMode
import fm.mrc.expensetracker.domain.BackgroundStyle
import fm.mrc.expensetracker.domain.StyledComponent
import fm.mrc.expensetracker.domain.ThemeConfig
import fm.mrc.expensetracker.domain.brutal
import fm.mrc.expensetracker.domain.customizationFromJson
import fm.mrc.expensetracker.ui.theme.amoledColors
import fm.mrc.expensetracker.ui.theme.presetColors

/** The widgets' colours, taken from the theme chosen in the app. */
data class WidgetPalette(
    val panel: Color,
    /** Where the panel's gradient ends, or null for a flat panel. */
    val panelEnd: Color?,
    val card: Color,
    val ink: Color,
    val accent: Color,
    val income: Color,
    val expense: Color,
    /** Corner of the panel, in dp. */
    val corner: Float,
    val brutal: Boolean
)

/** Matches the app's balance card: same fill, gradient and corners. */
fun widgetPalette(scheme: ColorScheme, theme: ThemeConfig, dark: Boolean): WidgetPalette {
    val brutal = theme.brutal
    val style = theme.style(StyledComponent.SUMMARY)
    // Neo-Brutalism puts white cards on its yellow (or charcoal) page.
    var panel = if (brutal) scheme.background else scheme.primaryContainer
    var panelEnd: Color? = null
    if (!brutal && style.background == BackgroundStyle.GRADIENT) {
        val accent = style.accent?.let { Color(it) } ?: scheme.primary
        val end = (style.accent2 ?: theme.gradientEnd)?.let { Color(it) } ?: scheme.tertiary
        // Half the app's strength: a widget's small text sits straight on the gradient.
        panelEnd = lerp(panel, end, style.strength / 2)
        panel = lerp(panel, accent, style.strength / 2)
    }
    val card = if (brutal) scheme.surfaceContainer
    else scheme.surface.copy(alpha = 0.9f).compositeOver(panel)
    val darkPanel = panel.luminance() < 0.2f
    return WidgetPalette(
        panel = panel,
        panelEnd = panelEnd,
        card = card,
        ink = if (brutal) scheme.onSurface else scheme.onPrimaryContainer,
        accent = scheme.primary,
        income = if (dark || darkPanel) Color(0xFF81C784) else Color(0xFF1B5E20),
        expense = if (dark || darkPanel) Color(0xFFEF9A9A) else Color(0xFFB71C1C),
        corner = theme.corner * 1.4f,
        brutal = brutal
    )
}

fun loadPalette(context: Context): WidgetPalette {
    val theme = customizationFromJson(
        context.getSharedPreferences("customization", Context.MODE_PRIVATE).getString("config", null)
    ).theme
    val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    val dark = when (theme.mode) {
        AppearanceMode.SYSTEM -> night == Configuration.UI_MODE_NIGHT_YES
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    var scheme = if (theme.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else presetColors(theme.preset, dark)
    if (dark && theme.amoled) scheme = amoledColors(scheme)
    return widgetPalette(scheme, theme, dark)
}

/**
 * A rounded box painted at the size it is shown, because widget shapes cannot be recoloured while
 * running. Neo-Brutalism adds a black edge, a hard shadow and, on the page, its dots.
 */
fun box(
    context: Context, width: Float, height: Float, fill: Color, corner: Float,
    brutal: Boolean, end: Color? = null, dots: Boolean = false
): Bitmap {
    // ponytail: capped at 2x so the pictures stay within what a widget may send.
    val scale = context.resources.displayMetrics.density.coerceAtMost(2f)
    val w = (width * scale).toInt().coerceAtLeast(1)
    val h = (height * scale).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val radius = corner * scale
    val shadow = if (brutal) 4 * scale else 0f
    val edge = if (brutal) 2 * scale else 0f
    val body = RectF(edge / 2, edge / 2, w - shadow - edge / 2, h - shadow - edge / 2)
    if (brutal) {
        paint.color = android.graphics.Color.BLACK
        canvas.drawRoundRect(RectF(shadow, shadow, w.toFloat(), h.toFloat()), radius, radius, paint)
    }
    paint.color = fill.toArgb()
    if (end != null) {
        paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), fill.toArgb(), end.toArgb(), Shader.TileMode.CLAMP)
    }
    canvas.drawRoundRect(body, radius, radius, paint)
    paint.shader = null
    if (dots) {
        paint.color = 0x1A000000
        var y = 16 * scale
        while (y < body.bottom - 4 * scale) {
            var x = 16 * scale
            while (x < body.right - 4 * scale) {
                canvas.drawCircle(x, y, 2 * scale, paint)
                x += 32 * scale
            }
            y += 32 * scale
        }
    }
    if (brutal) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = edge
        paint.color = android.graphics.Color.BLACK
        canvas.drawRoundRect(body, radius, radius, paint)
    }
    return bitmap
}
