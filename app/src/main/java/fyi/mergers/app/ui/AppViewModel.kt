package fyi.mergers.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fyi.mergers.app.Graph
import fyi.mergers.app.Shortcuts
import fyi.mergers.app.data.SITE
import fyi.mergers.app.data.industryPageUrl
import fyi.mergers.app.data.mergerPageUrl
import fyi.mergers.app.data.partyPageUrl
import fyi.mergers.app.data.IndustryDivisionFile
import fyi.mergers.app.data.IndustryEntry
import fyi.mergers.app.data.IndustryIndex
import fyi.mergers.app.data.IndustryMatterType
import fyi.mergers.app.data.Loaded
import fyi.mergers.app.data.MergerDetail
import fyi.mergers.app.data.MergerSummary
import fyi.mergers.app.data.PartyShardFile
import fyi.mergers.app.data.PhaseFilter
import fyi.mergers.app.data.SignupResult
import fyi.mergers.app.data.SortOrder
import fyi.mergers.app.data.Status
import fyi.mergers.app.data.node
import fyi.mergers.app.data.sortedBy
import fyi.mergers.app.notify.Notifier
import fyi.mergers.app.tracking.SyncResult
import fyi.mergers.app.tracking.TrackedEvents
import fyi.mergers.app.tracking.TrackingState
import fyi.mergers.app.ui.theme.Appearance
import fyi.mergers.app.ui.theme.ThemeChoice
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The mergers.fyi page that shows what [route] does, the way SiteLink reads
 * one back; null for a screen the site has no page for.
 */
fun pageUrl(route: Route): String? = when (route) {
    Route.Dashboard -> "$SITE/"
    Route.Mergers -> "$SITE/mergers"
    is Route.Merger -> mergerPageUrl(route.id)
    Route.Industries -> "$SITE/industries"
    is Route.Industry -> industryPageUrl(route.code)
    is Route.Party -> partyPageUrl(route.id)
    Route.Digest -> DIGEST_URL
    Route.CurrentStatus -> CURRENT_STATUS_URL
    Route.Following, Route.Search, Route.Settings, Route.Tabs -> null
}

/** Where the app can be. The tabs are the roots; a merger or an industry stacks on top. */
sealed interface Route {
    data object Dashboard : Route
    data object Mergers : Route
    data object Following : Route
    data class Merger(val id: String) : Route
    data object Industries : Route
    data class Industry(val code: String) : Route
    data class Party(val id: String) : Route
    data object Search : Route
    data object Settings : Route
    data object Digest : Route
    data object CurrentStatus : Route

    /** Only on screen, never in [AppViewModel.backStack]: the root that holds all three tabs. */
    data object Tabs : Route
}

/** The digest's email signup, as the form shows it. */
sealed interface SignupState {
    data object Idle : SignupState
    data object Sending : SignupState
    data class Sent(val email: String, val message: String) : SignupState
    data class Failed(val message: String) : SignupState
}

/** The worker's own check (EMAIL_RE): something@something.something, no spaces. */
private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

/** The merger list's search and filters, kept while you go in and out of mergers. */
data class ListFilter(
    val query: String = "",
    val phase: PhaseFilter? = null,
    val status: String? = null,
    val followedOnly: Boolean = false,
    val sort: SortOrder = SortOrder.UPDATED,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo get() = Graph.repo
    private val store get() = Graph.store
    private val tracker get() = Graph.tracker

    val backStack = mutableStateListOf<Route>(Route.Dashboard)

    val tracking: StateFlow<TrackingState> =
        store.state.stateIn(viewModelScope, SharingStarted.Eagerly, TrackingState())
    val stats get() = repo.stats
    val upcoming get() = repo.upcoming
    val recentEvents get() = repo.recent
    val currentStatus get() = repo.currentStatus
    val list get() = repo.list
    val digest get() = repo.digest
    val industries: StateFlow<Loaded<IndustryIndex>> get() = repo.industries

    /**
     * What a quiet check ([checkFollowing]) holds on screen while it runs, so
     * the list doesn't change under you without the spinner saying so.
     */
    private val held = MutableStateFlow<SyncResult?>(null)

    /** The follow check's latest result, as the screen should show it. */
    val sync: StateFlow<SyncResult?> =
        combine(tracker.last, held) { last, h -> h ?: last }
            .stateIn(viewModelScope, SharingStarted.Eagerly, tracker.last.value)

    var filter by mutableStateOf(ListFilter())

    var syncing by mutableStateOf(false)
        private set

    init {
        refreshDashboard()
        refreshList()
        refreshFollowing()
        markReadOnLeavingFollowing()
    }

    /**
     * What the Following tab lists as new is taken as read once you leave it
     * (for another tab, or a merger opened over it): it was highlighted while
     * you looked, and is under Earlier when you come back. Only what was on
     * screen: anything that arrives while you're elsewhere stays new.
     */
    private fun markReadOnLeavingFollowing() {
        viewModelScope.launch {
            var shown = emptySet<String>()
            // Beside a merger open in the detail pane, the tab is still showing.
            fun onFollowing() = backStack.first() == Route.Following &&
                (backStack.size == 1 || (listDetail && backStack.drop(1).all { it is Route.Merger }))
            // The flow only says when to look: the back stack is read afresh,
            // since a check can land before the flow has heard of a change of tab.
            combine(snapshotFlow { onFollowing() }, sync, tracking) { _, s, t ->
                onFollowing() to TrackedEvents.inbox(s?.events.orEmpty(), t).filter { !it.upcoming && it.key !in t.seen }.map { it.key }
            }.collect { (on, unread) ->
                if (on) {
                    shown = shown + unread
                } else if (shown.isNotEmpty()) {
                    val keys = shown
                    shown = emptySet()
                    store.markSeen(keys)
                }
            }
        }
    }

    // ---- navigation ---------------------------------------------------------

    val tab: Route get() = backStack.first()

    /** The site's page for what's on top ([pageUrl] of it), for the assistant; null where the site has none. */
    val pageUrl: String? get() = backStack.lastOrNull()?.let(::pageUrl)

    /** A tap on the tab already showing, at its root: that tab scrolls to the top. No replay: only the showing tab hears it. */
    private val _reselected = MutableSharedFlow<Route>(extraBufferCapacity = 1)
    val reselected: SharedFlow<Route> = _reselected

    /**
     * A tap on the bottom bar or the rail. On the tab already showing, with a
     * merger or industry open over (or beside) it, it goes back to the tab itself; at the tab's own
     * screen, it scrolls back to the top (Material's guidance for re-selecting
     * the current destination).
     */
    fun tapTab(tab: Route) {
        when {
            backStack.size == 1 && backStack.first() == tab -> _reselected.tryEmit(tab)
            // Its own tab closes a merger open beside it, too (selectTab would keep it).
            backStack.first() == tab -> {
                backStack.clear()
                backStack.add(tab)
            }
            else -> selectTab(tab)
        }
    }

    fun selectTab(tab: Route) {
        if (backStack.size == 1 && backStack.first() == tab) return
        // Beside a list, the merger in the detail pane stays open for the
        // other lists (Mergers, Following); the dashboard has the window to itself.
        val keep = if (listDetail && (tab == Route.Mergers || tab == Route.Following)) {
            backStack.drop(1).takeLastWhile { it is Route.Merger }
        } else {
            emptyList()
        }
        backStack.clear()
        backStack.add(tab)
        backStack.addAll(keep)
        if (tab == Route.Following) {
            checkFollowing()
            Shortcuts.used(getApplication(), Shortcuts.FOLLOWING)
        }
    }

    /**
     * Whether a merger opens beside the list it's picked from (a wide window:
     * ListDetailStrategy) rather than over it. Set by the UI as the window changes.
     */
    var listDetail by mutableStateOf(false)

    /**
     * A merger picked from a list. Beside the list, it takes the detail pane
     * from whatever was there: going down a list shouldn't pile up a stack
     * that back has to walk through.
     */
    fun openMerger(id: String) {
        if (listDetail) {
            while (backStack.size > 1 && backStack.last() is Route.Merger && backStack.last() != Route.Merger(id)) {
                backStack.removeAt(backStack.lastIndex)
            }
        }
        if (backStack.lastOrNull() == Route.Merger(id)) return
        backStack.add(Route.Merger(id))
    }

    /** A merger linked from another's page: on top of it, so back returns to the first, in either layout. */
    fun openRelatedMerger(id: String) {
        if (backStack.lastOrNull() == Route.Merger(id)) return
        backStack.add(Route.Merger(id))
    }

    fun openIndustries() = goTo(Route.Industries)

    fun openIndustry(code: String) = goTo(Route.Industry(code))

    fun openParty(id: String) = goTo(Route.Party(id))

    /**
     * Back to [route] if it's already open further down (a breadcrumb up to an
     * industry you came through), else on top. Walking the tree up and down
     * then doesn't pile up a stack that takes as many presses of back.
     */
    private fun goTo(route: Route) {
        val at = backStack.indexOf(route)
        if (at > 0) {
            while (backStack.size > at + 1) backStack.removeAt(backStack.lastIndex)
        } else if (backStack.lastOrNull() != route) {
            backStack.add(route)
        }
    }

    /** Back: down the stack, then from another tab to the dashboard. False when there's nowhere left. */
    fun back(): Boolean {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
            return true
        }
        if (backStack.first() != Route.Dashboard) {
            selectTab(Route.Dashboard)
            return true
        }
        return false
    }

    // ---- search -----------------------------------------------------------------

    /** What's typed into the search screen, kept while you go into a result and back. */
    var searchQuery by mutableStateOf("")

    /** Set when the search screen should take the cursor; the screen clears it. */
    var focusSearch by mutableStateOf(false)

    /** The dashboard's search button: a fresh search over mergers and industries. */
    fun openSearch() {
        searchQuery = ""
        focusSearch = true
        goTo(Route.Search)
        Shortcuts.used(getApplication(), Shortcuts.SEARCH)
    }

    /** Search's "See all": the merger list, filtered to [query] and nothing else. */
    fun showAllMergersMatching(query: String) {
        filter = ListFilter(query = query.trim(), sort = filter.sort)
        selectTab(Route.Mergers)
    }

    fun showMergersWithStatus(status: String) {
        filter = ListFilter(status = status)
        selectTab(Route.Mergers)
    }

    // ---- the weekly digest -------------------------------------------------------

    /** The section a link asked for (/digest#mergers-referred); the digest scrolls to it, then clears it. */
    var digestSection by mutableStateOf<String?>(null)

    /** The dashboard's Catch me up card, or a link to /digest (with its section, if it named one). */
    fun openDigest(section: String? = null) {
        digestSection = section
        if (!signupShown) signupShown = SignupPrompt.shows(getApplication())
        goTo(Route.Digest)
        Shortcuts.used(getApplication(), Shortcuts.DIGEST)
    }

    /**
     * Settings' "Weekly email": the digest, its signup at the top whether or
     * not it was dismissed, with the address field taking the keyboard.
     */
    fun openDigestSignup() {
        if (signup is SignupState.Sent || signup is SignupState.Failed) signup = SignupState.Idle
        signupShown = true
        signupFocus = true
        openDigest()
    }

    // ---- decision times (the site's /current-status) -----------------------------

    /** The dashboard's decision-time cards, or a link to /current-status. */
    fun openCurrentStatus() = goTo(Route.CurrentStatus)

    fun refreshCurrentStatus() {
        viewModelScope.launch { repo.refreshCurrentStatus() }
    }

    fun refreshDigest() {
        viewModelScope.launch { repo.refreshDigest() }
    }

    /**
     * Whether the digest leads with its email signup ([SignupPrompt]): not
     * for 60 days once dismissed, nor again once an address has been sent
     * (though it stays to say "Check your inbox" until you leave it).
     */
    var signupShown by mutableStateOf(SignupPrompt.shows(app))
        private set

    /** The signup's address field should take focus (and the keyboard) once drawn; it clears this. */
    var signupFocus by mutableStateOf(false)

    fun dismissDigestSignup() {
        signupShown = false
        if (signup !is SignupState.Sent) SignupPrompt.dismiss(getApplication())
        if (signup != SignupState.Sending) signup = SignupState.Idle
    }

    /** Where the digest's email signup is up to, kept while you go in and out of the digest. */
    var signup by mutableStateOf<SignupState>(SignupState.Idle)
        private set

    fun subscribeToDigest(email: String) {
        val address = email.trim()
        if (!EMAIL.matches(address)) {
            signup = SignupState.Failed("Please enter a valid email address")
            return
        }
        if (signup == SignupState.Sending) return
        signup = SignupState.Sending
        viewModelScope.launch {
            signup = when (val r = Graph.signup.subscribe(address)) {
                is SignupResult.Sent -> SignupState.Sent(address, r.message)
                    .also { SignupPrompt.signedUp(getApplication()) }
                is SignupResult.Failed -> SignupState.Failed(r.message)
            }
        }
    }

    /** "Use another address": back to the empty form. */
    fun resetDigestSignup() {
        signup = SignupState.Idle
    }

    // ---- settings ---------------------------------------------------------------

    /** The dashboard's cog, or "Additional settings in the app" from the phone's App info. */
    fun openSettings() = goTo(Route.Settings)

    var theme by mutableStateOf(Appearance.theme(app))
        private set

    fun chooseTheme(choice: ThemeChoice) {
        if (choice == theme) return
        theme = choice
        Appearance.setTheme(getApplication(), choice)
    }

    // ---- data -----------------------------------------------------------------

    fun refreshDashboard() {
        viewModelScope.launch { repo.refreshDashboard() }
    }

    fun refreshList() {
        viewModelScope.launch { repo.refreshList() }
    }

    fun detail(id: String): StateFlow<Loaded<MergerDetail>> = repo.detail(id)

    fun loadDetail(id: String) {
        viewModelScope.launch {
            repo.refreshDetail(id)
            // Reading a followed merger reads its news.
            val m = repo.detail(id).value.value ?: return@launch
            if (tracking.value.isTracked(id)) {
                store.markSeen(TrackedEvents.of(m).map { it.key })
                Notifier.cancel(getApplication(), id)
            }
            // So does reading a merger a followed industry flagged.
            store.markSeen(sync.value?.events.orEmpty().filter { it.industryCode != null && it.mergerId == id }.map { it.key })
        }
    }

    // ---- industries -----------------------------------------------------------

    fun loadIndustries() {
        viewModelScope.launch { repo.refreshIndustries() }
    }

    /** The division file [code]'s node is in. */
    fun division(code: String): StateFlow<Loaded<IndustryDivisionFile>> = repo.division(code)

    // ---- parties ----------------------------------------------------------------

    /** The shard file party [id]'s record is in. */
    fun partyShard(id: String): StateFlow<Loaded<PartyShardFile>> = repo.partyShard(id)

    fun loadParty(id: String) {
        viewModelScope.launch { repo.refreshParty(id) }
    }

    fun loadIndustry(code: String) {
        viewModelScope.launch {
            repo.refreshDivision(code)
            // Reading a followed industry reads its news.
            val node = repo.division(code).value.value?.node(code) ?: return@launch
            if (tracking.value.isIndustryTracked(code)) {
                store.markSeen(TrackedEvents.industry(node).map { it.key })
                Notifier.cancelIndustry(getApplication(), code)
            }
        }
    }

    /** Follow or unfollow an industry. Returns true if it is now followed. */
    fun toggleIndustryFollow(code: String, name: String): Boolean {
        val now = !tracking.value.isIndustryTracked(code)
        viewModelScope.launch { if (now) tracker.trackIndustry(code, name) else tracker.untrackIndustry(code) }
        return now
    }

    /** The industry list's search and type toggle: name or code, dropping zeros for the selected type. */
    fun filterIndustries(
        all: List<IndustryEntry>,
        query: String,
        type: IndustryMatterType = IndustryMatterType.ALL,
    ): List<IndustryEntry> {
        val tokens = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        return all.filter { i ->
            type.count(i) > 0 && tokens.all { it in "${i.name} ${i.code}".lowercase() }
        }.sortedByDescending { type.count(it) }
    }

    /** How many checks want the spinner up: a pull's and a quiet check's can overlap. */
    private var spinning = 0
        set(n) {
            field = n
            syncing = n > 0
        }

    /** A pull, or a check with nothing on screen yet: the spinner shows throughout. */
    fun refreshFollowing() {
        // A pull answers with the latest, whatever a quiet check is holding back.
        held.value = null
        viewModelScope.launch {
            spinning++
            try {
                tracker.sync()
            } finally {
                spinning--
            }
        }
    }

    /**
     * A pull on the Following tab: what's listed as new is taken as read (as
     * Mark all read), and the check that follows lists only what's newer.
     */
    fun pullFollowing() {
        markAllRead()
        refreshFollowing()
    }

    private var quiet: Job? = null

    /**
     * Opening the Following tab: the same check, but out of sight. Usually
     * nothing has changed (one 304) and nothing is shown at all. If something
     * has, the spinner comes up for as long as a pull's and then the list changes.
     */
    fun checkFollowing() {
        val before = sync.value
        if (before == null) return refreshFollowing()
        if (syncing || quiet?.isActive == true) return
        held.value = before
        quiet = viewModelScope.launch {
            var spun = false
            try {
                val after = tracker.sync()
                // Unless a pull has taken over meanwhile.
                if (held.value === before && after.events != before.events) {
                    spun = true
                    spinning++
                    delay(MIN_SPIN_MS)
                }
            } finally {
                if (held.value === before) held.value = null
                if (spun) spinning--
            }
        }
    }

    /** Follow or unfollow. Returns true if this is now followed. */
    fun toggleFollow(id: String): Boolean {
        val now = !tracking.value.isTracked(id)
        viewModelScope.launch { if (now) tracker.track(id) else tracker.untrack(id) }
        return now
    }

    fun markAllRead() {
        val keys = sync.value?.events?.map { it.key }.orEmpty()
        viewModelScope.launch { store.markSeen(keys) }
    }

    /** The Following screen has shown these, so the background check needn't. */
    fun markShown(keys: List<String>) {
        viewModelScope.launch { store.markNotified(keys) }
    }

    fun markSeen(keys: List<String>) {
        viewModelScope.launch { store.markSeen(keys) }
    }

    fun setAutoTrackPhase2(on: Boolean) {
        viewModelScope.launch {
            store.setAutoTrackPhase2(on)
            if (on) refreshFollowing()
        }
    }

    fun setNotifyNewFilings(on: Boolean) {
        viewModelScope.launch {
            // Start from a clean slate, so the first check records the register
            // as it stands rather than announcing all of it.
            if (on) store.setKnownIds(emptySet())
            store.setNotifyNewFilings(on)
            if (on) refreshFollowing()
        }
    }

    // ---- the merger list ------------------------------------------------------

    /** Every status the list's badges show, in the site's order of interest. */
    val statusOptions = listOf(
        Status.UNDER_ASSESSMENT,
        Status.APPROVED,
        Status.REFERRED_TO_PHASE_2,
        Status.NOT_APPROVED,
        Status.ASSESSMENT_SUSPENDED,
        Status.ASSESSMENT_CEASED,
    )

    fun applyFilter(all: List<MergerSummary>, f: ListFilter, tracked: Set<String>): List<MergerSummary> {
        val tokens = f.query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        return all.asSequence()
            .filter { f.phase == null || f.phase.test(it) }
            .filter { f.status == null || Status.displayed(it.accc_determination, it.status) == f.status }
            .filter { !f.followedOnly || it.merger_id in tracked }
            .filter { m -> tokens.isEmpty() || searchText(m).let { text -> tokens.all { it in text } } }
            .toList()
            .sortedBy(f.sort)
    }

    private val searchCache = HashMap<String, String>()

    private fun searchText(m: MergerSummary): String = searchCache.getOrPut(m.merger_id + m.page_modified_datetime) {
        buildString {
            append(m.merger_name).append(' ').append(m.merger_id)
            // Every party, as the register names it and as the site tidies it.
            (m.acquirers + m.targets + m.other_parties).forEach {
                append(' ').append(it.name)
                it.party_page?.name?.let { tidied -> append(' ').append(tidied) }
            }
            m.anzsic_codes.forEach { append(' ').append(it.name) }
        }.lowercase()
    }
}
