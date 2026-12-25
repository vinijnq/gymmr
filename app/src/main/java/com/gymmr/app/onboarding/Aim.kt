package com.gymmr.app.onboarding

import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Goal
import com.gymmr.app.athlete.Number
import com.gymmr.app.athlete.Profile
import kotlin.math.ceil

/**
 * Where a weight can go from here, and how long a healthy pace takes to get there.
 *
 * @param from the weight today.
 * @param start the target to suggest first.
 */
internal class Aim(val from: Double, val range: ClosedFloatingPointRange<Double>, val start: Double, val losing: Boolean) {

    /** Weeks to reach [target] losing 0.7% of the weight a week, or gaining 0.25%, which is mostly muscle. */
    fun months(target: Double): Int {
        val change = if (losing) from - target else target - from
        val perWeek = from * if (losing) 0.007 else 0.0025
        return ceil(change / perWeek / WEEKS_IN_A_MONTH).toInt().coerceIn(1, MAX_MONTHS)
    }

    companion object {
        private const val WEEKS_IN_A_MONTH = 4.345
        const val MAX_MONTHS = 36

        /** Null when there is no healthy way to go. Below a body mass index of 18.5 nobody gets help going down. */
        fun of(profile: Profile): Aim? {
            val from = profile[Fields.Weight] ?: return null
            val height = (profile[Fields.Height] ?: return null) / 100
            val goals = profile[Fields.Goals].orEmpty()
            val losing = goals.firstOrNull { it == Goal.LoseFat || it == Goal.GainMuscle } == Goal.LoseFat
            val kind = Fields.TargetWeight.kind as Number
            val lightest = ceil(19.0 * height * height * 2) / 2
            val range = if (losing) maxOf(lightest, from * 0.7)..(from - 1) else (from + 1)..minOf(from * 1.25, 250.0)
            if (range.start >= range.endInclusive) return null
            // An underweight person gaining is good news, and one losing has no range to begin with.
            return Aim(from, kind.snap(range.start)..kind.snap(range.endInclusive), kind.snap(from * if (losing) 0.92 else 1.05).coerceIn(range), losing)
        }
    }
}
