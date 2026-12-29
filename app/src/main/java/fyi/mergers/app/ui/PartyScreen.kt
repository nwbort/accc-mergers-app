package fyi.mergers.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fyi.mergers.app.data.IndustryPhase
import fyi.mergers.app.data.MergerSummary
import fyi.mergers.app.data.PartyRecord
import fyi.mergers.app.data.partyPageUrl

/**
 * One party, as the site's /parties/{id}: its name, the other names it's
 * filed under, what the business is (the major parties), its counts, and its
 * mergers by the part it played (acquirer, target, other), each grouped by
 * phase as an industry's are.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyScreen(vm: AppViewModel, id: String) {
    val state by remember(id) { vm.partyShard(id) }.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val toggleMerger = rememberMergerFollowToggle(vm, snackbar)
    LaunchedEffect(id) { vm.loadParty(id) }

    val file = state.value
    val party = file?.parties?.get(id)
    val name = party?.canonical_name?.ifBlank { null } ?: id

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Party") },
                navigationIcon = { BackButton(vm) },
                actions = {
                    if (party != null) {
                        IconButton(onClick = { share(context, name, partyPageUrl(id)) }) {
                            Icon(Icons.Filled.Share, contentDescription = "Share")
                        }
                    }
                    IconButton(onClick = { openUrl(context, partyPageUrl(id)) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open on mergers.fyi")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        RefreshBox(
            refreshing = state.loading && file != null,
            onRefresh = { vm.loadParty(id) },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            when {
                file == null && state.loading -> Loading()
                file == null -> Centered("Couldn't load this party. Pull down to try again.")
                // A link to a party the site no longer has (renamed, or merged into a group).
                party == null -> Centered("Party not found. It may have been renamed or grouped with another.")
                else -> PartyContent(vm, party, toggleMerger)
            }
        }
    }
}

@Composable
private fun PartyContent(vm: AppViewModel, party: PartyRecord, toggleMerger: (String) -> Unit) {
    val list by vm.list.collectAsStateWithLifecycle()
    val tracking by vm.tracking.collectAsStateWithLifecycle()
    // list.json's fuller summaries (parties, stage) where it has them.
    val summaries = remember(list.value) { list.value.orEmpty().associateBy { it.merger_id } }

    val all = remember(party) { party.mergers.byRole.flatMap { it.second } }
    var query by rememberSaveable(party.id) { mutableStateOf("") }
    val tokens = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    val roles = remember(party, tokens) {
        party.mergers.byRole.map { (label, mergers) ->
            label to mergers.filter { m ->
                val text = listOfNotNull(m.merger_name, m.merger_id, m.status, m.determination).joinToString(" ").lowercase()
                tokens.all { it in text }
            }
        }
    }
    val shownCount = roles.sumOf { it.second.size }
    val searchable = all.size > 5
    val count = party.merger_count.takeIf { it > 0 } ?: all.distinctBy { it.merger_id }.size

    LazyColumn(Modifier.fillMaxSize().testTag("party"), contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp).readable()) {
        item(key = "head") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(
                    party.canonical_name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    "$count merger${if (count == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                val others = party.otherNames
                if (others.isNotEmpty()) {
                    val shown = others.take(MAX_OTHER_NAMES)
                    val more = others.size - shown.size
                    Text(
                        "Also filed as " + shown.joinToString("; ") + if (more > 0) "; and $more more" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                party.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
                }
            }
        }

        if (count > 0) {
            item(key = "stats") {
                Column(
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatCard("Total reviews", "$count", null, Modifier.weight(1f))
                        StatCard("Phase 2 reviews", "${party.phase_2_count}", null, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatCard("Waivers", "${party.waiver_count}", null, Modifier.weight(1f))
                        StatCard("Under assessment", "${party.active_count}", null, Modifier.weight(1f))
                    }
                }
            }
        }

        if (all.isEmpty()) {
            item(key = "empty") { Centered("No mergers found for this party.") }
            return@LazyColumn
        }

        if (searchable) {
            item(key = "search") {
                Column(Modifier.padding(top = 12.dp)) {
                    SearchField(query, { query = it }, "Search this party's mergers")
                }
            }
            if (shownCount == 0) {
                item(key = "none") { Centered("No mergers match “${query.trim()}”.") }
            }
        }

        roles.filter { it.second.isNotEmpty() }.forEach { (label, mergers) ->
            item(key = "r-$label") {
                SectionTitle(label) {
                    CountPill(mergers.size)
                }
            }
            IndustryPhase.entries.forEach { phase ->
                val group = mergers.filter { IndustryPhase.of(it) == phase }
                if (group.isNotEmpty()) {
                    item(key = "g-$label-${phase.name}") { GroupHeader(phase, group.size) }
                    items(group, key = { "$label-${phase.name}-${it.merger_id}" }) { m ->
                        val summary: MergerSummary = summaries[m.merger_id] ?: m.toSummary()
                        MergerCard(
                            summary,
                            followed = tracking.isTracked(m.merger_id),
                            onClick = { vm.openMerger(m.merger_id) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                            onSwipe = { toggleMerger(m.merger_id) },
                        )
                    }
                }
            }
        }
    }
}

/** How many of a group's other names the header lists before "and N more". */
private const val MAX_OTHER_NAMES = 4
