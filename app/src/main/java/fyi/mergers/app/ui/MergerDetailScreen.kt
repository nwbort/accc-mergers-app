package fyi.mergers.app.ui

import androidx.compose.ui.semantics.stateDescription
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.derivedStateOf
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.toShape
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.animation.core.Animatable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fyi.mergers.app.Shortcuts
import fyi.mergers.app.data.Dates
import fyi.mergers.app.data.MergerDetail
import fyi.mergers.app.data.displayParties
import fyi.mergers.app.data.MergerEvent
import fyi.mergers.app.data.MergerIds
import fyi.mergers.app.data.PreNotification
import fyi.mergers.app.data.PreNotificationSummary
import fyi.mergers.app.data.Reasons
import fyi.mergers.app.data.Status
import fyi.mergers.app.data.determinationDocUrl
import fyi.mergers.app.data.documentUrl
import fyi.mergers.app.data.headerStatus
import fyi.mergers.app.data.mergerPageUrl
import fyi.mergers.app.data.outcomeInput
import fyi.mergers.app.data.outcomeText
import fyi.mergers.app.data.phase2DeterminationDocUrl
import fyi.mergers.app.data.stageLabel
import fyi.mergers.app.data.tribunalDecision
import fyi.mergers.app.data.tribunalDecisionDocUrl
import fyi.mergers.app.notify.Notifier
import fyi.mergers.app.tracking.TrackedEvents
import fyi.mergers.app.ui.theme.AppealIndigo
import fyi.mergers.app.ui.theme.confidenceColor
import fyi.mergers.app.ui.theme.reasonsColors
import fyi.mergers.app.ui.theme.relatedMergerColors
import fyi.mergers.app.ui.theme.statusColors
import fyi.mergers.app.ui.theme.statusGlyphColors
import fyi.mergers.app.ui.theme.isDarkTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MergerDetailScreen(vm: AppViewModel, id: String) {
    val state by remember(id) { vm.detail(id) }.collectAsStateWithLifecycle()
    val tracking by vm.tracking.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(id) { vm.loadDetail(id) }

    val m = state.value
    val followed = tracking.isTracked(id)
    // The launcher's merger shortcut: the one last opened.
    val name = m?.merger_name
    LaunchedEffect(id, name) { if (name != null) Shortcuts.openedMerger(context, id, name) }
    // Not a failure to load: a followed id still waiting, or a well-formed one
    // the register doesn't list (a link to it, say).
    val register by vm.list.collectAsStateWithLifecycle()
    val unlisted = tracking.isAwaiting(id) ||
        MergerIds.parse(id) == id && register.value?.none { it.merger_id == id } == true
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    val haptic = rememberFollowHaptics()
    val toggleFollow = {
        val now = vm.toggleFollow(id)
        haptic(now)
        if (now && Notifier.needsPermission(context)) {
            notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(if (now) "Following: you'll be notified of updates" else "No longer following")
        }
        Unit
    }

    // Once the header has scrolled away, the bar takes its colour and the
    // merger's name, so the page keeps saying what it is.
    val listState = rememberLazyListState()
    val collapsed by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    val (headerFill, headerInk) = m?.let { headerColors(it) }
        ?: (MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.onSurface)
    val showName = collapsed && m != null
    val barFill by animateColorAsState(
        if (showName) headerFill else MaterialTheme.colorScheme.surface,
        MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "bar",
    )
    val barInk by animateColorAsState(
        if (showName) headerInk else MaterialTheme.colorScheme.onSurface,
        MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "barInk",
    )
    // The actions float at the foot of the page and tuck away while you read down.
    val toolbar = FloatingToolbarDefaults.exitAlwaysScrollBehavior(exitDirection = FloatingToolbarExitDirection.Bottom)

    Scaffold(
        modifier = Modifier.nestedScroll(toolbar),
        contentWindowInsets = WindowInsets(0),
        // Clear of the floating toolbar, with room between.
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = 96.dp)) },
        topBar = {
            TopAppBar(
                title = {
                    AnimatedContent(
                        targetState = if (showName) m.merger_name else id,
                        transitionSpec = {
                            (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
                        },
                        label = "title",
                    ) { title ->
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { vm.back() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = barFill,
                    titleContentColor = barInk,
                    navigationIconContentColor = barInk,
                ),
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            RefreshBox(
                refreshing = state.loading && m != null,
                onRefresh = { vm.loadDetail(id) },
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    m == null && state.loading -> Loading()
                    m == null && unlisted -> LazyColumn(Modifier.fillMaxSize()) {
                        item { NotOnRegister(vm, id, followed, Modifier.padding(top = 8.dp)) }
                    }
                    m == null -> Centered("Couldn't load $id. Pull down to try again.")
                    else -> Detail(vm, m, listState)
                }
            }
            if (m != null) {
                HorizontalFloatingToolbar(
                    expanded = true,
                    scrollBehavior = toolbar,
                    colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = -FloatingToolbarDefaults.ScreenOffset),
                ) {
                    // Fills and morphs from round to square-ish when on, on a spring.
                    FilledIconToggleButton(
                        checked = followed,
                        onCheckedChange = { toggleFollow() },
                        shapes = IconButtonDefaults.toggleableShapes(),
                    ) {
                        Icon(
                            if (followed) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = if (followed) "Unfollow" else "Follow",
                        )
                    }
                    IconButton(onClick = { share(context, m.merger_name, mergerPageUrl(id)) }) {
                        Icon(Icons.Filled.Share, contentDescription = "Share")
                    }
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open in browser")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Open on mergers.fyi") },
                                onClick = { menu = false; openUrl(context, mergerPageUrl(id)) },
                            )
                            m.url?.let { url ->
                                DropdownMenuItem(
                                    text = { Text("Open on the ACCC register") },
                                    onClick = { menu = false; openUrl(context, url) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Detail(vm: AppViewModel, m: MergerDetail, listState: LazyListState) {
    val context = LocalContext.current
    val events = remember(m) { m.events.sortedWith(compareByDescending<MergerEvent> { it.date ?: "" }) }
    val upcoming = remember(m) { TrackedEvents.upcoming(m).sortedBy { it.date } }
    // The latest determination's reasons lead the page; its timeline row then
    // doesn't repeat them.
    val decision = remember(events) {
        events.firstNotNullOfOrNull { e ->
            Reasons.forEvent(e).takeIf { e.is_determination_event && it.isNotEmpty() }?.let { e to it }
        }
    }

    // Room at the foot for the floating toolbar.
    LazyColumn(Modifier.fillMaxSize().testTag("detail"), state = listState, contentPadding = PaddingValues(bottom = 104.dp).readable()) {
        item {
            // Scrolling away, the header recedes: it fades and shrinks a little
            // as it goes, behind the facts sliding up over it.
            Header(
                m,
                Modifier.graphicsLayer {
                    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
                    if (info != null && info.size > 0) {
                        val gone = (-info.offset).toFloat().coerceAtLeast(0f) / info.size
                        alpha = 1f - 0.7f * gone
                        scaleX = 1f - 0.08f * gone
                        scaleY = scaleX
                        translationY = info.size * gone * 0.4f
                    }
                },
            )
        }

        item { Facts(m) }

        decision?.let { (e, reasons) ->
            item { ReasonsCard(m, e, reasons) }
        }

        if (upcoming.isNotEmpty()) {
            item { SectionTitle("Coming up") }
            items(upcoming, key = { "up-" + it.key }) { e ->
                val whenText = listOfNotNull(
                    Dates.formatSittingTime(e.date, e.time),
                    Dates.upcoming(e.date, e.endDate)?.replaceFirstChar { it.uppercase() },
                ).joinToString(" · ").ifEmpty { null }
                ListRow(
                    title = e.title,
                    subtitle = whenText,
                    trailing = Dates.span(e.date, e.endDate),
                    onClick = {},
                )
            }
        }

        m.related_merger?.let { related ->
            related.merger_id?.let { relatedId ->
                item { RelatedMergerCard(related.text, related.merger_name, relatedId) { vm.openRelatedMerger(relatedId) } }
            }
        }

        m.merger_description?.takeIf { it.isNotBlank() }?.let { desc ->
            item {
                SectionTitle("About the acquisition")
                Expandable(desc)
            }
        }

        item { Parties(m, onParty = vm::openParty) }

        if (m.anzsic_codes.isNotEmpty()) {
            item {
                SectionTitle("Industries")
                Chips(m.anzsic_codes.map { "${it.name} (${it.code})" to { vm.openIndustry(it.code) } })
            }
        }

        if (m.comments.isNotEmpty()) {
            item { SectionTitle("Commentary") }
            items(m.comments) { c ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Prose(c.commentary)
                        val by = listOfNotNull(c.author, Dates.format(c.date)).joinToString(" · ")
                        if (by.isNotEmpty()) {
                            Text(by, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }
        }

        (m.appeals.ifEmpty { listOfNotNull(m.appeal) }).forEach { a ->
            item {
                SectionTitle("Tribunal review")
                val outcomeLabel = a.outcome?.let {
                    Status.appealOutcomeLabel(it) ?: it.replace('_', ' ').replaceFirstChar(Char::uppercase)
                }
                val dueRow = if (a.status != "concluded") {
                    Dates.format(a.decision_due_date)?.let { d ->
                        val ext = a.extension_days?.takeIf { it > 0 }?.let { " (incl. $it-day extension)" } ?: ""
                        FactRow("Decision due", "$d$ext")
                    }
                } else null
                InfoCard(
                    listOfNotNull(
                        a.tribunal_number?.let { FactRow("Matter", it) },
                        a.appellant?.let { FactRow("Applicant", it) },
                        FactRow("Status", if (a.status == "concluded") "Concluded" else "Current"),
                        outcomeLabel?.let { FactRow("Outcome", it) },
                        Dates.format(a.filed_date)?.let { FactRow("Filed", it) },
                        Dates.format(a.hearing_date)?.let { start ->
                            FactRow("Hearing", Dates.format(a.hearing_end_date)?.let { "$start – $it" } ?: start)
                        },
                        dueRow,
                        Dates.format(a.concluded_date)?.let { FactRow("Concluded", it) },
                    ),
                    links = listOfNotNull(
                        a.tribunalDecisionDocUrl()?.let { "Tribunal determination" to it },
                        a.tribunal_url?.let { "Tribunal page" to it },
                    ),
                )
            }
        }

        m.judicial_reviews.forEach { r ->
            item {
                SectionTitle("Federal Court judicial review")
                InfoCard(
                    listOfNotNull(
                        r.case_number?.let { FactRow("File", it) },
                        r.applicant?.let { FactRow("Applicant", it) },
                        r.court?.let { FactRow("Court", it) },
                        FactRow("Status", if (r.status == "concluded") "Concluded" else "Current"),
                        r.outcome?.let { FactRow("Outcome", it.replace('_', ' ').replaceFirstChar(Char::uppercase)) },
                        Dates.format(r.filed_date)?.let { FactRow("Filed", it) },
                    ),
                    links = listOfNotNull(r.case_url?.let { "Court file" to it }),
                )
            }
        }

        if (events.isNotEmpty()) {
            val preNotification = PreNotification.start(m.pre_notification_summary)
            item { SectionTitle("Timeline") }
            items(events.size) { i ->
                EventRow(events[i], last = i == events.lastIndex && preNotification == null, withReasons = events[i] !== decision?.first) { url ->
                    openUrl(context, url)
                }
            }
            // It comes before anything on the register, so it's always the last row.
            preNotification?.let { start ->
                item { PreNotificationRow(start, m.pre_notification_summary) }
            }
        }

        if (m.same_party_mergers.isNotEmpty()) {
            item { SectionTitle("Other matters between these parties") }
            items(m.same_party_mergers, key = { "same-" + it.merger_id }) { s ->
                val sub = listOfNotNull(
                    s.label?.takeIf { it.isNotBlank() },
                    s.merger_id,
                    Dates.format(s.effective_notification_datetime)?.let { "Notified $it" },
                ).joinToString(" · ")
                ListRow(
                    s.merger_name,
                    sub,
                    null,
                    onClick = { vm.openRelatedMerger(s.merger_id) },
                    leading = (s.accc_determination ?: s.status)?.let { { StatusBadge(it) } },
                )
            }
        }

        if (m.similar_mergers.isNotEmpty()) {
            item { SectionTitle("Similar mergers") }
            items(m.similar_mergers, key = { "sim-" + it.merger_id }) { s ->
                ListRow(
                    s.merger_name,
                    s.merger_id,
                    null,
                    onClick = { vm.openRelatedMerger(s.merger_id) },
                    // Decided matters show their outcome; live ones their status
                    // (under assessment, referred to phase 2 and so on).
                    leading = (s.accc_determination ?: s.status)?.let { { StatusBadge(it) } },
                )
            }
        }
    }
}

/**
 * The title block, filled with the colour of what the matter is carrying, as
 * the site's detail page: a deep fill once decided (indigo while under
 * appeal), a pale tint of the status colour while it runs.
 */
@Composable
private fun headerColors(m: MergerDetail): Pair<Color, Color> {
    val header = m.outcomeInput().headerStatus()
    val decided = header?.decided == true
    val colors = statusColors(header?.label ?: m.status)
    val underReview = m.under_appeal || m.under_judicial_review
    return when {
        decided && underReview -> AppealIndigo.fill to AppealIndigo.onFill
        decided -> colors.fill to colors.onFill
        // Still running: a tint of the status, opaque so the top bar can wear it
        // too. In the dark the deep fill would wash out to grey, so it's the
        // lighter glyph shade, and a stronger tint of it.
        else -> {
            val tint = if (isDarkTheme()) statusGlyphColors(header?.label ?: m.status).fill.copy(alpha = 0.22f)
            else colors.fill.copy(alpha = 0.14f)
            tint.compositeOver(MaterialTheme.colorScheme.surface) to MaterialTheme.colorScheme.onSurface
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Header(m: MergerDetail, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val input = m.outcomeInput()
    val header = input.headerStatus()
    val decided = header?.decided == true
    val (bg, fg) = headerColors(m)
    val tribunalDocUrl = remember(m) { m.tribunalDecisionDocUrl() }
    val statusLine = listOfNotNull(
        input.outcomeText(),
        input.stageLabel(),
        "Waiver".takeIf { m.is_waiver },
        "Under appeal".takeIf { m.under_appeal },
        "Under judicial review".takeIf { m.under_judicial_review },
    ).joinToString(" · ")

    // The outcome's own shape (as its glyph in lists), large and faint,
    // turning into place behind the title on a spring.
    val turn = remember(m.merger_id) { Animatable(-45f) }
    val spring = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(m.merger_id) { turn.animateTo(0f, spring) }
    val shape = outcomeShape(header?.label ?: m.status).toShape()

    Box(
        modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .sharedMerger(m.merger_id)
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(bg),
    ) {
        // Drawn to the content's height, not its own: the shape bleeds off the corner.
        Box(
            Modifier
                .matchParentSize()
                .wrapContentSize(Alignment.TopEnd, unbounded = true)
                .offset(x = 40.dp, y = (-36).dp)
                .requiredSize(160.dp)
                .graphicsLayer { rotationZ = turn.value }
                .clip(shape)
                .background(fg.copy(alpha = 0.10f)),
        )
        Column(Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
            Text(
                statusLine.uppercase(),
                color = fg,
                style = MaterialTheme.typography.labelMediumEmphasized,
                letterSpacing = 0.8.sp,
            )
            Text(
                m.merger_name,
                color = fg,
                style = MaterialTheme.typography.headlineSmallEmphasized,
                modifier = Modifier.padding(top = 8.dp).semantics { heading() },
            )
            // The Tribunal's decision is the one that now stands, so its link
            // stands out in the header (as on the site's MergerDetail).
            if (tribunalDocUrl != null) {
                Button(
                    onClick = { openUrl(context, tribunalDocUrl) },
                    colors = if (decided) {
                        ButtonDefaults.buttonColors(containerColor = fg, contentColor = bg)
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.padding(top = 14.dp),
                ) {
                    Text("Tribunal determination")
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

private data class FactRow(
    val label: String,
    val value: String,
    val note: String? = null,
    val url: String? = null,
    /** Set when the value is an estimate: an [EstimatedMark] goes under it. */
    val estimate: PreNotificationSummary? = null,
)

private fun sameDay(a: String?, b: String?): Boolean =
    a != null && b != null && a.take(10) == b.take(10)

@Composable
private fun Facts(m: MergerDetail) {
    val determinationDate = m.determination_publication_date
    val tribunalDecision = remember(m) { m.tribunalDecision() }
    val facts = buildList {
        Dates.format(m.effective_notification_datetime)?.let {
            add(FactRow(if (m.is_waiver) "Applied" else "Notified", it))
        }
        Dates.format(m.original_notification_datetime)
            ?.takeIf { m.original_notification_datetime?.take(10) != m.effective_notification_datetime?.take(10) }
            ?.let { add(FactRow("First notified", it)) }
        m.pre_notification_summary?.let { s ->
            val start = PreNotification.start(s)
            when {
                start != null -> add(FactRow("Pre-notification", start, estimate = s))
                PreNotification.none(s) -> add(FactRow("Pre-notification", "Little or none", estimate = s))
            }
        }
        if (m.phase_1_determination == Status.REFERRED_TO_PHASE_2) {
            Dates.format(m.phase_1_determination_date)?.let { add(FactRow("Referred to phase 2", it)) }
        }
        m.phase_2_determination?.let { det ->
            add(FactRow("Phase 2 determination", det, Dates.format(m.phase_2_determination_date), m.phase2DeterminationDocUrl()))
        }
        Dates.format(m.public_benefit_application_date)?.let { add(FactRow("Public benefit application", it)) }
        // Almost always a week after notification, so only worth a row while it's still to come.
        m.consultation_response_due_date?.takeIf { (Dates.daysUntil(it) ?: -1) >= 0 }
            ?.let(Dates::format)?.let { add(FactRow("Consultation responses due", it)) }
        if (tribunalDecision != null) {
            // Two bodies have now decided, so name each rather than a bare "Determined".
            // Leave out the ACCC row when it is the Phase 2 determination already listed above.
            if (m.accc_determination != null && !(m.phase_2_determination != null &&
                    sameDay(m.phase_2_determination_date, determinationDate))
            ) {
                add(FactRow("ACCC determination", m.accc_determination, Dates.format(determinationDate), m.determinationDocUrl()))
            }
            add(FactRow("Tribunal determination", tribunalDecision.outcome, Dates.format(tribunalDecision.date), m.tribunalDecisionDocUrl()))
        } else if (determinationDate != null) {
            Dates.format(determinationDate)?.let { add(FactRow("Determined", it)) }
        } else {
            val past = (Dates.daysUntil(m.end_of_determination_period) ?: 0) < 0 && m.status == Status.UNDER_ASSESSMENT
            Dates.format(m.end_of_determination_period)?.let {
                add(FactRow(if (past) "Determination was due" else "Determination due", it))
            }
        }
        m.phase_1_estimate?.takeIf { determinationDate == null && !m.is_waiver }?.expected_business_days?.let { days ->
            val range = m.phase_1_estimate.range_business_days.takeIf { it.size == 2 }?.let { " (${it[0]}–${it[1]})" } ?: ""
            add(FactRow("Typical phase 1", "$days business days$range"))
        }
        Dates.format(m.ceased_date)?.let { add(FactRow("Ceased", it)) }
        m.stage?.let { add(FactRow("Stage", it)) }
    }
    InfoCard(facts)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InfoCard(rows: List<FactRow>, links: List<Pair<String, String>> = emptyList()) {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Column(Modifier.padding(vertical = 6.dp)) {
            rows.forEachIndexed { i, row ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh)
                val rowModifier = if (row.url != null) {
                    Modifier.fillMaxWidth().clickable(onClickLabel = "Open ${row.label} document") { openUrl(context, row.url) }
                } else {
                    Modifier.fillMaxWidth()
                }
                Row(rowModifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(
                        row.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(0.42f),
                    )
                    Column(Modifier.weight(0.58f)) {
                        Text(
                            row.value,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (row.url != null) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (row.url != null) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                        )
                        row.note?.let { note ->
                            Text(
                                note,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        row.estimate?.let { EstimatedMark(it, Modifier.padding(top = 2.dp)) }
                    }
                }
            }
            if (links.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    links.forEach { (label, url) ->
                        TextButton(onClick = { openUrl(context, url) }) {
                            Text(label)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * The merger this one is paired with (the notification a declined waiver was
 * re-filed as, and so on), as the site's amber link: the pair's own wording,
 * then the other matter's name and number, on a card that reads as a button.
 */
@Composable
private fun RelatedMergerCard(label: String, name: String?, id: String, onClick: () -> Unit) {
    val colors = relatedMergerColors()
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = colors.fill.compositeOver(MaterialTheme.colorScheme.surface),
            contentColor = colors.onFill,
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("related-merger"),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    listOfNotNull(name?.takeIf { it.isNotBlank() }, id).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/**
 * Long prose cut short, with "Read more". A tap anywhere on it opens or
 * closes it, not only on the words at its foot.
 */
@Composable
private fun Expandable(text: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val long = text.length > 600
    Column(
        Modifier.padding(horizontal = 16.dp)
            .then(if (long) Modifier.toggleOnTap(expanded, "Read more") { expanded = !expanded } else Modifier)
            .animateContentSize(),
    ) {
        if (!long || expanded) {
            Prose(text)
        } else {
            Prose(text.take(600).substringBeforeLast(' ') + "…")
        }
        if (long) MoreToggle(expanded, "Read more")
    }
}

/**
 * The whole of a cut-short block opens or closes it on a tap: TalkBack
 * reads it as one button, saying what it does and whether it's open. Not
 * clipped (the ripple keeps to the block anyway): a clip at the text's edge
 * shaves the overhang off a first letter such as "B".
 */
private fun Modifier.toggleOnTap(expanded: Boolean, more: String, toggle: () -> Unit): Modifier =
    clickable(onClickLabel = if (expanded) "Show less" else more, onClick = toggle)
        .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }

/** "Read more" or "Show less" at the foot of a block [toggleOnTap] opens. */
@Composable
private fun MoreToggle(expanded: Boolean, more: String, color: Color = MaterialTheme.colorScheme.primary) {
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (expanded) "Show less" else more, style = MaterialTheme.typography.labelLarge, color = color)
        Icon(
            if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun Parties(m: MergerDetail, onParty: (String) -> Unit) {
    val groups = listOf("Acquirers" to m.acquirers, "Targets" to m.targets, "Other parties" to m.other_parties)
        .filter { it.second.isNotEmpty() }
    if (groups.isEmpty()) return
    SectionTitle("Parties")
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        groups.forEach { (label, parties) ->
            Column {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                parties.displayParties().forEach { p ->
                    PartyLine(p.name, onClick = p.pageId?.let { id -> { onParty(id) } })
                }
            }
        }
    }
}

/**
 * A party by name, a link to its page where the site has one (the site's
 * MergerDetail links the same ones). The register's identifier isn't shown:
 * for a foreign company it can be a long description ("Netherlands Chamber
 * of Commerce Business Register Number …") that squeezed the name to a
 * letter a line.
 */
@Composable
private fun PartyLine(name: String, onClick: (() -> Unit)?) {
    if (onClick == null) {
        Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
        return
    }
    Text(
        name,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClickLabel = "Open party", onClick = onClick)
            .padding(vertical = 2.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(labels: List<Pair<String, () -> Unit>>) {
    FlowRow(
        Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEach { (label, onClick) ->
            AssistChip(onClick = onClick, label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) })
        }
    }
}

/** One event on the timeline: a dot and a line, its date, title, document and the reasons. */
@Composable
private fun EventRow(e: MergerEvent, last: Boolean, withReasons: Boolean = true, open: (String) -> Unit) {
    val doc = documentUrl(e.url_gh, e.url)
    var expanded by rememberSaveable(e.date, e.title) { mutableStateOf(false) }
    val reasons: List<Reasons.Block> = remember(e, withReasons) { if (withReasons) Reasons.forEvent(e) else emptyList() }
    val accent = when {
        e.is_appeal -> AppealIndigo.fill
        e.is_determination_event -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp)) {
        Column(Modifier.width(20.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 6.dp).size(10.dp).clip(CircleShape).background(accent))
            if (!last) {
                Box(Modifier.width(2.dp).weight(1f).background(MaterialTheme.colorScheme.outlineVariant))
            }
        }
        Column(
            Modifier.weight(1f).padding(start = 8.dp, bottom = 14.dp)
                .then(if (doc != null) Modifier.clickable(onClickLabel = "Open document") { open(doc) } else Modifier),
        ) {
            Text(
                Dates.format(e.date) ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                e.display_title ?: e.title ?: "",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (e.is_determination_event) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (doc != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                    Text(
                        " Open document",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (reasons.isNotEmpty()) {
                Row(
                    Modifier
                        .padding(top = 4.dp)

                        .clickable(onClickLabel = if (expanded) "Hide reasons" else "Show reasons") { expanded = !expanded }
                        .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (expanded) "Hide reasons" else "Show reasons",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                        if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (expanded) {
                    Column(
                        Modifier.padding(top = 6.dp).clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        reasons.forEach { ReasonBlock(it) }
                    }
                }
            }
        }
    }
}

/**
 * The timeline's foot: when pre-notification is estimated to have begun. Its
 * dot is hollow, as it isn't an event on the register.
 */
@Composable
private fun PreNotificationRow(start: String, summary: PreNotificationSummary?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("pre-notification")) {
        Box(Modifier.width(20.dp), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.padding(top = 6.dp).size(10.dp).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
        }
        Column(Modifier.weight(1f).padding(start = 8.dp, bottom = 14.dp)) {
            Text(start, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Pre-notification", style = MaterialTheme.typography.bodyMedium)
            EstimatedMark(summary)
        }
    }
}

/**
 * "Estimated", over a dotted rule in the colour of its confidence, as the
 * site's pre-notification card marks its date. The rating itself shows on a
 * tap (or under a mouse), and TalkBack reads it with the word.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EstimatedMark(summary: PreNotificationSummary?, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.labelSmall
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val rating = PreNotification.confidence(summary)
    if (rating == null) {
        Text("Estimated", style = style, color = ink, modifier = modifier)
        return
    }
    val rule = confidenceColor(summary?.confidence)
    val tooltip = rememberTooltipState()
    val scope = rememberCoroutineScope()
    TooltipBox(
        // Below, as above would cover the date and title it is about.
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(rating) } },
        state = tooltip,
        modifier = modifier,
    ) {
        Text(
            "Estimated",
            style = style,
            color = ink,
            modifier = Modifier
                .clickable(onClickLabel = "Show confidence") { scope.launch { tooltip.show() } }
                .semantics { contentDescription = "Estimated, ${rating.lowercase()}" }
                .drawBehind {
                    val dot = 2.dp.toPx()
                    val y = size.height - dot / 2
                    drawLine(
                        rule,
                        Offset(dot / 2, y),
                        Offset(size.width, y),
                        strokeWidth = dot,
                        cap = StrokeCap.Round,
                        // Dashes of no length, so each is only its round cap.
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, 2 * dot)),
                    )
                }
                .padding(bottom = 4.dp),
        )
    }
}

/**
 * The latest determination's reasons, as a card under the facts: the first
 * few blocks, and the rest behind "Read all reasons" when there are more.
 * Green for a merger let through, red for one refused ([reasonsColors]).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReasonsCard(m: MergerDetail, e: MergerEvent, reasons: List<Reasons.Block>) {
    var expanded by rememberSaveable(e.date, e.title) { mutableStateOf(false) }
    val long = reasons.size > REASONS_PREVIEW
    val shown = if (long && !expanded) reasons.take(REASONS_PREVIEW) else reasons
    val colors = reasonsColors(m.outcomeInput().headerStatus()?.label ?: m.status)
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.fill, contentColor = colors.onFill),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = if (long) 2.dp else 16.dp)
                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Why the ACCC decided",
                style = MaterialTheme.typography.titleMediumEmphasized,
                modifier = Modifier.semantics { heading() },
            )
            // The reasons themselves, and "Read all reasons" under them: a tap
            // anywhere on them opens or closes the rest.
            Column(
                Modifier.then(
                    if (long) Modifier.toggleOnTap(expanded, "Read all reasons") { expanded = !expanded }
                    else Modifier,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                shown.forEach { ReasonBlock(it) }
                if (long) MoreToggle(expanded, "Read all reasons", LocalContentColor.current)
            }
        }
    }
}

private const val REASONS_PREVIEW = 3

/** One block of a determination's reasons: a heading, a paragraph or a list. */
@Composable
private fun ReasonBlock(b: Reasons.Block) {
    val body = MaterialTheme.typography.bodySmall
    when (b) {
        is Reasons.Block.Heading -> Text(b.text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        is Reasons.Block.Paragraph -> Text(if (b.number != null) "${b.number}  ${b.text}" else b.text, style = body)
        is Reasons.Block.Bullets -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            b.items.forEach { item ->
                ListItemRow("•", item.text)
                item.children.forEach { child ->
                    Box(Modifier.padding(start = 14.dp)) { ListItemRow("◦", child) }
                }
            }
        }
        is Reasons.Block.Lettered -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            b.items.forEach { (letter, text) -> ListItemRow(letter, text, bold = true) }
        }
    }
}

@Composable
private fun ListItemRow(marker: String, text: String, bold: Boolean = false) {
    Row {
        Text(
            marker,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal,
            modifier = Modifier.padding(end = 6.dp),
        )
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}
