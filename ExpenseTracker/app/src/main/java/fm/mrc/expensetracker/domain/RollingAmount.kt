package fm.mrc.expensetracker.domain

import kotlin.math.roundToLong

/**
 * The amount to show part of the way through a counting animation. Only the step between the
 * two amounts is scaled, and the end is returned exactly, so the final figure is never rounded.
 */
fun rollingAmount(from: Long, to: Long, fraction: Float): Long =
    if (fraction >= 1f) to else from + ((to - from) * fraction.toDouble()).roundToLong()
