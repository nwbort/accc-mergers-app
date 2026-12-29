package fyi.mergers.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import fyi.mergers.app.data.DigestColor
import fyi.mergers.app.data.IndustryPhase
import fyi.mergers.app.data.RecentEventType
import fyi.mergers.app.data.Status

/** The site's own colours (tailwind.config.js): primary #335145, accent #10b981. */
val Brand = Color(0xFF335145)
val Accent = Color(0xFF10B981)

internal val Light = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD4E8DC),
    onPrimaryContainer = Color(0xFF0E2A1E),
    secondary = Color(0xFF047857),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = Color(0xFF4338CA),
    background = Color(0xFFF8FAF9),
    surface = Color(0xFFF8FAF9),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF2F5F3),
    surfaceContainer = Color(0xFFECF0EE),
    surfaceContainerHigh = Color(0xFFE6EBE8),
    surfaceContainerHighest = Color(0xFFE0E6E3),
)

internal val Dark = darkColorScheme(
    primary = Color(0xFF9FD3B8),
    onPrimary = Color(0xFF053824),
    primaryContainer = Brand,
    onPrimaryContainer = Color(0xFFD4E8DC),
    secondary = Color(0xFF6EE7B7),
    onSecondary = Color(0xFF003824),
    secondaryContainer = Color(0xFF065F46),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = Color(0xFFA5B4FC),
    background = Color(0xFF101614),
    surface = Color(0xFF101614),
    surfaceContainerLowest = Color(0xFF0B100E),
    surfaceContainerLow = Color(0xFF181F1C),
    surfaceContainer = Color(0xFF1C2420),
    surfaceContainerHigh = Color(0xFF262E2A),
    surfaceContainerHighest = Color(0xFF313935),
)

/** Whether the app is drawing dark: the setting, or the phone's when it's [ThemeChoice.SYSTEM]. */
private val LocalDark = staticCompositionLocalOf { false }

/** Use this, not [isSystemInDarkTheme], for colours that differ between light and dark. */
@Composable
@ReadOnlyComposable
fun isDarkTheme(): Boolean = LocalDark.current

/**
 * Material 3 Expressive's rounder corners: cards (medium) at 20, sheets and
 * hero blocks (extraLarge) at 32.
 */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/**
 * Material 3 Expressive: springy motion (MotionScheme.expressive, which every
 * M3 component and the app's own [androidx.compose.material3.MaterialTheme.motionScheme]
 * animations follow), [AppShapes], and the emphasized type styles alongside the usual ones.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MergersTheme(choice: ThemeChoice = ThemeChoice.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (choice) {
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
    }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialExpressiveTheme(
            colorScheme = if (dark) Dark else Light,
            motionScheme = MotionScheme.expressive(),
            shapes = AppShapes,
            content = content,
        )
    }
}

/** A status's fill and the text on it, as the site's solid badges (SOLID_STATUS_COLORS). */
data class StatusColors(val fill: Color, val onFill: Color)

private val emerald = StatusColors(Color(0xFF047857), Color.White)
private val red = StatusColors(Color(0xFFB91C1C), Color.White)

fun statusColors(label: String?): StatusColors = when (label) {
    Status.APPROVED, Status.NOT_OPPOSED, Status.APPROVED_WITH_CONDITIONS -> emerald
    Status.NOT_APPROVED, Status.DECLINED -> red
    Status.REFERRED_TO_PHASE_2 -> StatusColors(Color(0xFFFBBF24), Color(0xFF451A03))
    Status.UNDER_ASSESSMENT -> StatusColors(Brand, Color.White)
    Status.ASSESSMENT_SUSPENDED -> StatusColors(Color(0xFFC2410C), Color.White)
    Status.ASSESSMENT_CEASED -> StatusColors(Color(0xFF7E22CE), Color.White)
    else -> StatusColors(Color(0xFF4B5563), Color.White)
}

/**
 * Behind a card as it's swiped (SwipeToFollow): a wash of the card's own
 * [accent] (its status, or its digest section), stronger to follow than to
 * unfollow, and the ink for the icon and words on it.
 */
fun swipeBackingColors(accent: Color, followed: Boolean, dark: Boolean): StatusColors {
    val scheme = if (dark) Dark else Light
    val alpha = when {
        followed -> 0.12f
        dark -> 0.24f
        else -> 0.30f
    }
    return StatusColors(
        accent.copy(alpha = alpha).compositeOver(scheme.surfaceContainerHigh),
        if (followed) scheme.onSurfaceVariant else scheme.onSurface,
    )
}

/**
 * A status as a glyph or tint, which in the dark can't be the solid fill: the
 * brand's deep green vanishes on a near-black card, and amber glares. Light
 * keeps [statusColors]; dark takes Tailwind's 300 shade of each family with
 * its 900 as the ink, as the event tiles do.
 */
@Composable
fun statusGlyphColors(label: String?): StatusColors = statusGlyphColors(label, isDarkTheme())

/** [statusGlyphColors] for a given theme, outside composition (the contrast tests). */
fun statusGlyphColors(label: String?, dark: Boolean): StatusColors {
    val c = statusColors(label)
    if (!dark) return c
    return when (c.fill) {
        emerald.fill -> StatusColors(Color(0xFF6EE7B7), Color(0xFF064E3B))
        red.fill -> StatusColors(Color(0xFFFCA5A5), Color(0xFF7F1D1D))
        Color(0xFFFBBF24) -> StatusColors(Color(0xFFFCD34D), Color(0xFF451A03))
        Brand -> StatusColors(Color(0xFF9FD3B8), Color(0xFF053824))
        Color(0xFFC2410C) -> StatusColors(Color(0xFFFDBA74), Color(0xFF7C2D12))
        Color(0xFF7E22CE) -> StatusColors(Color(0xFFD8B4FE), Color(0xFF581C87))
        else -> StatusColors(Color(0xFFD1D5DB), Color(0xFF1F2937))
    }
}

/**
 * The card of a decided merger's reasons: the scheme's green container, or
 * red for a merger the ACCC refused (Tailwind's red 100 under red 950; in
 * the dark, red 900 under red 50, as the green's 800 under 50).
 */
@Composable
fun reasonsColors(label: String?): StatusColors = reasonsColors(label, isDarkTheme())

fun reasonsColors(label: String?, dark: Boolean): StatusColors = when (label) {
    Status.NOT_APPROVED, Status.DECLINED ->
        if (dark) StatusColors(Color(0xFF7F1D1D), Color(0xFFFEF2F2))
        else StatusColors(Color(0xFFFEE2E2), Color(0xFF450A0A))
    else -> (if (dark) Dark else Light).let { StatusColors(it.secondaryContainer, it.onSecondaryContainer) }
}

/**
 * The link to a related merger (the one a waiver was re-filed as, and so on):
 * amber, as the site's, but a shade deeper than its 50 so it reads as a
 * button. Tailwind's amber 100 under 900; in the dark, a wash of amber 300
 * under amber 200 (the fill is translucent: lay it over the surface).
 */
@Composable
fun relatedMergerColors(): StatusColors = relatedMergerColors(isDarkTheme())

fun relatedMergerColors(dark: Boolean): StatusColors =
    if (dark) StatusColors(Color(0xFFFCD34D).copy(alpha = 0.16f), Color(0xFFFDE68A))
    else StatusColors(Color(0xFFFEF3C7), Color(0xFF78350F))

/** The wash a matter under appeal or judicial review takes, as on the site. */
val AppealIndigo = StatusColors(Color(0xFF4338CA), Color.White)

/** The site's solid WaiverBadge and RefiledBadge. */
val WaiverAmber = StatusColors(Color(0xFFFBBF24), Color(0xFF451A03))
val RefiledAmber = StatusColors(Color(0xFFB45309), Color.White)

/**
 * An upcoming event's tile: each kind of deadline has its own accent, as the
 * site's Coming up list (EVENT_TYPES in UpcomingEventsTimeline.jsx). Tailwind's
 * 50 tint under its 600/700 shade; in the dark, the 300 shade on a faint wash.
 */
@Composable
fun eventTypeColors(type: String?): StatusColors = eventTypeColors(type, isDarkTheme())

fun eventTypeColors(type: String?, dark: Boolean): StatusColors = tile(
    when (type) {
        "consultation_due" -> Tint.BLUE
        "notice_of_competition_concerns" -> Tint.AMBER
        "public_benefit_assessment", "public_benefit_response_due" -> Tint.TEAL
        "determination_due" -> Tint.PURPLE
        "tribunal_hearing", "tribunal_decision_due", "federal_court_hearing" -> Tint.ROSE
        else -> Tint.GRAY
    },
    dark,
)

/**
 * A recent event's tile, as the site's Recent events list (`tile` in
 * constants/recentEventTypes.js), in the same families as [eventTypeColors].
 */
@Composable
fun recentEventColors(type: RecentEventType): StatusColors = recentEventColors(type, isDarkTheme())

fun recentEventColors(type: RecentEventType, dark: Boolean): StatusColors = tile(
    when (type) {
        RecentEventType.TRIBUNAL, RecentEventType.FEDERAL_COURT -> Tint.ROSE
        RecentEventType.PHASE_2_DETERMINATION, RecentEventType.REASONS,
        RecentEventType.PHASE_1_DETERMINATION -> Tint.PURPLE
        RecentEventType.UNDERTAKING_ACCEPTED, RecentEventType.REMEDY_OFFER,
        RecentEventType.REMEDY_QUESTIONNAIRE -> Tint.EMERALD
        RecentEventType.PHASE_2_REFERRAL, RecentEventType.COMPETITION_CONCERNS -> Tint.AMBER
        RecentEventType.PUBLIC_BENEFIT -> Tint.TEAL
        RecentEventType.PHASE_2_CONSULTATION, RecentEventType.QUESTIONNAIRE -> Tint.BLUE
        RecentEventType.MATERIALLY_INCOMPLETE -> Tint.ORANGE
        RecentEventType.NOTIFICATION_COMPLETED, RecentEventType.NOTIFIED -> Tint.PRIMARY
        RecentEventType.TIMELINE_EXTENSION -> Tint.SKY
        RecentEventType.CEASED, RecentEventType.WAIVER_DETERMINATION, RecentEventType.OTHER -> Tint.GRAY
    },
    dark,
)

/** Tailwind's 50 tint under its 600/700 shade; in the dark, the 300 shade on a faint wash. */
private enum class Tint(val tint: Long, val ink: Long, val darkInk: Long) {
    BLUE(0xFFEFF6FF, 0xFF2563EB, 0xFF93C5FD),
    SKY(0xFFF0F9FF, 0xFF0369A1, 0xFF7DD3FC),
    AMBER(0xFFFFFBEB, 0xFFB45309, 0xFFFCD34D),
    ORANGE(0xFFFFF7ED, 0xFFC2410C, 0xFFFDBA74),
    TEAL(0xFFF0FDFA, 0xFF0F766E, 0xFF5EEAD4),
    EMERALD(0xFFECFDF5, 0xFF047857, 0xFF6EE7B7),
    PURPLE(0xFFFAF5FF, 0xFF9333EA, 0xFFD8B4FE),
    ROSE(0xFFFFF1F2, 0xFFE11D48, 0xFFFDA4AF),
    PRIMARY(0xFFEBEEED, 0xFF335145, 0xFF9FD3B8), // the site's primary/10 on white
    GRAY(0xFFF3F4F6, 0xFF4B5563, 0xFFD1D5DB),
}

private fun tile(t: Tint, dark: Boolean): StatusColors =
    if (dark) StatusColors(Color(t.darkInk).copy(alpha = 0.16f), Color(t.darkInk))
    else StatusColors(Color(t.tint), Color(t.ink))

/**
 * The dotted rule under an estimate, by how confident it is, as the site's
 * pre-notification card has it: green, amber, then grey. Not red: a shaky
 * estimate isn't an error.
 */
@Composable
fun confidenceColor(confidence: String?): Color = confidenceColor(confidence, isDarkTheme())

fun confidenceColor(confidence: String?, dark: Boolean): Color = when (confidence) {
    "high" -> if (dark) Color(0xFF6EE7B7) else Color(0xFF047857)
    "medium" -> if (dark) Color(0xFFFCD34D) else Color(0xFFB45309)
    else -> if (dark) Color(0xFF9CA3AF) else Color(0xFF6B7280)
}

/** The industry pages' group accents: the site's phase-2, phase-1 and waiver fills. */
fun phaseAccent(phase: IndustryPhase): Color = when (phase) {
    IndustryPhase.PHASE_2 -> Color(0xFF52489C)
    IndustryPhase.PHASE_1 -> Color(0xFFB8935C)
    IndustryPhase.WAIVER -> Color(0xFFFBBF24)
}

/**
 * A digest section's colours, from the site's tailwind families for each
 * DIGEST_COLOR_KEYS (tailwind.config.js): [bar] the section's rail (the
 * family's fill), [ink] its numbers and links (the `dark` shade, which clears
 * 4.5:1 on white), [wash] its chip (the `pale` shade), [onInk] a glyph drawn
 * on [ink]. In the dark, a light shade for both, on a faint wash of it.
 */
data class DigestColors(val bar: Color, val ink: Color, val wash: Color, val onInk: Color)

private enum class DigestFamily(val fill: Long, val dark: Long, val pale: Long, val night: Long) {
    NEW_MERGER(0xFF5B3758, 0xFF3D2539, 0xFFF3EBF2, 0xFFD9B8D5),
    CLEARED(0xFF10B981, 0xFF047857, 0xFFD1FAE5, 0xFF6EE7B7),
    DECLINED(0xFFF49097, 0xFFC42A38, 0xFFFEE7E9, 0xFFFCA5A5),
    CEASED(0xFF9333EA, 0xFF7E22CE, 0xFFFAF5FF, 0xFFD8B4FE),
    TRIBUNAL_APPEAL(0xFF2563EB, 0xFF1D4ED8, 0xFFDBEAFE, 0xFF93C5FD),
    PHASE_2_REFERRAL(0xFFD97706, 0xFFB45309, 0xFFFEF3C7, 0xFFFCD34D),
    PHASE_1(0xFFB8935C, 0xFF6F562F, 0xFFFCECC9, 0xFFDDC197),
    PHASE_2(0xFF52489C, 0xFF3A3372, 0xFFE8E5F3, 0xFFB9B2E6),
}

@Composable
fun digestColors(color: DigestColor): DigestColors = digestColors(color, isDarkTheme())

fun digestColors(color: DigestColor, dark: Boolean): DigestColors {
    val f = DigestFamily.valueOf(color.name)
    return if (dark) {
        DigestColors(Color(f.night), Color(f.night), Color(f.night).copy(alpha = 0.14f), Color(f.dark))
    } else {
        DigestColors(Color(f.fill), Color(f.dark), Color(f.pale), Color.White)
    }
}

/**
 * The decision-times charts. Each series keeps its colour across every chart
 * (phase 1 the brand's green, waivers the amber the app's waiver badge
 * wears), and every line holds 3:1 against the card it's drawn on.
 */
data class ChartColors(
    val phase1: Color,
    val waivers: Color,
    val deadline: Color,
    val median: Color,
    val caseload: Color,
    val grid: Color,
)

@Composable
fun chartColors(): ChartColors = chartColors(isDarkTheme())

fun chartColors(dark: Boolean): ChartColors =
    if (dark) ChartColors(
        phase1 = Color(0xFF9FD3B8),
        waivers = Color(0xFFFCD34D),
        deadline = Color(0xFFFCA5A5),
        median = Color(0xFF9CA3AF),
        caseload = Color(0xFF8CAFA0),
        grid = Color.White.copy(alpha = 0.10f),
    ) else ChartColors(
        phase1 = Brand,
        waivers = Color(0xFFB45309),
        deadline = Color(0xFFB91C1C),
        median = Color(0xFF6B7280),
        caseload = Color(0xFF5F8A76),
        grid = Color.Black.copy(alpha = 0.07f),
    )

/**
 * An outcome's slice of a determinations chart: its status colour, as the
 * glyphs, except that the light theme's amber is too pale to stand on a white
 * card, so it takes the deeper amber the re-filed badge wears.
 */
@Composable
fun outcomeSliceColor(label: String?): Color = outcomeSliceColor(label, isDarkTheme())

fun outcomeSliceColor(label: String?, dark: Boolean): Color {
    val fill = statusGlyphColors(label, dark).fill
    return if (!dark && fill == WaiverAmber.fill) RefiledAmber.fill else fill
}
