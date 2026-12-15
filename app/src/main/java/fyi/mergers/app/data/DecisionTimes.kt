package fyi.mergers.app.data

/**
 * The arithmetic behind the decision-times screen's charts, ports of the
 * site's `utils/durationEcdf.js` and `utils/dates.js` `trailingMonths`, and
 * its `constants/statutoryDeadlines.js`.
 */
object DecisionTimes {

    /** Business days the ACCC has for a phase 1 review. */
    const val PHASE_1_DEADLINE_BD = 30

    /** Business days the ACCC has to decide a waiver application. */
    const val WAIVER_DEADLINE_BD = 25

    /** Before 2026, notifying was voluntary: a handful of matters and no waivers. */
    const val MANDATORY_REGIME_START = "2026-01"

    /** This month and the twelve before it, as the site's trend chart. */
    const val TRAILING_MONTHS = 13

    /**
     * One step of a "share concluded by day N" curve: [share] percent of the
     * window's [total] matters ([count] of them) took [day] business days or fewer.
     */
    data class Step(val day: Int, val share: Double, val count: Int, val total: Int)

    /**
     * The curve over a window's `duration_histogram` (business days → matters
     * decided in exactly that many), from the origin, one step per distinct
     * duration. Empty when there's nothing to draw.
     */
    fun curve(histogram: Map<String, Int>): List<Step> {
        val byDay = sortedMapOf<Int, Int>()
        histogram.forEach { (k, n) -> k.toIntOrNull()?.let { byDay[it] = (byDay[it] ?: 0) + n } }
        val total = byDay.values.sum()
        if (total == 0) return emptyList()
        var cumulative = 0
        return listOf(Step(0, 0.0, 0, total)) + byDay.map { (day, n) ->
            cumulative += n
            Step(day, Math.round(cumulative * 1000.0 / total) / 10.0, cumulative, total)
        }
    }

    /** The step in force at [day]: the last one at or before it (the curve holds flat between steps). */
    fun at(curve: List<Step>, day: Int): Step? = curve.lastOrNull { it.day <= day }

    /** One decision month of the trend chart. */
    data class Month(
        val label: String,
        val notifications: MonthMedian,
        val waivers: MonthMedian,
        val caseload: Int?,
    )

    /**
     * The trend chart's months: the last [TRAILING_MONTHS] of the series, from
     * the mandatory regime on, leaving out any month the series has no entry for.
     */
    fun months(monthly: MonthlyDecisionTimes?): List<Month> {
        val labels = monthly?.labels.orEmpty()
        if (labels.isEmpty()) return emptyList()
        return labels.indices
            .mapNotNull { i ->
                val n = monthly!!.notifications.getOrNull(i) ?: return@mapNotNull null
                val w = monthly.waivers.getOrNull(i) ?: return@mapNotNull null
                Month(labels[i], n, w, monthly.open_caseload.getOrNull(i))
            }
            .filter { it.label >= trailingStart(labels.last()) && it.label >= MANDATORY_REGIME_START }
    }

    /** The first month of the [TRAILING_MONTHS] ending at [last] ("2026-12" → "2025-12"). */
    private fun trailingStart(last: String): String {
        val (y, m) = last.split('-').map { it.toInt() }
        val index = y * 12 + (m - 1) - (TRAILING_MONTHS - 1)
        return "%d-%02d".format(index / 12, index % 12 + 1)
    }

    /** Phase 2 outcomes in the site's order (PHASE_2_OUTCOME_ORDER); any other follows. */
    private val PHASE_2_ORDER = listOf(
        Status.APPROVED, Status.APPROVED_WITH_CONDITIONS, Status.NOT_OPPOSED,
        Status.NOT_APPROVED, Status.DECLINED, Status.ASSESSMENT_CEASED,
    )

    /** A determinations map in the order the site charts it, dropping outcomes with none. */
    fun phase2Order(counts: Map<String, Int>): List<Pair<String, Int>> =
        (PHASE_2_ORDER.filter { (counts[it] ?: 0) > 0 } + counts.keys.filter { it !in PHASE_2_ORDER && (counts[it] ?: 0) > 0 })
            .map { it to counts.getValue(it) }

    /** Waivers: approved, then not approved, as the site. */
    fun waiverOrder(counts: Map<String, Int>): List<Pair<String, Int>> =
        listOf(Status.APPROVED, Status.NOT_APPROVED).filter { (counts[it] ?: 0) > 0 }.map { it to counts.getValue(it) }

    /** Phase 1 determinations as the site lists them: as published. */
    fun phase1Order(counts: Map<String, Int>): List<Pair<String, Int>> = counts.filterValues { it > 0 }.toList()
}
