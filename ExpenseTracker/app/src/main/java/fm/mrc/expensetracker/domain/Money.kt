package fm.mrc.expensetracker.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

// The app is rupees only, whatever region the phone is set to.
private val INDIA = Locale("en", "IN")

private const val MAX_MINOR = 100_000_000_000_000L // one trillion, far below Long overflow

// Digits with optional commas, then up to two decimals.
private val AMOUNT = Regex("""(\d+(,\d{2,3})*)?(\.\d{0,2})?""")

private val OPERATORS = Regex("[+\\-−*×/÷]")

/** A plain number in paise. Zero is allowed here, because a sum may contain it. */
private fun parseNumber(text: String): Long? {
    val cleaned = text.trim().replace(" ", "")
    if (cleaned.none { it.isDigit() } || !AMOUNT.matches(cleaned)) return null
    // The last group must have three digits, so "12,50" is rejected instead of read as 1250.
    val whole = cleaned.substringBefore('.')
    if (',' in whole && whole.substringAfterLast(',').length != 3) return null

    val minor = BigDecimal(cleaned.replace(",", "")).movePointRight(2)
    if (minor > BigDecimal.valueOf(MAX_MINOR)) return null
    return minor.longValueExact()
}

/**
 * Turns typed text into paise. Returns null unless it is a positive number with at most two
 * decimals. Commas ("1,500" or "1,00,000") are accepted.
 */
fun parseAmount(text: String): Long? = parseNumber(text)?.takeIf { it > 0 }

fun isCalculation(text: String): Boolean = OPERATORS.containsMatchIn(text)

/**
 * Like [parseAmount], but also works out sums such as "120+45" or "250×3−50".
 * Multiplication and division go first. The answer is rounded to whole paise.
 */
fun calculateAmount(text: String): Long? {
    if (!isCalculation(text)) return parseAmount(text)

    val numbers = text.split(OPERATORS).map { BigDecimal.valueOf(parseNumber(it) ?: return null, 2) }
    val operators = OPERATORS.findAll(text).map { it.value.single() }.toList()

    var total = BigDecimal.ZERO
    var term = numbers.first()
    var subtract = false
    operators.forEachIndexed { index, operator ->
        val next = numbers[index + 1]
        when (operator) {
            '*', '×' -> term = term.multiply(next, MathContext.DECIMAL128)
            '/', '÷' -> {
                if (next.signum() == 0) return null
                term = term.divide(next, MathContext.DECIMAL128)
            }
            else -> {
                total = if (subtract) total - term else total + term
                subtract = operator != '+'
                term = next
            }
        }
    }
    total = if (subtract) total - term else total + term

    val minor = total.movePointRight(2).setScale(0, RoundingMode.HALF_UP)
    if (minor.signum() <= 0 || minor > BigDecimal.valueOf(MAX_MINOR)) return null
    return minor.longValueExact()
}

/** Plain text for an editable field. */
fun amountToInput(minor: Long): String =
    BigDecimal.valueOf(minor, 2).stripTrailingZeros().toPlainString()

fun formatMoney(minor: Long): String =
    NumberFormat.getCurrencyInstance(INDIA).format(BigDecimal.valueOf(minor, 2))
