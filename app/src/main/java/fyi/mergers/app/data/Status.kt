package fyi.mergers.app.data

/** The standing determination after any concluded Tribunal appeal (resolveEffectiveDetermination). */
data class EffectiveDetermination(
    val determination: String?,
    val appealSuffix: String?,
    /** Non-null when a concluded Tribunal review decided conditions itself. */
    val conditions: Boolean? = null,
)

/** The Tribunal's decision on a matter, or null while live, withdrawn, or absent. */
data class TribunalDecision(val outcome: String, val date: String?)

/**
 * The register's status, determination and phase labels, and how a matter's
 * outcome is read out of them. A port of the site's
 * frontend/src/constants/mergerStatus.js, constants/appeal.js and
 * utils/mergerOutcome.js, so the app and the site never disagree about what a
 * matter's outcome is.
 */
object Status {
    const val UNDER_ASSESSMENT = "Under assessment"
    const val ASSESSMENT_SUSPENDED = "Assessment suspended"
    const val ASSESSMENT_COMPLETED = "Assessment completed"
    const val ASSESSMENT_CEASED = "Assessment ceased"
    const val APPROVED = "Approved"
    const val NOT_APPROVED = "Not approved"
    const val DECLINED = "Declined"
    const val NOT_OPPOSED = "Not opposed"
    const val REFERRED_TO_PHASE_2 = "Referred to phase 2"
    const val APPROVED_WITH_CONDITIONS = "Approved with conditions"

    private val DECIDED = setOf(APPROVED, NOT_APPROVED, NOT_OPPOSED, DECLINED)

    private val APPEAL_SUFFIX = mapOf(
        "affirmed" to "confirmed on appeal",
        "dismissed" to "confirmed on appeal",
        "withdrawn" to "appeal withdrawn",
        "set_aside" to "on appeal",
        "varied" to "varied on appeal",
    )

    private val APPEAL_OUTCOME_LABELS = mapOf(
        "affirmed" to "ACCC decision affirmed",
        "set_aside" to "ACCC decision set aside",
        "varied" to "ACCC decision varied",
        "withdrawn" to "Appeal withdrawn",
        "dismissed" to "Appeal dismissed",
    )

    /** Human-readable Tribunal outcome label (APPEAL_OUTCOME_LABELS in constants/appeal.js). */
    fun appealOutcomeLabel(outcome: String?): String? = outcome?.let { APPEAL_OUTCOME_LABELS[it] }

    /** The determination that now stands, after any concluded Tribunal appeal. */
    fun effectiveDetermination(determination: String?, appeal: AppealSummary?): EffectiveDetermination {
        val concluded = appeal?.takeIf { it.status == "concluded" }
        return EffectiveDetermination(
            determination = concluded?.effective_determination ?: determination,
            appealSuffix = concluded?.outcome?.let { APPEAL_SUFFIX[it] },
            conditions = concluded?.effective_has_conditions,
        )
    }

    /** What the status badge shows on a list entry, and what the status filter matches. */
    fun displayed(determination: String?, status: String?): String = determination ?: status ?: "Unknown"

    fun isPublicBenefitStage(stage: String?) = stage?.lowercase()?.contains("public benefit") == true
}

/** The fields the outcome logic reads, common to a list entry and a detail file. */
data class OutcomeInput(
    val status: String?,
    val determination: String?,
    val hasConditions: Boolean,
    val isWaiver: Boolean,
    val stage: String?,
    val appeal: AppealSummary?,
    val underAppeal: Boolean,
    val underJudicialReview: Boolean = false,
    val publicBenefitsDetermination: String? = null,
)

fun MergerDetail.outcomeInput() = OutcomeInput(
    status, accc_determination, has_conditions, is_waiver, stage, appeal, under_appeal,
    under_judicial_review, public_benefits_determination,
)

fun MergerSummary.outcomeInput() = OutcomeInput(
    status, accc_determination, has_conditions, is_waiver, stage, appeal, under_appeal,
)

/**
 * Whether a list entry wears the Re-filed pill (showsRefiledPill in
 * utils/mergerListView.js): a matter later re-filed (is_refiled), or one that
 * is itself a re-file (is_refiling) while it is under assessment.
 */
fun MergerSummary.showsRefiledPill(): Boolean =
    is_refiled || (is_refiling && status == Status.UNDER_ASSESSMENT)

/** The header line: what the matter is carrying, and whether it has finished. */
data class HeaderStatus(val label: String, val appealSuffix: String?, val decided: Boolean)

fun OutcomeInput.headerStatus(): HeaderStatus? {
    val ceased = status == Status.ASSESSMENT_CEASED
    val (determination, suffix, _) = Status.effectiveDetermination(determination, appeal)
    if (status == Status.ASSESSMENT_COMPLETED || ceased) {
        if (determination != null && determination in setOf(
                Status.APPROVED, Status.NOT_APPROVED, Status.NOT_OPPOSED, Status.DECLINED,
            )
        ) return HeaderStatus(determination, suffix, true)
        if (ceased) return HeaderStatus(Status.ASSESSMENT_CEASED, suffix, true)
    }
    val label = determination ?: status ?: return null
    return HeaderStatus(label, null, false)
}

/**
 * Whether [outcome], the one now standing, is a clearance with conditions.
 * A concluded Tribunal review that settled the conditions itself speaks for
 * them; otherwise the ACCC's own flag does, on its own clearance.
 */
fun OutcomeInput.isConditionalOutcome(outcome: String?): Boolean {
    if (outcome != Status.APPROVED) return false
    val (_, _, conditions) = Status.effectiveDetermination(determination, appeal)
    return conditions ?: (hasConditions && determination == Status.APPROVED)
}

/**
 * The Tribunal's decision on a matter, or null while a review is live, for one
 * withdrawn (which decides nothing) and without one. Port of getTribunalDecision
 * in utils/mergerOutcome.js.
 */
fun MergerDetail.tribunalDecision(): TribunalDecision? {
    val a = appeal ?: return null
    if (a.status != "concluded" || a.outcome.isNullOrBlank() || a.outcome == "withdrawn") return null
    val stands = a.effective_determination
    val outcome = if (!stands.isNullOrBlank()) {
        val cond = if (outcomeInput().isConditionalOutcome(stands)) " with conditions" else ""
        "$stands$cond"
    } else {
        Status.appealOutcomeLabel(a.outcome)
    }
    return outcome?.let { TribunalDecision(it, a.concluded_date) }
}

/** "Approved with conditions", "Not approved · confirmed on appeal". */
fun OutcomeInput.outcomeText(): String? {
    val h = headerStatus() ?: return null
    val conditions = isConditionalOutcome(h.label)
    return buildString {
        append(h.label)
        if (conditions) append(" with conditions")
        if (publicBenefitsDetermination != null) append(" · after public benefit review")
        h.appealSuffix?.let { append(" · ").append(it) }
    }
}

/** "Phase 1", "Phase 2", "Public benefits", or null where the line already says it. */
fun OutcomeInput.stageLabel(): String? {
    val s = stage ?: return null
    if (isWaiver || s.startsWith("Waiver")) return null
    if (publicBenefitsDetermination != null) return null
    val short = if (Status.isPublicBenefitStage(s)) "Public benefits" else s.split(" - ").first().trim()
    val label = headerStatus()?.label.orEmpty()
    if (label.lowercase().contains(short.lowercase())) return null
    return short
}

/** Phase and status as one phrase, for notifications and sharing. */
fun OutcomeInput.phaseStatus(): String? {
    val outcome = outcomeText() ?: return null
    val phase = if (isWaiver) "Waiver" else stageLabel()
    val status = if (phase != null) "$phase ${outcome.replaceFirstChar { it.lowercase() }}" else outcome
    return listOfNotNull(
        status,
        "Under appeal".takeIf { underAppeal },
        "Under judicial review".takeIf { underJudicialReview },
    ).joinToString(" · ")
}

// ---- determination & Tribunal decision documents (utils/mergerOutcome.js) ---

private fun latestMatchingEvent(events: List<MergerEvent>, predicate: (MergerEvent) -> Boolean): MergerEvent? =
    events.filter(predicate).maxByOrNull { it.date.orEmpty() }

/**
 * The document that carries the ACCC's reasons: a Phase 2 matter publishes a
 * separate statement of reasons, everything else puts them in the
 * determination itself. Tribunal documents share the timeline and can be
 * titled the same way, so they are left out.
 */
fun MergerDetail.determinationDocUrl(): String? {
    val acccEvents = events.filter { !it.is_appeal }
    if (phase_2_determination != null) {
        val statement = latestMatchingEvent(acccEvents) { e ->
            !e.url_gh.isNullOrBlank() && e.title?.contains("statement of reasons", ignoreCase = true) == true
        }
        if (statement != null) return documentUrl(statement.url_gh, null)
    }
    val det = latestMatchingEvent(acccEvents) { it.is_determination_event } ?: return null
    return documentUrl(det.url_gh, null)
}

/**
 * The same for the Phase 2 determination in particular, which on a matter that
 * went on to the public benefit phase is not the latest one.
 */
fun MergerDetail.phase2DeterminationDocUrl(): String? {
    if (phase_2_determination == null) return null
    val applied = public_benefit_application_date
    val scoped = events.filter { e ->
        e.phase != "Public benefit" && !(applied != null && (e.date ?: "") > applied)
    }
    return copy(events = scoped).determinationDocUrl()
}

private val decisionWord = Regex("""\b(determination|decision|reasons|judgment)\b""", RegexOption.IGNORE_CASE)
private val summaryWord = Regex("""\bsummary\b""", RegexOption.IGNORE_CASE)
private val reasonsWord = Regex("""\breasons\b""", RegexOption.IGNORE_CASE)
private val tribunalIssuer = Regex("""^[\s\-–—]*$|tribunal""", RegexOption.IGNORE_CASE)

/**
 * How well a Tribunal document answers "what did it decide, and why?": its full
 * reasons, then the summary handed down while those are cleared for publication,
 * then the bare determination, which is only the orders. 0 isn't a decision.
 */
private fun decisionDocumentRank(description: String?): Int {
    val d = description.orEmpty()
    if (!decisionWord.containsMatchIn(d)) return 0
    if (summaryWord.containsMatchIn(d)) return 2
    return if (reasonsWord.containsMatchIn(d)) 3 else 1
}

/**
 * The Tribunal's decision document on one of its matters (an entry of
 * [MergerDetail.appeals]), or null while there isn't one. Links the summary
 * until the full reasons are published, then those. Only documents from the day
 * the matter concluded count, since interlocutory rulings can also be titled
 * "Determination".
 */
fun AppealSummary.tribunalDecisionDocUrl(): String? {
    if (status != "concluded" || concluded_date.isNullOrBlank() || outcome == "withdrawn") return null
    val concluded = concluded_date.take(10)
    data class Candidate(val url: String, val date: String, val rank: Int)
    val best = documents.mapNotNull { doc ->
        val resolved = documentUrl(doc.url_gh, doc.url) ?: return@mapNotNull null
        val rank = if (tribunalIssuer.containsMatchIn(doc.filed_by.orEmpty())) {
            decisionDocumentRank(doc.description)
        } else 0
        val day = doc.date.orEmpty().take(10)
        if (rank == 0 || day < concluded) return@mapNotNull null
        Candidate(resolved, day, rank)
    }.sortedWith(compareByDescending<Candidate> { it.rank }.thenBy { it.date }).firstOrNull()
    return best?.url
}

/**
 * The document behind [tribunalDecision]: with several matters, one that
 * reached the outcome the merger-level [MergerDetail.appeal] summary reports.
 */
fun MergerDetail.tribunalDecisionDocUrl(): String? {
    if (tribunalDecision() == null) return null
    val expectedOutcome = appeal?.outcome
    for (a in appeals) {
        if (a.outcome == expectedOutcome) {
            a.tribunalDecisionDocUrl()?.let { return it }
        }
    }
    return null
}

/** The merger list's phase filter, as on the site (utils/mergerFilters.js). */
enum class PhaseFilter(val label: String, val test: (MergerSummary) -> Boolean) {
    PHASE_1("Phase 1", { it.stage?.contains("Phase 1") == true }),
    PHASE_2("Phase 2", { it.reached_phase_2 || it.stage?.contains("Phase 2") == true }),
    PUBLIC_BENEFIT("Public benefit", { Status.isPublicBenefitStage(it.stage) }),
    WAIVERS("Waivers", { it.is_waiver }),
}

/** The merger list's sort orders, as on the site (utils/mergerSort.js). */
enum class SortOrder(val label: String) {
    UPDATED("Last updated"),
    NOTIFIED("Notification date"),
    DETERMINED("Determination date"),
    NAME("Merger name"),
}

fun List<MergerSummary>.sortedBy(order: SortOrder): List<MergerSummary> = when (order) {
    // The ACCC stamps every event at a nominal midday, so a day's updates tie
    // on date; the page's own modified time is the real order within a day.
    SortOrder.UPDATED -> sortedWith(
        compareByDescending<MergerSummary> { it.latest_event_date?.take(10) ?: "" }
            .thenByDescending { modifiedInstant(it) },
    )
    SortOrder.NOTIFIED -> sortedByDescending { it.effective_notification_datetime ?: "" }
    SortOrder.DETERMINED -> sortedByDescending { it.determination_publication_date ?: "" }
    SortOrder.NAME -> sortedBy { it.merger_name.lowercase() }
}

private const val OFF_REGISTER_MARGIN_MS = 48 * 60 * 60 * 1000L

/**
 * Where a merger sits among a day's updates. A page last modified well before
 * the latest event isn't where that event came from: it is a Tribunal or Federal
 * Court one, which never touches the ACCC's page, so the matter leads its day
 * rather than trailing it. The margin leaves alone a page published the evening
 * before the event's date (modifiedMs in the site's utils/mergerSort.js).
 */
private fun modifiedInstant(m: MergerSummary): Long {
    val modified = epochMillis(m.page_modified_datetime) ?: return 0L
    val event = epochMillis(m.latest_event_date) ?: return modified
    return if (modified < event - OFF_REGISTER_MARGIN_MS) Long.MAX_VALUE else modified
}

private fun epochMillis(value: String?): Long? =
    value?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }
