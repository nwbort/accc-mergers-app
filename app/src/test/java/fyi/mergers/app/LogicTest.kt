package fyi.mergers.app

import fyi.mergers.app.data.Dates
import fyi.mergers.app.ui.Route
import fyi.mergers.app.ui.pageUrl
import fyi.mergers.app.data.DecisionTimes
import fyi.mergers.app.data.MonthMedian
import fyi.mergers.app.data.MonthlyDecisionTimes
import fyi.mergers.app.data.Digest
import fyi.mergers.app.data.DigestMerger
import fyi.mergers.app.data.DigestSection
import fyi.mergers.app.data.Digests
import fyi.mergers.app.data.UpcomingEvents
import fyi.mergers.app.widget.EventKind
import fyi.mergers.app.widget.Upcoming
import fyi.mergers.app.widget.UpcomingConfig
import fyi.mergers.app.widget.UpcomingRow
import java.time.Clock
import java.time.Instant
import fyi.mergers.app.data.IndustryDivisionFile
import fyi.mergers.app.data.IndustryDivisions
import fyi.mergers.app.data.IndustryIndex
import fyi.mergers.app.data.IndustryMerger
import fyi.mergers.app.data.IndustryPhase
import fyi.mergers.app.data.Manifest
import fyi.mergers.app.data.ManifestHash
import fyi.mergers.app.data.MergerEvent
import fyi.mergers.app.data.Reasons
import fyi.mergers.app.data.RecentEventDays
import fyi.mergers.app.data.RecentEventType
import fyi.mergers.app.data.RecentEvents
import fyi.mergers.app.data.StatementBlock
import fyi.mergers.app.data.TableItem
import fyi.mergers.app.data.MergerDetail
import fyi.mergers.app.data.MergerIds
import fyi.mergers.app.data.MergerList
import fyi.mergers.app.data.MergersJson
import fyi.mergers.app.data.SortOrder
import fyi.mergers.app.data.Status
import fyi.mergers.app.data.documentUrl
import fyi.mergers.app.data.headerStatus
import fyi.mergers.app.data.node
import fyi.mergers.app.data.outcomeInput
import fyi.mergers.app.data.outcomeText
import fyi.mergers.app.data.phaseStatus
import fyi.mergers.app.data.sortedBy
import fyi.mergers.app.notify.Push
import fyi.mergers.app.notify.Wording
import fyi.mergers.app.tracking.FollowedIndustry
import fyi.mergers.app.tracking.TrackedEvents
import fyi.mergers.app.tracking.TrackingState
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import fyi.mergers.app.data.AppealSummary
import fyi.mergers.app.data.CourtListing
import fyi.mergers.app.data.JudicialReview
import fyi.mergers.app.data.matching
import fyi.mergers.app.data.IndustryEntry
import fyi.mergers.app.data.IndustryMatterType
import fyi.mergers.app.data.MergerSummary
import fyi.mergers.app.data.RelatedMerger
import fyi.mergers.app.data.TribunalDocument
import fyi.mergers.app.data.TribunalListing
import fyi.mergers.app.data.UpcomingEvent
import fyi.mergers.app.data.determinationDocUrl
import fyi.mergers.app.data.displayNames
import fyi.mergers.app.data.displayParties
import fyi.mergers.app.data.PartyName
import fyi.mergers.app.data.PartyShardFile
import fyi.mergers.app.data.PartyShards
import fyi.mergers.app.data.PreNotification
import fyi.mergers.app.data.PreNotificationSummary
import fyi.mergers.app.data.PartyPage
import fyi.mergers.app.data.Party
import fyi.mergers.app.data.phase2DeterminationDocUrl
import fyi.mergers.app.data.showsRefiledPill
import fyi.mergers.app.data.tribunalDecision
import fyi.mergers.app.data.tribunalDecisionDocUrl
import fyi.mergers.app.notify.Notifier

/** The rules ported from the site, checked against the real data snapshot. */
class LogicTest {
    @Before
    fun pin() = Fixtures.pinToday()

    private fun detail(id: String): MergerDetail =
        MergersJson.decodeFromString(MergerDetail.serializer(), Fixtures.read("mergers/$id.json")!!)

    @Test
    fun every_fixture_parses() {
        val list = MergersJson.decodeFromString(MergerList.serializer(), Fixtures.read("mergers/list.json")!!)
        assertEquals(40, list.mergers.size)
        listOf("MN-01016", "MN-01068", "MN-20046", "MN-01072", "MN-65005", "WA-01087", "MN-20013").forEach {
            assertEquals(it, detail(it).merger_id)
        }
    }

    @Test
    fun outcome_reads_as_on_the_site() {
        val approved = detail("MN-01016").outcomeInput()
        assertEquals(Status.APPROVED, approved.headerStatus()!!.label)
        assertTrue(approved.headerStatus()!!.decided)
        assertEquals("Phase 1 approved", approved.phaseStatus())

        val live = detail("MN-20046").outcomeInput()
        assertFalse(live.headerStatus()!!.decided)
        assertEquals(Status.UNDER_ASSESSMENT, live.outcomeText())
        assertEquals("Phase 1 under assessment", live.phaseStatus())

        val coles = detail("MN-01068").outcomeInput()
        assertEquals("Phase 2 not approved · Under appeal", coles.phaseStatus())

        assertEquals("Waiver not approved", detail("WA-01087").outcomeInput().phaseStatus())
    }

    @Test
    fun event_keys_match_the_sites() {
        val m = detail("MN-01016")
        val e = TrackedEvents.timeline(m).first { it.title.startsWith("Phase 1") }
        // TrackingContext.jsx: `${merger_id}_${date}_${display_title}`
        assertEquals("MN-01016_2025-09-05T12:00:00Z_Phase 1 - initial assessment determination: Approved", e.key)

        // Tribunal documents are keyed by their link, not their editable title.
        val appealDoc = TrackedEvents.timeline(detail("MN-01068")).first { it.key.contains("_appeal_") }
        assertTrue(appealDoc.key.contains("competitiontribunal.gov.au"))
    }

    @Test
    fun upcoming_deadlines_come_from_the_detail_file() {
        val live = TrackedEvents.upcoming(detail("MN-20046")).map { it.title to it.date!!.take(10) }
        assertEquals(
            listOf("Determination due" to "2026-12-18", "Consultation responses due" to "2026-11-13"),
            live,
        )
        // Decided: nothing due, except the Tribunal hearing on a live appeal.
        assertTrue(TrackedEvents.upcoming(detail("MN-01016")).isEmpty())
        assertEquals(listOf("Tribunal hearing"), TrackedEvents.upcoming(detail("MN-01068")).map { it.title })
    }

    @Test
    fun recent_events_list_as_on_the_site() {
        val all = MergersJson.decodeFromString(RecentEvents.serializer(), Fixtures.read("recent-events.json")!!).events
        val days = RecentEventDays.of(all)
        // Newest day first; days with nothing shown are left out.
        assertEquals(
            listOf("2026-11-05", "2026-11-04", "2026-11-02", "2026-10-29", "2026-10-25"),
            days.map { it.first },
        )
        // What the dashboard's own cards already list, and routine phase 1
        // consultations, are left out, as on the site.
        val shown = days.flatMap { it.second }
        assertTrue(all.any { it.type == "phase_1_determination" } && all.any { it.type == "questionnaire" })
        assertTrue(shown.none { it.type in setOf("notified", "questionnaire", "phase_1_determination", "waiver_determination") })
        // Within a day, the most significant first, then by matter.
        assertEquals(
            listOf("remedy_offer", "remedy_questionnaire", "materially_incomplete", "timeline_extension", "timeline_extension"),
            days.first { it.first == "2026-11-04" }.second.map { it.type },
        )
        // A type the app doesn't know yet reads as Other, and is shown.
        assertEquals(RecentEventType.OTHER, RecentEventType.of("something_new"))
        assertTrue(RecentEventType.of("something_new").shown)
    }

    @Test
    fun a_re_dated_re_upload_is_not_news_again() {
        // MN-75031: the ACCC re-uploaded the remedy offer and the site re-dated
        // it from 30 to 26 November, keeping the old date in previous_dates.
        val remedy = MergerEvent(
            date = "2026-11-26T12:00:00Z", title = "Remedy offer", display_title = "Remedy offer",
            previous_dates = listOf("2026-11-30T12:00:00Z"),
        )
        val m = detail("MN-01016").copy(events = listOf(remedy))
        val e = TrackedEvents.timeline(m).single()
        val old = "MN-01016_2026-11-30T12:00:00Z_Remedy offer"
        assertEquals(listOf(old), e.previousKeys)
        assertEquals(listOf(e.key) to listOf(e.key), TrackedEvents.carriedOver(listOf(e), setOf(old), setOf(old)))
        assertEquals(emptyList<String>() to listOf(e.key), TrackedEvents.carriedOver(listOf(e), emptySet(), setOf(old)))
        assertEquals(emptyList<String>() to emptyList<String>(), TrackedEvents.carriedOver(listOf(e), emptySet(), emptySet()))
    }

    @Test
    fun a_followed_merger_is_notified_once_not_again_by_its_industry() {
        fun ev(id: String, industry: String?) = fyi.mergers.app.tracking.TrackedEvent(
            key = "$id-$industry", mergerId = id, mergerName = id, date = "2026-11-10",
            title = "Merger notified to ACCC", upcoming = false, industryCode = industry,
        )
        val fresh = listOf(ev("MN-20100", null), ev("MN-20100", "C"), ev("MN-20101", "C"))
            .map { if (it.industryCode != null) it.copy(key = "ind_C_${it.mergerId}") else it }
        // The same filing under a second followed industry.
        val again = ev("MN-20101", "G").copy(key = "ind_G_MN-20101")
        val shown = TrackedEvents.toNotify(fresh + again, followed = setOf("MN-20100"))
        assertEquals(listOf("MN-20100-null", "ind_C_MN-20101"), shown.map { it.key })
        val state = TrackingState(
            tracked = listOf("MN-20100"),
            industries = listOf(FollowedIndustry("C", "Manufacturing"), FollowedIndustry("G", "Retail Trade")),
        )
        assertEquals(listOf("MN-20100-null", "ind_C_MN-20101"), TrackedEvents.inbox(fresh + again, state).map { it.key })
    }

    @Test
    fun only_forward_refilings_are_followed() {
        assertEquals("MN-20013", TrackedEvents.forwardRefile(detail("WA-01087")))
        assertNull(TrackedEvents.forwardRefile(detail("MN-20013")))
    }

    @Test
    fun list_sorts_like_the_site() {
        val list = MergersJson.decodeFromString(MergerList.serializer(), Fixtures.read("mergers/list.json")!!).mergers
        val byName = list.sortedBy(SortOrder.NAME).map { it.merger_name.lowercase() }
        assertEquals(byName.sorted(), byName)
        val updated = list.sortedBy(SortOrder.UPDATED).map { it.latest_event_date ?: "" }
        assertEquals(updated.sortedDescending(), updated)
    }

    @Test
    fun a_tribunal_event_leads_its_day() {
        val day = "2026-10-01T12:00:00Z"
        fun m(id: String, modified: String?) = MergerSummary(id, latest_event_date = day, page_modified_datetime = modified)
        val sorted = listOf(
            m("no-time", null),
            // Published the evening before: the ACCC's own event, not one from elsewhere.
            m("eve", "2026-09-30T22:17:20+10:00"),
            m("early", "2026-10-01T09:00:00+10:00"),
            // The ACCC's page was last modified months before the Tribunal decided.
            m("tribunal", "2026-07-03T16:56:44+10:00"),
            m("late", "2026-10-01T17:00:00+10:00"),
        ).sortedBy(SortOrder.UPDATED).map { it.merger_id }
        assertEquals(listOf("tribunal", "late", "early", "eve", "no-time"), sorted)
    }

    @Test
    fun a_court_hearing_is_due_until_its_day_is_over() {
        // Pinned today is 2026-11-06.
        val m = MergerDetail(
            merger_id = "MN-01068",
            status = Status.ASSESSMENT_COMPLETED,
            accc_determination = Status.NOT_APPROVED,
            under_judicial_review = true,
            judicial_reviews = listOf(
                JudicialReview(
                    status = "current",
                    listings = listOf(
                        CourtListing(date = "2026-11-05", hearing = true),
                        CourtListing(date = "2026-11-06", hearing = true),
                        CourtListing(date = "2026-11-20", hearing = false),
                    ),
                ),
            ),
        )
        assertEquals(listOf("Federal Court hearing" to "2026-11-06"), TrackedEvents.upcoming(m).map { it.title to it.date })
    }

    /** The cases of the site's utils/__tests__/industrySearch.test.js. */
    @Test
    fun industries_are_searched_like_the_site() {
        val index = IndustryIndex(
            industries = listOf(
                IndustryEntry("4123", "Liquor Retailing", merger_count = 37),
                IndustryEntry("5212", "Port and Water Transport Terminal Operations", merger_count = 4),
                IndustryEntry("4610", "Road Freight Transport", merger_count = 9),
                IndustryEntry("67", "Property Operators and Real Estate Services", merger_count = 2),
            ),
            broader = listOf(
                IndustryEntry("G", "Retail Trade", "division", merger_count = 140),
                IndustryEntry("67", "Property Operators and Real Estate Services", "subdivision", merger_count = 90),
            ),
        )
        fun codes(query: String, from: IndustryIndex = index) = from.matching(query).map { it.code }
        // Broader levels among the tagged industries, busiest first.
        assertEquals(listOf("G", "4123"), codes("retail"))
        // From the start of a word, in any order.
        assertEquals(listOf("5212"), codes("port"))
        assertEquals(listOf("4610"), codes("transport road"))
        // The whole-subtree count where a code is in both lists.
        assertEquals(listOf(index.broader!![1]), index.matching("property"))
        // A number is a code; a merger id isn't.
        assertEquals(listOf("4123"), codes("412"))
        assertEquals(emptyList<String>(), codes("MN-01016"))
        // Nothing for a word barely begun.
        assertEquals(emptyList<String>(), codes("re"))
        assertEquals(emptyList<String>(), codes(""))
        // Data from before the broader levels were added.
        assertEquals(listOf("4123"), codes("liquor", index.copy(broader = null)))
        assertEquals(listOf("67"), codes("property", index.copy(broader = null)))
        // A hyphen is a break in the search, as in the name.
        val building = IndustryIndex(listOf(IndustryEntry("3020", "Non-Residential Building Construction", merger_count = 3)))
        assertEquals(listOf("3020"), codes("non-residential", building))
        assertEquals(listOf("3020"), codes("\"non-residential building\"", building))
        assertEquals(emptyList<String>(), codes("non-store", building))
        // Once only, when a matter is tagged above class level too.
        val gas = IndustryIndex(
            industries = listOf(IndustryEntry("27", "Gas Supply", merger_count = 1), IndustryEntry("2700", "Gas Supply", merger_count = 2)),
            broader = listOf(IndustryEntry("D", "Electricity, Gas, Water and Waste Services", "division", merger_count = 30)),
        )
        assertEquals(listOf("D", "2700"), codes("gas", gas))
    }

    @Test
    fun links() {
        assertEquals("MN-01016", MainActivity.mergerIdFrom("https://mergers.fyi/mergers/MN-01016/asahi-warehouse"))
        assertEquals("WA-01087", MainActivity.mergerIdFrom("https://mergers.fyi/mergers/WA-01087"))
        assertNull(MainActivity.mergerIdFrom("https://mergers.fyi/mergers"))
        assertNull(MainActivity.mergerIdFrom("https://example.com/mergers/MN-01016"))
        assertEquals(
            "https://mergers.fyi/mergers/MN-01016/Asahi%20warehouse%20lease.pdf?raw=1",
            documentUrl("/mergers/MN-01016/Asahi warehouse lease.pdf", "https://accc.gov.au/x.pdf"),
        )
        assertEquals("https://accc.gov.au/x.pdf", documentUrl(null, "https://accc.gov.au/x.pdf"))
    }

    @Serializable
    private data class DivisionCases(val cases: List<DivisionCase>)

    @Serializable
    private data class DivisionCase(val code: String, val file: String)

    /**
     * The site's golden fixture (accc-mergers: fixtures/industry-division-cases.json),
     * which pins the same rule in its JS and Python. If this fails, the app is
     * asking for the wrong file and industry pages come up empty.
     */
    @Test
    fun industry_files_are_found_as_the_site_finds_them() {
        val text = Fixtures::class.java.classLoader!!.getResource("fixtures/industry-division-cases.json")!!.readText()
        val cases = MergersJson.decodeFromString(DivisionCases.serializer(), text).cases
        assertTrue(cases.size > 50)
        cases.forEach { c -> assertEquals(c.code, "industries/${c.file}", IndustryDivisions.path(c.code)) }

        // And every node in the snapshot is in the file the rule names.
        ('A'..'S').forEach { d ->
            val file = division("$d")
            assertEquals("$d", file.division)
            file.nodes.keys.forEach { code -> assertEquals(code, "$d", IndustryDivisions.stem(code)) }
        }
    }

    @Serializable
    private data class ShardCases(val shard_count: Int, val cases: List<ShardCase>)

    @Serializable
    private data class ShardCase(val id: String, val shard: Int, val file: String)

    /**
     * The site's golden fixture (accc-mergers: fixtures/shard-cases.json),
     * which pins the party shard hash in its JS and Python. If this fails, the
     * app is asking for the wrong file and every party comes up not found.
     */
    @Test
    fun party_files_are_found_as_the_site_finds_them() {
        val text = Fixtures::class.java.classLoader!!.getResource("fixtures/shard-cases.json")!!.readText()
        val fixture = MergersJson.decodeFromString(ShardCases.serializer(), text)
        assertEquals(PartyShards.COUNT, fixture.shard_count)
        assertTrue(fixture.cases.size > 10)
        fixture.cases.forEach { c ->
            assertEquals(c.id, c.shard, PartyShards.shard(c.id))
            assertEquals(c.id, "parties/${c.file}", PartyShards.path(c.id))
        }

        // And each party in the snapshot's shards is in the file the rule names.
        listOf("9d", "52").forEach { n ->
            val file = MergersJson.decodeFromString(PartyShardFile.serializer(), Fixtures.read("parties/shard-$n.json")!!)
            assertTrue(file.parties.isNotEmpty())
            file.parties.keys.forEach { id -> assertEquals(id, "parties/shard-$n.json", PartyShards.path(id)) }
        }
    }

    @Test
    fun a_party_lists_its_mergers_by_role() {
        val file = MergersJson.decodeFromString(PartyShardFile.serializer(), Fixtures.read("parties/shard-9d.json")!!)
        val coles = file.parties.getValue("coles")
        assertEquals("Coles Group", coles.canonical_name)
        assertEquals(listOf("As acquirer"), coles.mergers.byRole.map { it.first })
        assertEquals(coles.merger_count, coles.mergers.acquirer.size)
        assertTrue(coles.mergers.acquirer.any { it.merger_id == "MN-01068" })
        // Its other names once each, not its own, whatever their case.
        val others = coles.otherNames
        assertEquals(others.map { it.lowercase() }.distinct(), others.map { it.lowercase() })
        assertTrue(others.none { it.equals("Coles Group", ignoreCase = true) })
        assertTrue("COLES SUPERMARKETS AUSTRALIA PTY LTD" in others)

        // A merger's page links each party that has a page, once per tidied name.
        val m = MergersJson.decodeFromString(MergerDetail.serializer(), Fixtures.read("mergers/MN-65005.json")!!)
        assertEquals(listOf(PartyName("RAC", "rac")), (m.targets + m.other_parties).displayParties())
        assertEquals(listOf(PartyName("ABP", null)), listOf(Party("ABP"), Party("abp")).displayParties())
    }

    private fun division(stem: String): IndustryDivisionFile =
        MergersJson.decodeFromString(IndustryDivisionFile.serializer(), Fixtures.read("industries/$stem.json")!!)

    @Test
    fun an_industry_node_is_unpacked_like_the_site() {
        val g = division("G")
        val supermarkets = g.node("4110")!!
        assertEquals("Supermarket and Grocery Stores", supermarkets.name)
        assertEquals("Class", supermarkets.levelLabel)
        // The breadcrumb is rebuilt from the parents, division first.
        assertEquals(listOf("G", "41", "411"), supermarkets.ancestors.map { it.code })
        assertEquals("Retail Trade", supermarkets.ancestors.first().name)
        assertEquals(26, supermarkets.mergers.size)
        assertEquals("MN-40049", supermarkets.mergers.first().merger_id)
        assertEquals(listOf(2, 15, 2), listOf(supermarkets.phase2Count, supermarkets.waiverCount, supermarkets.activeCount))

        // Each child's count comes off its own entry.
        val retail = g.node("G")!!
        assertTrue(retail.ancestors.isEmpty())
        assertEquals(listOf("39", "40", "41", "42", "43"), retail.children.map { it.code })
        assertEquals(47, retail.children.single { it.code == "41" }.count)

        // Grouped as the site groups them.
        val phases = supermarkets.mergers.groupingBy(IndustryPhase::of).eachCount()
        assertEquals(15, phases[IndustryPhase.WAIVER])
        assertEquals(2, phases[IndustryPhase.PHASE_2])

        assertNull(g.node("9999"))
        assertNull(division("_orphans").node("4110"))

        val index = MergersJson.decodeFromString(IndustryIndex.serializer(), Fixtures.read("industries.json")!!)
        assertEquals(26, index.industries.single { it.code == "4110" }.merger_count)
    }

    @Test
    fun industry_event_keys_match_the_sites() {
        val node = division("G").node("4110")!!
        val events = TrackedEvents.industry(node)
        // TrackingContext.jsx: `ind_${industry_code}_${merger_id}_${date}_${display_title}`
        val filed = events.first { it.mergerId == "MN-40049" }
        assertEquals("ind_4110_MN-40049_2026-10-30T12:00:00Z_New merger filed", filed.key)
        assertEquals("4110", filed.industryCode)
        // A filing and, once decided, a determination: never anything upcoming.
        // (A decided waiver is flagged by its outcome alone.)
        val decidedWaivers = node.mergers.count { it.is_waiver && it.determination_date != null }
        assertEquals(node.mergers.size + node.mergers.count { it.determination_date != null } - decidedWaivers, events.size)
        assertTrue(events.none { it.upcoming })
        assertEquals("New merger: ${filed.mergerName}", filed.short)
    }

    @Test
    fun a_waiver_is_news_for_its_outcome_not_its_filing() {
        // Waivers reach the register already decided, so the filing line says how.
        val waivers = MergersJson.decodeFromString(MergerList.serializer(), Fixtures.read("mergers/list.json")!!)
            .mergers.filter { it.is_waiver }
        assertEquals(setOf("Waiver approved", "Waiver not approved"), waivers.map(Wording::newFiling).toSet())
        val merger = waivers.first().copy(is_waiver = false)
        assertEquals("New merger notified", Wording.newFiling(merger))

        // A followed industry flags a decided waiver once, by its outcome.
        val node = division("G").node("4110")!!
        val waiver = IndustryMerger(
            merger_id = "WA-01234", merger_name = "Acme – Widgets", is_waiver = true,
            status = Status.ASSESSMENT_COMPLETED, determination = Status.NOT_APPROVED, phase = "Waiver",
            notification_date = "2026-11-01T12:00:00Z", determination_date = "2026-11-04T12:00:00Z",
        )
        val events = TrackedEvents.industry(node.copy(mergers = listOf(waiver)))
        assertEquals(listOf(TrackedEvents.INDUSTRY_DETERMINATION), events.map { it.title })
        assertEquals("Waiver not approved: Acme – Widgets", events.single().short)
    }

    @Test
    fun notifications_use_short_wording() {
        mapOf(
            "Phase 1 - initial assessment determination: Approved" to "Phase 1: Approved",
            "Phase 2 - detailed assessment determination: Not approved" to "Phase 2: Not approved",
            "Waiver application determination: Approved" to "Waiver: Approved",
            "Merger notified to ACCC" to "Merger notified",
            "Timeline extended by 15 business days – following request by parties" to "Extended by 15 business days",
            "Timeline extended by 15 business days – following request by Notifying Party to extend the period to respond to the ACCC's Notice of Competition Concerns"
                to "Extended by 15 business days",
            "Questionnaire released for Coles acquisition of supermarket and liquor site in Kalgoorlie, WA" to "Questionnaire released",
            "Remedy Offer Questionnaire - IAG - RACI" to "Remedy questionnaire",
            "Remedy Offer - 1 July 2026 - IAG - RACI" to "Remedy offered",
            "ACCC decided notification is subject to Phase 2 review" to "Referred to Phase 2",
            "Trescal - TR Calibration - Phase 2 Notice" to "Referred to Phase 2",
            "Summary of Notice of Competition Concerns" to "Notice of competition concerns",
            "Phase 1 consulation" to "Phase 1 consultation",
            "Consideration of Notification ceased – Phase 2 fee not paid by due date" to "Assessment ceased",
            "Tribunal appeal – Determination" to "Tribunal: Determination",
            "Federal Court – Orders" to "Federal Court: Orders",
            "IAG-RACI - Phase 2 Annexure A" to "IAG-RACI - Phase 2 Annexure A",
        ).forEach { (title, short) -> assertEquals(title, short, Wording.short(title)) }

        val determined = division("G").node("4110")!!.let(TrackedEvents::industry)
            .first { it.title == TrackedEvents.INDUSTRY_DETERMINATION }
        assertTrue(determined.short, determined.short!!.matches(Regex("""(Phase \d|Waiver) (not )?approved( with conditions)?: .+""")))
    }

    @Test
    fun pageUrlsReadBackAsTheirScreens() {
        // What the assistant is told is on screen opens that screen again.
        assertEquals(SiteLink.Dashboard, SiteLink.from(pageUrl(Route.Dashboard)))
        assertEquals(SiteLink.Mergers, SiteLink.from(pageUrl(Route.Mergers)))
        assertEquals(SiteLink.Merger("MN-01016"), SiteLink.from(pageUrl(Route.Merger("MN-01016"))))
        assertEquals(SiteLink.Industries, SiteLink.from(pageUrl(Route.Industries)))
        assertEquals(SiteLink.Industry("4110"), SiteLink.from(pageUrl(Route.Industry("4110"))))
        assertEquals(SiteLink.Party("eli-lilly-and-company"), SiteLink.from(pageUrl(Route.Party("eli-lilly-and-company"))))
        assertEquals(SiteLink.Digest(), SiteLink.from(pageUrl(Route.Digest)))
        assertEquals(SiteLink.CurrentStatus, SiteLink.from(pageUrl(Route.CurrentStatus)))
        listOf(Route.Following, Route.Search, Route.Settings, Route.Tabs).forEach { assertEquals(null, pageUrl(it)) }
    }

    @Test
    fun site_links() {
        assertEquals(SiteLink.Dashboard, SiteLink.from("https://mergers.fyi"))
        assertEquals(SiteLink.Dashboard, SiteLink.from("https://mergers.fyi/"))
        assertEquals(SiteLink.Mergers, SiteLink.from("https://mergers.fyi/mergers"))
        assertEquals(SiteLink.Mergers, SiteLink.from("https://mergers.fyi/mergers/?status=under_assessment"))
        assertEquals(SiteLink.Industries, SiteLink.from("https://www.mergers.fyi/industries"))
        assertEquals(SiteLink.Merger("MN-01016"), SiteLink.from("https://www.mergers.fyi/mergers/mn-01016#event-3"))
        assertEquals(SiteLink.Industry("4110"), SiteLink.from("https://mergers.fyi/industries/4110/"))
        // Documents, pages with no screen here, and look-alikes are the browser's.
        assertNull(SiteLink.from("https://mergers.fyi/mergers/MN-01016/Asahi%20warehouse%20lease.pdf?raw=1"))
        assertNull(SiteLink.from("https://mergers.fyi/mergers/MN-01016/notice.PDF"))
        assertNull(SiteLink.from("https://mergers.fyi/mergers/not-a-matter"))
        assertNull(SiteLink.from("https://mergers.fyi/industriesx"))
        assertNull(SiteLink.from("https://mergers.fyi/industries/4110/a/b"))
        // The digest, and a section of it, as the weekly email links them.
        assertEquals(SiteLink.Digest(), SiteLink.from("https://mergers.fyi/digest"))
        assertEquals(SiteLink.Digest("mergers-referred"), SiteLink.from("https://mergers.fyi/digest?utm_source=email#mergers-referred"))
        assertNull(SiteLink.from("https://mergers.fyi/phase-2"))
        assertEquals(SiteLink.CurrentStatus, SiteLink.from("https://mergers.fyi/current-status/"))
        // A party, with or without its slug; the list of parties is the browser's.
        assertEquals(SiteLink.Party("coles"), SiteLink.from("https://mergers.fyi/parties/coles/coles-group"))
        assertEquals(SiteLink.Party("eli-lilly-and-company"), SiteLink.from("https://mergers.fyi/parties/Eli-Lilly-and-Company/"))
        assertNull(SiteLink.from("https://mergers.fyi/parties"))
        assertNull(SiteLink.from("https://mergers.fyi/parties/coles/coles-group/more"))
        assertNull(SiteLink.from("https://mergers.fyi/parties/caf%C3%A9"))
        assertNull(SiteLink.from("https://mergers.fyi.example.com/mergers/MN-01016"))
        assertNull(SiteLink.from(null))
    }

    @Test
    fun industry_links() {
        assertEquals("4110", MainActivity.industryCodeFrom("https://mergers.fyi/industries/4110/supermarket-and-grocery-stores"))
        assertEquals("G", MainActivity.industryCodeFrom("https://mergers.fyi/industries/G"))
        assertEquals("41", MainActivity.industryCodeFrom("https://mergers.fyi/industries/41?x=1"))
        assertNull(MainActivity.industryCodeFrom("https://mergers.fyi/industries"))
        assertNull(MainActivity.industryCodeFrom("https://mergers.fyi/mergers/MN-01016"))
        assertNull(MainActivity.mergerIdFrom("https://mergers.fyi/industries/4110"))
    }

    @Test
    fun reasons_drop_the_boilerplate_and_keep_the_findings() {
        val event = detail("MN-01016").events.first { it.determination_table_content.isNotEmpty() }
        val blocks = Reasons.forEvent(event)
        assertEquals(
            Reasons.Block.Paragraph(
                "The ACCC has determined that the Acquisition may be put into effect as it considers that the " +
                    "Acquisition is unlikely to have the effect of substantially lessening competition in any market. " +
                    "In reaching its decision, and based on the material before it, the ACCC makes the following findings:",
            ),
            blocks.first(),
        )
        val bullets = blocks[1] as Reasons.Block.Bullets
        assertEquals(
            listOf(
                "there is no horizontal competitive overlap",
                "there are sufficient suitable alternative sites available for Asahi’s competitors",
                "the acquisition does not otherwise limit or prevent competition from rivals.",
            ),
            bullets.items.map { it.text },
        )
        assertEquals(2, blocks.size)
    }

    @Test
    fun waiver_reasons_keep_lettered_items() {
        val event = detail("WA-01087").events.first { it.determination_table_content.isNotEmpty() }
        val blocks = Reasons.forEvent(event)
        assertTrue(blocks.none { it is Reasons.Block.Paragraph && Reasons.isBoilerplate(it.text) })
        assertTrue((blocks.first() as Reasons.Block.Paragraph).text.startsWith("Based on the information provided"))
        val letters = blocks.filterIsInstance<Reasons.Block.Lettered>().single()
        assertEquals("a.", letters.items.first().first)
    }

    @Test
    fun pdf_line_breaks_are_told_apart() {
        assertEquals(
            "A post-acquisition firm.\n\n• one\n\no sub point\n\nb. lettered",
            Reasons.clean("A post-\nacquisition\nfirm.\n• one\no sub point\nb. lettered"),
        )
    }

    @Test
    fun statement_of_reasons_is_shown_over_the_placeholder_row() {
        val json = """{"title": "Determination", "determination_table_content": [
            {"item": "Reasons for determination", "details": "The reasons are set out in section 2."}],
          "determination_statement_of_reasons": [
            {"type": "paragraph", "number": "2.1", "text": "When making a determination in Phase 1, the Australian Competition and Consumer Commission (ACCC) undertakes"},
            {"type": "heading", "text": "Industry background"},
            {"type": "paragraph", "number": "2.2", "text": "Komatsu supplies trucks."},
            {"type": "bullet_list", "items": ["one", "two"], "sub_items": [["a sub"], []]},
            {"type": "lettered_list", "items": [{"letter": "a", "text": "Large haul trucks"}]}]}"""
        val event = MergersJson.decodeFromString(MergerEvent.serializer(), json)
        assertEquals(
            listOf(
                Reasons.Block.Heading("Industry background"),
                Reasons.Block.Paragraph("Komatsu supplies trucks.", "2.2"),
                Reasons.Block.Bullets(listOf(Reasons.Block.Bullet("one", listOf("a sub")), Reasons.Block.Bullet("two"))),
                Reasons.Block.Lettered(listOf("(a)" to "Large haul trucks")),
            ),
            Reasons.forEvent(event),
        )
        // Without the statement, the placeholder alone shows nothing.
        assertTrue(Reasons.forEvent(event.copy(determination_statement_of_reasons = emptyList<StatementBlock>())).isEmpty())
        assertTrue(Reasons.forEvent(MergerEvent(determination_table_content = listOf(TableItem("Other", "x")))).isEmpty())
    }

    @Test
    fun manifest_hash_matches_the_site() {
        // Pinned by test_file_hash_is_pinned in the site's
        // scripts/tests/test_data_manifest.py: change both or neither.
        assertEquals("5161c4b975b1", ManifestHash.of("{\"merger_id\":\"MN-01016\",\"merger_name\":\"Asahi – Warehouse\"}"))
    }

    @Test
    fun manifest_parses_the_site_shape() {
        val m = MergersJson.decodeFromString(
            Manifest.serializer(),
            """{"format":1,"mergers":{"MN-01016":"38a5f2df2aea"},"phase2_current":["MN-01072"],"industries":{"G":"0123456789ab"},"later":true}""",
        )
        assertEquals(Manifest.FORMAT, m.format)
        assertEquals(mapOf("MN-01016" to "38a5f2df2aea"), m.mergers)
        assertEquals(listOf("MN-01072"), m.phase2_current)
        assertEquals(mapOf("G" to "0123456789ab"), m.industries)
    }

    @Test
    fun push_topics_follow_what_is_followed() {
        // Nothing followed: no topics, so no token is ever asked for.
        assertEquals(emptySet<String>(), Push.topics(TrackingState()))

        val state = TrackingState(
            tracked = listOf("MN-01016", "WA-01087"),
            industries = listOf(
                FollowedIndustry("4511", "Cafes and Restaurants"),
                FollowedIndustry("H", "Accommodation and Food Services"),
                FollowedIndustry("9999", "Not an industry"),
            ),
        )
        // Names scripts/push/fcm.py sends to; industries by their division file.
        assertEquals(
            setOf("all", "merger-MN-01016", "merger-WA-01087", "industry-H", "industry-_orphans"),
            Push.topics(state),
        )
        assertEquals(setOf("all", "list"), Push.topics(TrackingState(notifyNewFilings = true)))
        assertTrue("list" in Push.topics(state.copy(autoTrackPhase2 = true)))

        // A followed number not on the register yet is told of its arrival on its own topic.
        assertEquals(Push.topics(state), Push.topics(state.copy(awaiting = setOf("WA-01087"))))

        // Every name is one FCM accepts.
        val valid = Regex("[A-Za-z0-9_.~%-]+")
        Push.topics(state.copy(autoTrackPhase2 = true)).forEach { assertTrue(it, valid.matches(it)) }
    }

    @Test
    fun merger_ids_are_read_however_they_are_typed() {
        listOf("WA-01087", "wa-01087", "WA01087", "wa 01087", " WA – 01087 ").forEach {
            assertEquals(it, "WA-01087", MergerIds.parse(it))
        }
        assertEquals("MN-20013", MergerIds.parse("mn20013"))
        listOf("", "WA-0108", "WA-010877", "XX-01087", "MN-01087x", "01087", "MN--01087", "asahi").forEach {
            assertNull(it, MergerIds.parse(it))
        }
    }

    @Test
    fun coming_up_widget_shows_what_it_was_set_to() {
        val all = MergersJson.decodeFromString(UpcomingEvents.serializer(), Fixtures.read("upcoming-events.json")!!).events
        // Everything, soonest first, as much as a widget holds.
        val everything = Upcoming.events(all, UpcomingConfig(), emptySet())
        assertEquals(Upcoming.MAX, everything.size)
        assertEquals(everything.sortedBy { it.date }, everything)
        val rows = Upcoming.rows(everything)
        assertEquals(UpcomingRow.Day("Today"), rows.first())
        assertEquals(listOf("Today", "Mon 9 Nov", "Tue 10 Nov"), rows.filterIsInstance<UpcomingRow.Day>().take(3).map { it.label })
        // A hearing that runs for days says until when.
        val hearing = rows.filterIsInstance<UpcomingRow.Event>().first { it.event.type == "tribunal_hearing" }
        assertEquals("Tribunal hearing · until 19 Nov", hearing.detail)

        // Without consultations: none of them, and the rest still there.
        val quiet = UpcomingConfig(hidden = setOf(EventKind.CONSULTATION))
        val shown = Upcoming.events(all, quiet, emptySet())
        assertTrue(shown.none { it.type == "consultation_due" })
        assertTrue(shown.any { it.type == "determination_due" } && shown.any { it.type == "tribunal_hearing" })
        // The widget doesn't say which kinds it leaves out, only when it keeps to the followed.
        assertNull(quiet.summary)

        // Only what's followed, and only its hearings.
        val mine = UpcomingConfig(followedOnly = true, hidden = EventKind.choices.toSet() - EventKind.HEARING)
        assertEquals(
            listOf("MN-65005" to "tribunal_hearing"),
            Upcoming.events(all, mine, setOf("MN-65005")).map { it.merger_id to it.type },
        )
        assertEquals("Mergers you follow", mine.summary)
        assertNull(UpcomingConfig().summary)
        assertEquals("You aren't following any mergers yet.", Upcoming.emptyText(true, mine, emptySet()))

        // Once it's over it's gone; while a hearing runs it's listed under today.
        Dates.clock = Clock.fixed(Instant.parse("2026-11-12T01:00:00Z"), Dates.SYDNEY)
        val later = Upcoming.rows(Upcoming.events(all, UpcomingConfig(), emptySet()))
        assertEquals("Today", (later.first() as UpcomingRow.Day).label)
        assertTrue(later.filterIsInstance<UpcomingRow.Event>().first().event.merger_id == "MN-01068")
        assertTrue(later.filterIsInstance<UpcomingRow.Event>().none { it.event.date!! < "2026-11-09" })

        // A kind of date the app doesn't know yet is shown whatever is ticked.
        assertEquals(EventKind.OTHER, EventKind.of("something_new"))
    }

    @Test
    fun a_hearing_under_way_says_until_when_not_when_it_began() {
        val m = MergersJson.decodeFromString(MergerDetail.serializer(), Fixtures.read("mergers/MN-01068.json")!!)
        fun hearing() = TrackedEvents.upcoming(m).single { it.title == "Tribunal hearing" }

        // Before it starts: when it starts, and the span of days.
        assertEquals("in 3 days", Dates.upcoming(hearing().date, hearing().endDate))
        assertEquals("9 – 19 Nov", Dates.span(hearing().date, hearing().endDate, compact = true))
        assertEquals("Tribunal hearing 9 Nov", Notifier.line(hearing()))

        // Started yesterday and runs to the 19th: under way, not "yesterday".
        Dates.clock = Clock.fixed(Instant.parse("2026-11-10T01:00:00Z"), Dates.SYDNEY)
        val e = hearing()
        assertEquals("2026-11-19", e.endDate)
        assertEquals("under way, until 19 Nov", Dates.upcoming(e.date, e.endDate))
        assertEquals("Tribunal hearing until 19 Nov", Notifier.line(e))
        // The key is still its first day's, so a follower already told of it isn't told again.
        assertEquals(TrackedEvents.key("MN-01068", "2026-11-09", "Tribunal hearing"), e.key)

        // After its last day it's gone.
        Dates.clock = Clock.fixed(Instant.parse("2026-11-20T01:00:00Z"), Dates.SYDNEY)
        assertTrue(TrackedEvents.upcoming(m).none { it.title == "Tribunal hearing" })
    }

    @Test
    fun parties_tidied_to_the_same_name_are_listed_once() {
        val octopus = PartyPage("octopus", "Octopus Australia")
        val parties = listOf(
            Party("OCTOPUS CAPITAL AUST PTY LTD", "ABN", "72 627 019 096", octopus),
            Party("Octopus Aust Oasis Manager Pty Ltd", "ABN", "52 660 429 087", octopus),
            Party("ABP"),
            Party("abp "),
            Party("Telopea Real Estate Partners Pty Ltd"),
        )
        assertEquals(listOf("Octopus Australia", "ABP", "Telopea Real Estate Partners Pty Ltd"), parties.displayNames())
    }

    // ---- decision times ------------------------------------------------------

    @Test
    fun duration_curve_steps_as_the_site_draws_it() {
        // As durationEcdf.js: from the origin, one step per distinct duration, to one decimal.
        val curve = DecisionTimes.curve(mapOf("17" to 2, "15" to 1, "x" to 9))
        assertEquals(
            listOf(
                DecisionTimes.Step(0, 0.0, 0, 3),
                DecisionTimes.Step(15, 33.3, 1, 3),
                DecisionTimes.Step(17, 100.0, 3, 3),
            ),
            curve,
        )
        // Flat between steps; nothing before the first.
        assertEquals(33.3, DecisionTimes.at(curve, 16)!!.share, 0.0)
        assertEquals(0.0, DecisionTimes.at(curve, 3)!!.share, 0.0)
        assertTrue(DecisionTimes.curve(emptyMap()).isEmpty())
    }

    @Test
    fun trend_keeps_the_last_13_months_of_the_mandatory_regime() {
        val labels = (1..12).map { "2025-%02d".format(it) } + (1..11).map { "2026-%02d".format(it) }
        val m = MonthMedian(median = 17.0, count = 3)
        val monthly = MonthlyDecisionTimes(
            labels = labels,
            notifications = labels.map { m },
            waivers = labels.map { if (it == "2026-04") null else m },
            open_caseload = labels.indices.map { it },
        )
        val months = DecisionTimes.months(monthly)
        // Nov 2025 to Nov 2026 is thirteen months, but before 2026 notifying was voluntary.
        assertEquals("2026-01", months.first().label)
        assertEquals("2026-11", months.last().label)
        // A month the series has no entry for is left out, not drawn as zero.
        assertFalse(months.any { it.label == "2026-04" })
        assertEquals(10, months.size)
    }

    @Test
    fun determinations_in_the_sites_order() {
        assertEquals(
            listOf(Status.APPROVED to 1, Status.NOT_APPROVED to 2, "Something new" to 1),
            DecisionTimes.phase2Order(mapOf("Something new" to 1, Status.NOT_APPROVED to 2, Status.APPROVED to 1, Status.DECLINED to 0)),
        )
        assertEquals(listOf(Status.APPROVED to 9, Status.NOT_APPROVED to 1), DecisionTimes.waiverOrder(mapOf(Status.NOT_APPROVED to 1, Status.APPROVED to 9)))
    }

    // ---- the weekly digest ---------------------------------------------------

    private fun digest(): Digest = MergersJson.decodeFromString(Digest.serializer(), Fixtures.read("digest.json")!!)

    @Test
    fun digest_as_the_site_lays_it_out() {
        val d = digest()
        assertEquals("26 October to 1 November 2026", Digests.period(d))
        assertEquals("11 notified · 33 cleared", Digests.headline(d))
        assertEquals(44, Digests.moved(d))
        // Empty sections aren't shown; the rest in the page's order.
        assertEquals(
            listOf(
                DigestSection.NEW, DigestSection.CLEARED, DigestSection.ONGOING_PHASE_1,
                DigestSection.ONGOING_PHASE_2, DigestSection.ONGOING_PUBLIC_BENEFIT, DigestSection.ONGOING_APPEALS,
            ),
            Digests.sections(d).map { it.first },
        )
        // Approved splits by phase, waivers last.
        val cleared = Digests.groups(DigestSection.CLEARED, d.deals_cleared)
        assertEquals(listOf("Phase 1 · initial assessment", "Waiver"), cleared.map { it.label })
        assertEquals(33, cleared.sumOf { it.rows.size })
        val waiver = cleared.last().rows.first()
        assertTrue(waiver.merger.is_waiver)
        // The heading says Approved; the row doesn't repeat it.
        assertNull(waiver.outcome)
        assertEquals(listOf("Determined 26 Oct 2026"), waiver.facts)
        val document = waiver.document!!
        assertTrue(document, document.startsWith("https://mergers.fyi/mergers/WA-") && document.endsWith("?raw=1"))
        // An ongoing appeal: when it was filed and heard, and what kind.
        val coles = Digests.groups(DigestSection.ONGOING_APPEALS, d.ongoing_tribunal_appeals).single().rows
            .first { it.merger.merger_id == "MN-01068" }
        assertEquals(listOf("Filed 15 July 2026", "Hearing 9 Nov 2026"), coles.facts)
        assertEquals("Appeal against refusal", coles.outcome)
        assertEquals("Lodged by Coles · ACT 1 of 2026", coles.outcomeNote)
        // A new filing carries its summary; nothing was decided yet.
        val fresh = Digests.groups(DigestSection.NEW, d.new_deals_notified).single().rows.first()
        assertNull(fresh.outcome)
        assertTrue(fresh.summary!!.split(" ").size > 1)
    }

    @Test
    fun digest_rows() {
        val m = DigestMerger(merger_id = "MN-1", phase_1_determination = "Referred to phase 2", phase_2_determination = "Not approved")
        // Declined at Phase 2 sits under Phase 2, whatever Phase 1 said.
        assertEquals(listOf("Phase 2 · detailed assessment"), Digests.groups(DigestSection.DECLINED, listOf(m)).map { it.label })
        assertEquals("Ceased N/A", Digests.row(DigestSection.CEASED, m).facts.first())
        assertNull(Digests.row(DigestSection.DECLINED, m).outcome)
        assertEquals("With conditions", Digests.row(DigestSection.CLEARED, m.copy(has_conditions = true)).facts.last())
        assertEquals("Not approved", Digests.row(DigestSection.TO_PUBLIC_BENEFIT, m).outcome)
        assertEquals("Under review at the Competition Tribunal", Digests.row(DigestSection.APPEALED, m).outcome)
        assertEquals("Hearing TBC", Digests.row(DigestSection.ONGOING_APPEALS, m).facts.last())
        // The newest determination document, and only one that is a determination.
        val docs = m.copy(
            events = listOf(
                MergerEvent(date = "2026-01-01T12:00:00Z", display_title = "Phase 1 determination", url_gh = "/a.pdf"),
                MergerEvent(date = "2026-03-01T12:00:00Z", display_title = "Phase 2 determination", url_gh = "/b.pdf"),
                MergerEvent(date = "2026-04-01T12:00:00Z", display_title = "Notice", url_gh = "/c.pdf"),
            ),
        )
        assertEquals("https://mergers.fyi/b.pdf?raw=1", Digests.determinationDocument(docs))
        assertEquals("Second para here", Digests.firstParagraph("**Short**\n\nSecond para here"))
        assertEquals("A quiet week: nothing filed or decided", Digests.headline(Digest()))
        assertEquals("2–8 November 2026", Digests.period(Digest(period_start = "2026-11-02T00:00:00+11:00", period_end = "2026-11-08T23:59:59+11:00")))
        assertEquals(DigestSection.REFERRED, DigestSection.byId("mergers-referred"))
    }

    @Test
    fun tribunal_decision_outcomes_and_conditions() {
        val base = MergerDetail(
            merger_id = "MN-01068",
            merger_name = "Coles – Kalgoorlie",
            status = Status.ASSESSMENT_COMPLETED,
            accc_determination = Status.NOT_APPROVED,
            stage = "Phase 2 - detailed assessment",
            has_conditions = false,
        )
        fun concluded(appeal: AppealSummary) = base.copy(appeal = appeal.copy(status = "concluded", concluded_date = "2026-12-22"))

        // Refusal affirmed
        val affirmed = concluded(AppealSummary(outcome = "affirmed", effective_determination = Status.NOT_APPROVED))
        assertEquals("Not approved · confirmed on appeal", affirmed.outcomeInput().outcomeText())
        assertEquals("Not approved", affirmed.tribunalDecision()?.outcome)

        // Refusal set aside and cleared
        val cleared = concluded(AppealSummary(outcome = "set_aside", effective_determination = Status.APPROVED))
        assertEquals("Approved · on appeal", cleared.outcomeInput().outcomeText())
        assertEquals("Approved", cleared.tribunalDecision()?.outcome)
        assertEquals("2026-12-22", cleared.tribunalDecision()?.date)

        // Tribunal imposes conditions on a refusal set aside
        val imposed = concluded(
            AppealSummary(outcome = "set_aside", effective_determination = Status.APPROVED, effective_has_conditions = true),
        )
        assertEquals("Approved with conditions · on appeal", imposed.outcomeInput().outcomeText())
        assertEquals("Approved with conditions", imposed.tribunalDecision()?.outcome)

        // Tribunal varies conditions away on an ACCC conditional clearance
        val conditional = base.copy(accc_determination = Status.APPROVED, has_conditions = true)
        assertEquals("Approved with conditions", conditional.outcomeInput().outcomeText())
        val varied = conditional.copy(
            appeal = AppealSummary(
                status = "concluded", outcome = "varied", concluded_date = "2026-12-22",
                effective_determination = Status.APPROVED, effective_has_conditions = false,
            ),
        )
        assertEquals("Approved · varied on appeal", varied.outcomeInput().outcomeText())
        assertEquals("Approved", varied.tribunalDecision()?.outcome)

        // Withdrawn or live appeal produces no Tribunal decision
        assertNull(concluded(AppealSummary(outcome = "withdrawn")).tribunalDecision())
        assertNull(base.copy(appeal = AppealSummary(status = "current")).tribunalDecision())
    }

    @Test
    fun tribunal_and_accc_determination_doc_urls() {
        fun doc(date: String, desc: String, urlGh: String, filedBy: String = "-") =
            TribunalDocument(date = date, description = desc, url_gh = urlGh, filed_by = filedBy)
        val early = listOf(
            doc("2026-09-24", "Determination", "/interlocutory.pdf"),
            doc("2026-07-15", "Application for review", "/application.pdf", "Coles Supermarkets"),
        )
        val summary = doc("2026-12-22", "Summary of Determination", "/summary.pdf")
        fun appeal(docs: List<TribunalDocument>, status: String = "concluded", outcome: String = "set_aside") =
            AppealSummary(status = status, outcome = outcome, concluded_date = "2026-12-22", documents = docs)

        // Summary until the full reasons appear; the bare determination is only the orders
        assertEquals("https://mergers.fyi/summary.pdf?raw=1", appeal(listOf(summary) + early).tribunalDecisionDocUrl())
        assertEquals(
            "https://mergers.fyi/full.pdf?raw=1",
            appeal(listOf(summary, doc("2027-01-15", "Reasons for Determination", "/full.pdf")) + early).tribunalDecisionDocUrl(),
        )
        val orders = doc("2026-12-22", "Determination", "/orders.pdf")
        assertEquals("https://mergers.fyi/summary.pdf?raw=1", appeal(listOf(orders, summary) + early).tribunalDecisionDocUrl())
        assertEquals("https://mergers.fyi/orders.pdf?raw=1", appeal(listOf(orders) + early).tribunalDecisionDocUrl())
        // Prefers reasons over bare determination, and earliest between equal ranks
        assertEquals(
            "https://mergers.fyi/reasons.pdf?raw=1",
            appeal(
                listOf(
                    doc("2027-02-10", "Reasons for determination", "/costs.pdf"),
                    doc("2026-12-22", "Reasons for determination", "/reasons.pdf"),
                    doc("2026-12-22", "Determination", "/determination.pdf"),
                ),
            ).tribunalDecisionDocUrl(),
        )
        // Ignores directions, party docs, earlier interlocutory rulings, live/withdrawn appeals
        assertNull(
            appeal(
                listOf(
                    doc("2026-12-23", "Directions", "/directions.pdf"),
                    doc("2026-12-23", "Submissions on the determination", "/party.pdf", "Coles Supermarkets"),
                ) + early,
            ).tribunalDecisionDocUrl(),
        )
        assertNull(appeal(listOf(summary), status = "current").tribunalDecisionDocUrl())
        assertNull(appeal(listOf(summary), outcome = "withdrawn").tribunalDecisionDocUrl())

        // Merger-level lookup picks the appeal matching merger.appeal.outcome, and ACCC lookup ignores appeal events
        val m = MergerDetail(
            merger_id = "MN-01068",
            status = Status.ASSESSMENT_COMPLETED,
            accc_determination = Status.NOT_APPROVED,
            phase_2_determination = Status.NOT_APPROVED,
            public_benefit_application_date = "2026-08-01",
            events = listOf(
                MergerEvent(date = "2026-06-30", title = "Phase 2 Determination - Statement of Reasons", url_gh = "/p2-reasons.pdf", phase = "Phase 2"),
                MergerEvent(date = "2026-10-01", title = "Public benefit Statement of Reasons", url_gh = "/pb-reasons.pdf", phase = "Public benefit"),
                MergerEvent(date = "2026-12-22", title = "Statement of Reasons", url_gh = "/tribunal-reasons.pdf", is_appeal = true),
            ),
            appeal = AppealSummary(status = "concluded", outcome = "set_aside", effective_determination = Status.APPROVED, concluded_date = "2026-12-22"),
            appeals = listOf(
                appeal(listOf(summary), outcome = "dismissed"),
                appeal(listOf(doc("2026-12-22", "Determination", "/deciding.pdf")), outcome = "set_aside"),
            ),
        )
        assertEquals("https://mergers.fyi/pb-reasons.pdf?raw=1", m.determinationDocUrl())
        assertEquals("https://mergers.fyi/p2-reasons.pdf?raw=1", m.phase2DeterminationDocUrl())
        assertEquals("https://mergers.fyi/deciding.pdf?raw=1", m.tribunalDecisionDocUrl())
    }

    @Test
    fun tribunal_listings_decision_due_and_resubmitted_tracking() {
        // Pinned today is 2026-11-06
        val m = MergerDetail(
            merger_id = "MN-01068",
            merger_name = "Coles – Kalgoorlie",
            status = Status.ASSESSMENT_COMPLETED,
            accc_determination = Status.NOT_APPROVED,
            under_appeal = true,
            appeal = AppealSummary(
                status = "current",
                hearing_date = "2026-11-09",
                hearing_end_date = "2026-11-19",
                listings = listOf(
                    TribunalListing(date = "2026-11-09", time = "10:15"), // same day as hearing_date -> skipped
                    TribunalListing(date = "2026-12-22", time = "14:15"),
                    TribunalListing(date = "2026-11-01", time = "10:00"), // past -> skipped
                ),
                decision_due_date = "2027-01-11",
            ),
            related_merger = RelatedMerger(merger_id = "WA-95049", relationship = "resubmitted_as"),
        )
        val upcoming = TrackedEvents.upcoming(m)
        assertEquals(
            listOf(
                Triple("Tribunal hearing", "2026-11-09", null),
                Triple("Tribunal hearing", "2026-12-22", "14:15"),
                Triple("Tribunal decision due", "2027-01-11", null),
            ),
            upcoming.map { Triple(it.title, it.date, it.time) },
        )
        assertEquals("WA-95049", TrackedEvents.forwardRefile(m))

        // Sitting times name Sydney's DST zone for the date
        assertEquals("2:15 pm AEDT", Dates.formatSittingTime("2026-12-22", "14:15"))
        assertEquals("10:00 am AEST", Dates.formatSittingTime("2026-07-15", "10:00"))
        assertNull(Dates.formatSittingTime("2026-12-22", "invalid"))

        // UpcomingEvent detail includes sitting time and tribunal_decision_due belongs to HEARING
        val sittingEvent = UpcomingEvent(
            type = "tribunal_hearing",
            event_type_display = "Tribunal hearing",
            date = "2026-12-22T12:00:00Z",
            time = "14:15",
            merger_id = "MN-01068",
        )
        assertEquals("Tribunal hearing · 2:15 pm AEDT", Upcoming.detail(sittingEvent))
        assertEquals(EventKind.HEARING, EventKind.of("tribunal_decision_due"))
    }

    @Test
    fun digest_tribunal_decisions_lead_the_week() {
        val coles = DigestMerger(
            merger_id = "MN-01068",
            merger_name = "Coles – Kalgoorlie",
            accc_determination = Status.NOT_APPROVED,
            appeal = AppealSummary(
                status = "concluded",
                outcome = "set_aside",
                effective_determination = Status.APPROVED,
                concluded_date = "2026-12-22",
                tribunal_number = "ACT 1 of 2026",
            ),
        )
        val d = digest().copy(deals_decided_by_tribunal = listOf(coles))
        assertEquals(DigestSection.TRIBUNAL_DECIDED, Digests.sections(d).first().first)
        assertEquals(DigestSection.TRIBUNAL_DECIDED, DigestSection.byId("tribunal-decisions"))
        assertTrue(Digests.headline(d).startsWith("1 decided by tribunal · "))
        val row = Digests.row(DigestSection.TRIBUNAL_DECIDED, coles)
        assertEquals(listOf("Decided 22 Dec 2026"), row.facts)
        assertEquals("ACCC decision set aside", row.outcome)
        assertEquals("Approved · on appeal · ACT 1 of 2026", row.outcomeNote)
    }

    @Test
    fun refiled_pill_and_industry_matter_type() {
        assertTrue(MergerSummary("WA-1", status = Status.ASSESSMENT_COMPLETED, is_refiled = true).showsRefiledPill())
        assertTrue(MergerSummary("MN-1", status = Status.UNDER_ASSESSMENT, is_refiling = true).showsRefiledPill())
        assertFalse(MergerSummary("MN-1", status = Status.ASSESSMENT_COMPLETED, is_refiling = true).showsRefiledPill())
        assertFalse(MergerSummary("MN-2", status = Status.UNDER_ASSESSMENT).showsRefiledPill())

        val idx = IndustryIndex(
            industries = listOf(
                IndustryEntry("6240", "Financial Asset Investing", merger_count = 10, notification_count = 2, waiver_count = 8),
                IndustryEntry("4110", "Supermarkets", merger_count = 5, notification_count = 5, waiver_count = 0),
            ),
            total_mergers = 15,
            total_notifications = 7,
            total_waivers = 8,
        )
        assertTrue(idx.hasTypeSplit)
        assertEquals(7, IndustryMatterType.NOTIFICATIONS.total(idx))
        assertEquals(8, IndustryMatterType.WAIVERS.total(idx))
        assertEquals(5, IndustryMatterType.NOTIFICATIONS.count(idx.industries[1]))
        assertEquals(0, IndustryMatterType.WAIVERS.count(idx.industries[1]))
    }

    @Test
    fun pre_notification_is_worded_by_its_kind() {
        fun s(kind: String, date: String?, confidence: String? = "low") = PreNotificationSummary(kind, date, confidence)
        assertEquals("Around 10 Mar 2026", PreNotification.start(s("around", "2026-03-10")))
        assertEquals("Before 8 Jan 2026", PreNotification.start(s("before", "2026-01-08")))
        assertEquals("After 30 Nov 2026", PreNotification.start(s("after", "2026-11-30")))
        // Little or none has no date, so there's no row for it on the timeline.
        assertNull(PreNotification.start(s("none", null)))
        assertTrue(PreNotification.none(s("none", null)))
        // A waiver has no estimate, and a kind added later isn't guessed at.
        assertNull(PreNotification.start(null))
        assertFalse(PreNotification.none(null))
        assertNull(PreNotification.start(s("between", "2026-03-10")))
        assertEquals("Our estimate, medium confidence", PreNotification.note(s("around", "2026-03-10", "medium")))
        assertEquals("Our estimate", PreNotification.note(s("around", "2026-03-10", null)))
    }
}
