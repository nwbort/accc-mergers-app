package fyi.mergers.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * The JSON mergers.fyi publishes under /data/, field for field as the
 * generator (accc-mergers: scripts/generate/static_data/) writes it. Only what
 * the app shows is declared; everything else is ignored, so a new field on the
 * site never breaks the app.
 */
val MergersJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
}

@Serializable
data class Party(
    val name: String = "",
    val identifier_type: String? = null,
    val identifier: String? = null,
    val party_page: PartyPage? = null,
) {
    /** The site's tidied name where it has one: the register shouts in capitals. */
    val displayName: String get() = party_page?.name ?: name
}

/**
 * The names to show for [this] list of parties, each once. The register lists
 * a company under each of its entities and spellings, and those that share a
 * site page tidy to the same name.
 */
fun List<Party>.displayNames(): List<String> = displayParties().map { it.name }

/** A party as a merger's page lists it: its name, and its page on the site if it has one. */
data class PartyName(val name: String, val pageId: String?)

/**
 * As [displayNames], each with the id of its party page. Of the entities that
 * tidy to one name, the first with a page gives the link.
 */
fun List<Party>.displayParties(): List<PartyName> =
    map { PartyName(it.displayName.trim(), it.party_page?.id?.trim()?.ifEmpty { null }) }
        .filter { it.name.isNotEmpty() }
        .groupBy { it.name.lowercase() }
        .map { (_, same) -> same.first().copy(pageId = same.firstNotNullOfOrNull { it.pageId }) }

@Serializable
data class PartyPage(val id: String = "", val name: String = "")

@Serializable
data class AnzsicCode(val code: String = "", val name: String = "")

@Serializable
data class TribunalListing(
    val date: String? = null,
    val time: String? = null,
    val livestream_url: String? = null,
)

@Serializable
data class TribunalDocument(
    val date: String? = null,
    val description: String? = null,
    val filed_by: String? = null,
    val url: String? = null,
    val url_gh: String? = null,
)

@Serializable
data class AppealSummary(
    val tribunal_number: String? = null,
    val tribunal_url: String? = null,
    val appeal_type: String? = null,
    val appellant: String? = null,
    val status: String? = null,
    val outcome: String? = null,
    val effective_determination: String? = null,
    val effective_has_conditions: Boolean? = null,
    val filed_date: String? = null,
    val hearing_date: String? = null,
    val hearing_end_date: String? = null,
    val listings: List<TribunalListing> = emptyList(),
    val decision_due_date: String? = null,
    val extension_days: Int? = null,
    val concluded_date: String? = null,
    val documents: List<TribunalDocument> = emptyList(),
)

// ---- mergers/list.json ------------------------------------------------------

@Serializable
data class MergerList(val mergers: List<MergerSummary> = emptyList())

@Serializable
data class MergerSummary(
    val merger_id: String,
    val merger_name: String = "",
    val status: String? = null,
    val accc_determination: String? = null,
    val has_conditions: Boolean = false,
    val is_waiver: Boolean = false,
    val under_appeal: Boolean = false,
    val is_refiled: Boolean = false,
    val is_refiling: Boolean = false,
    val reached_phase_2: Boolean = false,
    val effective_notification_datetime: String? = null,
    val determination_publication_date: String? = null,
    val end_of_determination_period: String? = null,
    val latest_event_date: String? = null,
    val page_modified_datetime: String? = null,
    val stage: String? = null,
    val acquirers: List<Party> = emptyList(),
    val targets: List<Party> = emptyList(),
    val other_parties: List<Party> = emptyList(),
    val anzsic_codes: List<AnzsicCode> = emptyList(),
    val appeal: AppealSummary? = null,
)

// ---- mergers/{id}.json ------------------------------------------------------

@Serializable
data class MergerDetail(
    val merger_id: String,
    val merger_name: String = "",
    val url: String? = null,
    val status: String? = null,
    val stage: String? = null,
    val accc_determination: String? = null,
    val has_conditions: Boolean = false,
    val is_waiver: Boolean = false,
    val effective_notification_datetime: String? = null,
    val original_notification_datetime: String? = null,
    val end_of_determination_period: String? = null,
    val determination_publication_date: String? = null,
    val consultation_response_due_date: String? = null,
    val competition_concerns_notice_date: String? = null,
    val ceased_date: String? = null,
    val assessment_recommenced_date: String? = null,
    val phase_1_determination: String? = null,
    val phase_1_determination_date: String? = null,
    val phase_2_determination: String? = null,
    val phase_2_determination_date: String? = null,
    val public_benefit_application_date: String? = null,
    val public_benefit_in_progress: Boolean = false,
    val public_benefit_assessment_date: String? = null,
    val public_benefit_response_date: String? = null,
    val public_benefits_determination: String? = null,
    val public_benefits_determination_date: String? = null,
    val acquirers: List<Party> = emptyList(),
    val targets: List<Party> = emptyList(),
    val other_parties: List<Party> = emptyList(),
    val anzsic_codes: List<AnzsicCode> = emptyList(),
    val merger_description: String? = null,
    val events: List<MergerEvent> = emptyList(),
    val similar_mergers: List<SimilarMerger> = emptyList(),
    val same_party_mergers: List<SamePartyMerger> = emptyList(),
    val related_merger: RelatedMerger? = null,
    val comments: List<Comment> = emptyList(),
    val phase_1_estimate: Phase1Estimate? = null,
    val pre_notification_summary: PreNotificationSummary? = null,
    val under_appeal: Boolean = false,
    val appeal: AppealSummary? = null,
    val appeals: List<AppealSummary> = emptyList(),
    val under_judicial_review: Boolean = false,
    val judicial_reviews: List<JudicialReview> = emptyList(),
)

@Serializable
data class MergerEvent(
    val date: String? = null,
    val title: String? = null,
    val display_title: String? = null,
    val url: String? = null,
    val url_gh: String? = null,
    val phase: String? = null,
    val status: String? = null,
    val is_determination_event: Boolean = false,
    val is_questionnaire_event: Boolean = false,
    val is_appeal: Boolean = false,
    val appeal_base_title: String? = null,
    /** Dates the event carried before a re-upload re-dated it (the site's `previous_dates`). */
    val previous_dates: List<String> = emptyList(),
    val determination_table_content: List<TableItem> = emptyList(),
    val determination_statement_of_reasons: List<StatementBlock> = emptyList(),
)

@Serializable
data class TableItem(val item: String? = null, val details: String? = null)

/**
 * One block of a detailed determination's "Statement of reasons", as the
 * site's parser (scripts/parse/parse_determination.py) classifies it:
 * `heading`, `paragraph` (with an optional `number`), `bullet_list` (`items`
 * are strings, `sub_items` aligned with them) or `lettered_list` (`items` are
 * `{letter, text}` objects).
 */
@Serializable
data class StatementBlock(
    val type: String? = null,
    val text: String? = null,
    val number: String? = null,
    val items: List<JsonElement> = emptyList(),
    val sub_items: List<List<String>> = emptyList(),
)

@Serializable
data class SimilarMerger(
    val merger_id: String,
    val merger_name: String = "",
    val accc_determination: String? = null,
    val status: String? = null,
)

@Serializable
data class SamePartyMerger(
    val merger_id: String,
    val merger_name: String = "",
    val is_waiver: Boolean = false,
    val effective_notification_datetime: String? = null,
    val accc_determination: String? = null,
    val status: String? = null,
    val label: String? = null,
)

@Serializable
data class RelatedMerger(
    val merger_id: String? = null,
    val relationship: String? = null,
    val merger_name: String? = null,
    /** A pair's hand-written wording (related_mergers.json's from_label / to_label), over [RELATED_MERGER_LABELS]. */
    val label: String? = null,
) {
    /** What the link says, as the site's relatedMergerLabel (pages/MergerDetail.jsx). */
    val text: String
        get() = label?.takeIf { it.isNotBlank() }
            ?: RELATED_MERGER_LABELS[relationship]
            ?: RELATED_MERGER_LABELS.getValue("refiled_from")
}

/** The site's RELATED_MERGER_LABELS (pages/MergerDetail.jsx), by `relationship`: keep the two in step. */
val RELATED_MERGER_LABELS = mapOf(
    "refiled_as" to "Waiver declined – subsequently notified",
    "refiled_from" to "Originally filed as a waiver application",
    "suspended_refiled_as" to "Assessment suspended – subsequently refiled",
    "suspended_refiled_from" to "Refiled after an earlier assessment was suspended",
    "resubmitted_as" to "Subsequently resubmitted as a separate matter",
    "resubmitted_from" to "Resubmission of an earlier application",
)

@Serializable
data class Comment(val commentary: String = "", val date: String? = null, val author: String? = null)

/** The site's estimate of when pre-notification began ([PreNotification] words it). */
@Serializable
data class PreNotificationSummary(
    val kind: String? = null,
    val start_date: String? = null,
    val confidence: String? = null,
)

@Serializable
data class Phase1Estimate(
    val expected_business_days: Int? = null,
    val range_business_days: List<Int> = emptyList(),
    val sample_size: Int? = null,
)

@Serializable
data class JudicialReview(
    val case_number: String? = null,
    val case_url: String? = null,
    val applicant: String? = null,
    val filed_date: String? = null,
    val status: String? = null,
    val outcome: String? = null,
    val concluded_date: String? = null,
    val court: String? = null,
    val listings: List<CourtListing> = emptyList(),
)

@Serializable
data class CourtListing(
    val date: String? = null,
    val time: String? = null,
    val reason: String? = null,
    val location: String? = null,
    val outcome: String? = null,
    val hearing: Boolean = false,
)

// ---- stats.json -------------------------------------------------------------

@Serializable
data class Stats(
    val total_mergers: Int = 0,
    val total_waivers: Int = 0,
    val by_status: Map<String, Int> = emptyMap(),
    val by_determination: Map<String, Int> = emptyMap(),
    val by_phase_2_determination: Map<String, Int> = emptyMap(),
    val by_waiver_determination: Map<String, Int> = emptyMap(),
    val phase_duration: Durations = Durations(),
    val waiver_duration: Durations = Durations(),
    val recent_mergers: List<RecentMerger> = emptyList(),
    val recent_determinations: List<RecentDetermination> = emptyList(),
)

@Serializable
data class Durations(
    val average_days: Double? = null,
    val median_days: Double? = null,
    val average_business_days: Double? = null,
    val median_business_days: Double? = null,
    val percentiles: Map<String, Percentile> = emptyMap(),
)

@Serializable
data class Percentile(val count: Int = 0, val percentage: Double = 0.0)

@Serializable
data class RecentMerger(
    val merger_id: String,
    val merger_name: String = "",
    val status: String? = null,
    val accc_determination: String? = null,
    val effective_notification_datetime: String? = null,
    val is_waiver: Boolean = false,
)

@Serializable
data class RecentDetermination(
    val merger_id: String,
    val merger_name: String = "",
    val determination: String? = null,
    val determination_date: String? = null,
    val determination_type: String? = null,
    val is_waiver: Boolean = false,
    val stage: String? = null,
    val has_conditions: Boolean = false,
    val appeal: AppealSummary? = null,
)

// ---- analysis.json (only current_status, the /current-status page) --------

@Serializable
data class Analysis(val current_status: CurrentStatus? = null)

/**
 * The site's /current-status: decision times over the matters decided in the
 * last 30 and 90 days, against the all-time medians, and month by month.
 */
@Serializable
data class CurrentStatus(
    val as_at: String? = null,
    val windows: List<StatusWindow> = emptyList(),
    val pre_notification: PreNotificationWindows? = null,
    val monthly: MonthlyDecisionTimes? = null,
) {
    /** The window of [days], else the first. */
    fun window(days: Int): StatusWindow? = windows.firstOrNull { it.days == days } ?: windows.firstOrNull()

    /** Business days spent in pre-notification by the notifications filed in the window of [days]. */
    fun preNotification(days: Int): WindowDurations? = pre_notification?.windows?.firstOrNull { it.days == days }
}

/** Decision times for the matters decided in the last [days] days. */
@Serializable
data class StatusWindow(
    val days: Int = 0,
    val notifications_filed: Int? = null,
    val notifications: WindowDurations = WindowDurations(),
    val waivers: WindowDurations = WindowDurations(),
    val phase_1_speed: Phase1Speed? = null,
    val determinations: WindowDeterminations? = null,
)

/**
 * Business days; [median_delta] is against the all-time median (positive is
 * slower). [duration_histogram] is business days → matters decided in exactly
 * that many, which the duration curve is drawn from.
 */
@Serializable
data class WindowDurations(
    val days: Int = 0,
    val median: Double? = null,
    val average: Double? = null,
    val p90: Int? = null,
    val count: Int = 0,
    val median_delta: Double? = null,
    val duration_histogram: Map<String, Int> = emptyMap(),
)

@Serializable
data class PreNotificationWindows(val windows: List<WindowDurations> = emptyList())

/** How many phase 1 reviews in the window concluded by business day 15, 20 and 30. */
@Serializable
data class Phase1Speed(
    val day15: SpeedShare = SpeedShare(),
    val day20: SpeedShare = SpeedShare(),
    val day30: SpeedShare = SpeedShare(),
)

@Serializable
data class SpeedShare(val count: Int = 0, val percentage: Double = 0.0)

/** Outcome → count, for what was decided in the window. */
@Serializable
data class WindowDeterminations(
    val phase_1: Map<String, Int> = emptyMap(),
    val phase_2: Map<String, Int> = emptyMap(),
    val waivers: Map<String, Int> = emptyMap(),
)

/**
 * By decision month ("2026-03"), index for index: the median business days
 * notifications and waivers took, and the notifications still open at each
 * month's end.
 */
@Serializable
data class MonthlyDecisionTimes(
    val labels: List<String> = emptyList(),
    val notifications: List<MonthMedian?> = emptyList(),
    val waivers: List<MonthMedian?> = emptyList(),
    val open_caseload: List<Int?> = emptyList(),
)

@Serializable
data class MonthMedian(val median: Double? = null, val average: Double? = null, val count: Int = 0)

// ---- upcoming-events.json ---------------------------------------------------

@Serializable
data class UpcomingEvents(val events: List<UpcomingEvent> = emptyList())

@Serializable
data class UpcomingEvent(
    val type: String? = null,
    val event_type_display: String? = null,
    val date: String? = null,
    val end_date: String? = null,
    val time: String? = null,
    val livestream_url: String? = null,
    val merger_id: String = "",
    val merger_name: String = "",
    val stage: String? = null,
    val is_waiver: Boolean = false,
)

// ---- recent-events.json --------------------------------------------------

@Serializable
data class RecentEvents(val events: List<RecentEvent> = emptyList())

/** One register event from the last two weeks; [type] is the site's classify() (recent_events.py). */
@Serializable
data class RecentEvent(
    val type: String? = null,
    val title: String? = null,
    val date: String? = null,
    val merger_id: String = "",
    val merger_name: String = "",
    val stage: String? = null,
    val is_waiver: Boolean = false,
)

// ---- phase2.json (only which matters are current) ---------------------------

@Serializable
data class Phase2Feed(val current: List<Phase2Matter> = emptyList())

@Serializable
data class Phase2Matter(val merger_id: String? = null)

// ---- digest.json (the weekly digest, /digest) -------------------------------

/**
 * The weekly digest (scripts/generate/generate_weekly_digest.py), written each
 * Sunday for the Monday to Sunday just gone. Each list is one bucket of the
 * week; see [DigestSection] for how the site lays them out.
 */
@Serializable
data class Digest(
    val generated_at: String? = null,
    val period_start: String? = null,
    val period_end: String? = null,
    val deals_decided_by_tribunal: List<DigestMerger> = emptyList(),
    val new_deals_notified: List<DigestMerger> = emptyList(),
    val deals_cleared: List<DigestMerger> = emptyList(),
    val deals_referred_to_phase_2: List<DigestMerger> = emptyList(),
    val deals_to_public_benefit: List<DigestMerger> = emptyList(),
    val deals_declined: List<DigestMerger> = emptyList(),
    val deals_assessment_ceased: List<DigestMerger> = emptyList(),
    val deals_appealed_to_tribunal: List<DigestMerger> = emptyList(),
    val ongoing_phase_1: List<DigestMerger> = emptyList(),
    val ongoing_phase_2: List<DigestMerger> = emptyList(),
    val ongoing_public_benefit: List<DigestMerger> = emptyList(),
    val ongoing_tribunal_appeals: List<DigestMerger> = emptyList(),
)

/** A merger in the digest: create_merger_summary's fields. [events] are only its determination documents. */
@Serializable
data class DigestMerger(
    val merger_id: String,
    val merger_name: String = "",
    val effective_notification_datetime: String? = null,
    val determination_publication_date: String? = null,
    val end_of_determination_period: String? = null,
    val accc_determination: String? = null,
    val has_conditions: Boolean = false,
    val stage: String? = null,
    val is_waiver: Boolean = false,
    val phase_1_determination: String? = null,
    val phase_1_determination_date: String? = null,
    val phase_2_determination: String? = null,
    val public_benefit_application_date: String? = null,
    val ceased_date: String? = null,
    val merger_description: String? = null,
    val events: List<MergerEvent> = emptyList(),
    val appeal: AppealSummary? = null,
)
