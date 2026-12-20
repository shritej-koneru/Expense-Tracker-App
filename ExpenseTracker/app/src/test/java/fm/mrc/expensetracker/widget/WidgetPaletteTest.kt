package fm.mrc.expensetracker.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import fm.mrc.expensetracker.domain.AppearanceMode
import fm.mrc.expensetracker.domain.THEME_LOOKS
import fm.mrc.expensetracker.ui.theme.amoledColors
import fm.mrc.expensetracker.ui.theme.presetColors
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetPaletteTest {
    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }

    @Test
    fun widgetTextStaysReadableInEveryLook() {
        val weak = THEME_LOOKS.flatMap { look ->
            listOf(false, true).filter { look.mode == null || it == (look.mode == AppearanceMode.DARK) }.flatMap { dark ->
                var scheme = presetColors(look.theme.preset, dark)
                if (dark && look.theme.amoled) scheme = amoledColors(scheme)
                val p = widgetPalette(scheme, look.theme, dark)
                listOfNotNull(
                    "title" to (p.ink to p.panel),
                    p.panelEnd?.let { "title end" to (p.ink to it) },
                    "figure" to (p.ink to p.card),
                    "income" to (p.income to p.card),
                    "expense" to (p.expense to p.card)
                ).mapNotNull { (name, pair) ->
                    val ratio = contrast(pair.first, pair.second)
                    if (ratio < 4.5f) "${look.name} $name $ratio" else null
                }
            }
        }
        assertTrue(weak.joinToString(), weak.isEmpty())
    }
}
