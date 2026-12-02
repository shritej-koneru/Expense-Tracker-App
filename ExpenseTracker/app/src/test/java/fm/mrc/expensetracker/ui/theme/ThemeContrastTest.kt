package fm.mrc.expensetracker.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import fm.mrc.expensetracker.domain.ThemePreset
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {
    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }

    @Test
    fun textStaysReadableInEveryPreset() {
        val weak = ThemePreset.values().flatMap { preset ->
            listOf(false, true).flatMap { dark ->
                val c = presetColors(preset, dark)
                listOf(
                    "button" to (c.onPrimary to c.primary),
                    "balance card" to (c.onPrimaryContainer to c.primaryContainer),
                    "link" to (c.primary to c.surface),
                    "link on card" to (c.primary to c.surfaceContainerLow),
                    "secondary card" to (c.onSecondaryContainer to c.secondaryContainer),
                    "body" to (c.onSurface to c.surfaceContainerHigh)
                ).mapNotNull { (name, pair) ->
                    val ratio = contrast(pair.first, pair.second)
                    if (ratio < 4.5f) "${preset.label} ${if (dark) "dark" else "light"} $name $ratio" else null
                }
            }
        }
        assertTrue(weak.joinToString("\n"), weak.isEmpty())
    }

    @Test
    fun transferBlueReadableEverywhere() {
        val weak = ThemePreset.values().flatMap { preset ->
            listOf(false, true).flatMap { dark ->
                val c = presetColors(preset, dark)
                listOf(c.surface, c.surfaceContainerLow).mapNotNull {
                    val ratio = contrast(transferColor(dark), it)
                    if (ratio < 4.5f) "${preset.label} ${if (dark) "dark" else "light"} $ratio" else null
                }
            }
        }
        assertTrue(weak.joinToString(", "), weak.isEmpty())
    }
}
