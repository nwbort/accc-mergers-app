package fyi.mergers.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fyi.mergers.app.data.CurrentStatus
import fyi.mergers.app.data.Dates
import fyi.mergers.app.data.DecisionTimes
import fyi.mergers.app.data.SITE
import fyi.mergers.app.data.SpeedShare
import fyi.mergers.app.data.StatusWindow
import fyi.mergers.app.ui.theme.chartColors

/** The site's page for decision times. */
const val CURRENT_STATUS_URL = "$SITE/current-status"

/**
 * Decision times, the site's /current-status: how long the ACCC has been
 * taking over the matters it decided in the last 30 or 90 days, against the
 * all-time medians. The two headlines, then each kind's curve of how many
 * were done by which business day, phase 1 speed, the outcomes, and month by
 * month over the last 13. Opened from the dashboard's decision-time cards, or
 * a link to /current-status.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrentStatusScreen(vm: AppViewModel) {
    val state by vm.currentStatus.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.refreshCurrentStatus() }
    val status = state.value

    val bar = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Decision times") },
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { share(context, "How long the ACCC is taking to decide mergers", CURRENT_STATUS_URL) }) {
                        Icon(Icons.Filled.Share, contentDescription = "Share")
                    }
                    IconButton(onClick = { openUrl(context, CURRENT_STATUS_URL) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open on mergers.fyi")
                    }
                },
                scrollBehavior = bar,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        RefreshBox(
            refreshing = state.loading && status != null,
            onRefresh = vm::refreshCurrentStatus,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            when {
                status == null && state.loading -> Loading()
                status == null -> Centered("Couldn't load decision times. Pull down to try again.")
                else -> CurrentStatusContent(status)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CurrentStatusContent(status: CurrentStatus) {
    var days by rememberSaveable { mutableIntStateOf(30) }
    val w = status.window(days) ?: return
    val colors = chartColors()
    val months = DecisionTimes.months(status.monthly)

    LazyColumn(
        Modifier.fillMaxSize().testTag("current-status"),
        contentPadding = PaddingValues(bottom = 32.dp).readable(),
    ) {
        item(key = "window") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                WindowToggle(status.windows.map { it.days }, w.days) { days = it }
                status.as_at?.let {
                    Text(
                        "Matters decided in the last ${w.days} days, as at ${Dates.format(it)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        item(key = "headlines") {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                    DecisionTimeCard("Waiver", w.waivers, null, Modifier.weight(1f).fillMaxHeight())
                    DecisionTimeCard("Notification – phase 1", w.notifications, null, Modifier.weight(1f).fillMaxHeight())
                }
                status.preNotification(w.days)?.median?.let { m ->
                    ChartCard {
                        Text(
                            "Median ${median(m)} business days in pre-notification",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            "For the notifications filed in the last ${w.days} days",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        val waiverCurve = DecisionTimes.curve(w.waivers.duration_histogram)
        if (waiverCurve.isNotEmpty()) {
            item(key = "waiver-curve") {
                SectionTitle("Waivers concluded")
                ChartCard(Modifier.padding(horizontal = 16.dp)) {
                    Caption("${w.waivers.count} waiver applications decided, by business day")
                    StepCurveChart(waiverCurve, w.waivers.median, DecisionTimes.WAIVER_DEADLINE_BD, colors.waivers, "waiver applications")
                }
            }
        }
        val phase1Curve = DecisionTimes.curve(w.notifications.duration_histogram)
        if (phase1Curve.isNotEmpty()) {
            item(key = "phase1-curve") {
                SectionTitle("Phase 1 reviews concluded")
                ChartCard(Modifier.padding(horizontal = 16.dp)) {
                    Caption("${w.notifications.count} phase 1 reviews completed, by business day")
                    StepCurveChart(phase1Curve, w.notifications.median, DecisionTimes.PHASE_1_DEADLINE_BD, colors.phase1, "phase 1 reviews")
                }
            }
        }

        w.phase_1_speed?.let { speed ->
            item(key = "speed") {
                SectionTitle("Phase 1 speed")
                ChartCard(Modifier.padding(horizontal = 16.dp)) {
                    SpeedRow("By day 15", speed.day15)
                    SpeedRow("By day 20", speed.day20)
                    SpeedRow("By day 30", speed.day30)
                }
            }
        }

        w.determinations?.let { d -> determinations(w, d) }

        if (months.isNotEmpty()) {
            item(key = "trend") {
                SectionTitle("Month by month")
                ChartCard(Modifier.padding(horizontal = 16.dp)) {
                    Caption("Median business days to decide, by decision month")
                    TrendChart(months)
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.determinations(
    w: StatusWindow,
    d: fyi.mergers.app.data.WindowDeterminations,
) {
    item(key = "determinations") {
        SectionTitle("Determinations")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutcomeCard("Phase 1", DecisionTimes.phase1Order(d.phase_1), "review" to "reviews", "No phase 1 determinations in the last ${w.days} days.")
            OutcomeCard("Phase 2", DecisionTimes.phase2Order(d.phase_2), "review" to "reviews", "No phase 2 reviews concluded in the last ${w.days} days.")
            OutcomeCard("Waivers", DecisionTimes.waiverOrder(d.waivers), "waiver" to "waivers", "No waiver determinations in the last ${w.days} days.")
        }
    }
}

@Composable
private fun OutcomeCard(title: String, slices: List<Pair<String, Int>>, noun: Pair<String, String>, empty: String) {
    ChartCard {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 10.dp))
        if (slices.isEmpty()) {
            Text(empty, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            OutcomeRing(slices, noun)
        }
    }
}

/** Last 30 days or last 90: Expressive's connected button group, as Settings' theme choice. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WindowToggle(windows: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        windows.forEachIndexed { i, d ->
            ToggleButton(
                checked = d == selected,
                onCheckedChange = { onPick(d) },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    windows.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
            ) {
                Text("Last $d days")
            }
        }
    }
}

@Composable
private fun ChartCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) { content() }
    }
}

@Composable
private fun Caption(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
private fun SpeedRow(label: String, share: SpeedShare) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(84.dp))
        LinearProgressIndicator(
            progress = { (share.percentage / 100).toFloat() },
            modifier = Modifier.weight(1f),
            color = chartColors().phase1,
        )
        Text(
            "${median(share.percentage)}% (${share.count})",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 12.dp).width(84.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}
