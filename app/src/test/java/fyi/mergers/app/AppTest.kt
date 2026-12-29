package fyi.mergers.app

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.graphics.Canvas
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import fyi.mergers.app.widget.EventKind
import fyi.mergers.app.widget.SearchWidget
import fyi.mergers.app.widget.UpcomingConfig
import fyi.mergers.app.widget.UpcomingWidget
import fyi.mergers.app.widget.UpcomingWidgetConfigActivity
import fyi.mergers.app.widget.WidgetPrefs
import org.robolectric.Robolectric
import android.Manifest
import android.app.NotificationManager
import android.app.assist.AssistContent
import androidx.core.content.pm.ShortcutManagerCompat
import android.app.UiModeManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.ViewModelProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import fyi.mergers.app.data.AppealSummary
import fyi.mergers.app.data.Digest
import fyi.mergers.app.data.DigestMerger
import fyi.mergers.app.data.IndustryDivisionFile
import fyi.mergers.app.data.IndustryEntry
import fyi.mergers.app.data.IndustryIndex
import fyi.mergers.app.data.IndustryMerger
import fyi.mergers.app.data.MergerDetail
import fyi.mergers.app.data.MergerEvent
import fyi.mergers.app.data.MergersJson
import fyi.mergers.app.data.RecentDetermination
import fyi.mergers.app.data.SamePartyMerger
import fyi.mergers.app.data.PartyShardFile
import fyi.mergers.app.data.PreNotificationSummary
import fyi.mergers.app.data.Stats
import fyi.mergers.app.data.Status
import fyi.mergers.app.data.TribunalDocument
import fyi.mergers.app.tracking.TrackedEvents
import fyi.mergers.app.notify.CheckWorker
import fyi.mergers.app.notify.Push
import fyi.mergers.app.ui.AppViewModel
import fyi.mergers.app.ui.Route
import fyi.mergers.app.ui.SignupPrompt
import fyi.mergers.app.data.Dates
import android.content.Context
import java.time.Clock
import java.time.Duration
import androidx.compose.ui.test.performScrollTo
import fyi.mergers.app.ui.theme.Appearance
import fyi.mergers.app.ui.theme.ThemeChoice
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel

/**
 * Drives the real app through every screen on the JVM, against a snapshot of
 * the site's data, so a crash anywhere in composition fails the build. The
 * PNGs it leaves in app/build/screenshots/ are for checking layout without a
 * phone to hand.
 *
 * One test method on purpose: the app's singletons and DataStore files belong
 * to one Application, and Robolectric makes a new one per test.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "w411dp-h891dp-xxhdpi")
class AppTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val vm get() = ViewModelProvider(compose.activity)[AppViewModel::class.java]

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun browse_follow_and_get_notified() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // Browsing and the Following screen first run without a manifest, as
        // before the site deployed one; the background checks below use it.
        Fixtures.serveManifest = false

        // Dashboard
        waitForText("Recent determinations")
        waitForText("Mergers")
        shot("1-dashboard")
        // Partway down Recent determinations, its title stays pinned at the top.
        compose.onNodeWithTag("dashboard").performScrollToIndex(5)
        shot("1b-dashboard-scrolled")
        // Partway down a day in Coming up, that day stays pinned too.
        compose.onNodeWithTag("dashboard").performScrollToKey("u-MN-55046-consultation_due-2026-11-12T12:00:00Z")
        shot("1c-dashboard-coming-up")
        // Recent events, below Coming up: newest day first, its day pinned too.
        compose.onNodeWithTag("dashboard").performScrollToKey("h-Recent events")
        shot("1d-dashboard-recent-events")
        compose.onNodeWithTag("dashboard").performScrollToKey("r-MN-55024-remedy_offer-2026-11-04T12:00:00Z-PSP Investments - AAA Egg Company - remedy offer - 4 November 2026")
        shot("1e-dashboard-recent-events-day")
        compose.onNodeWithTag("dashboard").performScrollToIndex(0)

        // Catch me up: last week's digest, from its card under the decision times.
        compose.onNodeWithText("11 notified · 33 cleared").performClick()
        waitForText("26 October to 1 November 2026")
        waitForText("Deals cleared")
        shot("1i-digest")
        // A count jumps to its section.
        compose.onNodeWithText("Ongoing ACT appeals").performClick()
        waitForText("Lodged by Coles · ACT 1 of 2026")
        shot("1j-digest-appeals")
        compose.onNodeWithTag("digest").performScrollToKey("g-mergers-approved-Waiver")
        waitForText("Waiver")
        shot("1k-digest-cleared")
        // A card swiped follows its merger, as in the merger list; a decided
        // card doesn't show the bookmark (its determination sits there).
        val accel = compose.onNodeWithText("Accel-KKR - Eleco")
        accel.performTouchInput {
            down(centerLeft + Offset(40f, 0f))
            repeat(10) { moveBy(Offset(width * 0.03f, 0f), delayMillis = 20) }
        }
        compose.waitForIdle()
        shot("1k2-digest-swipe")
        accel.performTouchInput {
            moveBy(Offset.Zero, delayMillis = 300)
            up()
        }
        waitUntil { Graph.store.current().isTracked("WA-01129") }
        waitForText("Following: you", substring = true)
        assertTrue(compose.onAllNodesWithContentDescription("Following").fetchSemanticsNodes().isEmpty())
        accel.performTouchInput { swipeLeft() }
        waitUntil { !Graph.store.current().isTracked("WA-01129") }
        // TalkBack can't swipe a card: it gets the same as an action on the
        // card it reads out, not on a wrapper it never lands on.
        val accelCard = compose.onNode(hasText("Accel-KKR - Eleco", substring = true) and hasClickAction())
        accelCard.performCustomAccessibilityActionWithLabel("Follow")
        waitUntil { Graph.store.current().isTracked("WA-01129") }
        accelCard.performCustomAccessibilityActionWithLabel("Unfollow")
        waitUntil { !Graph.store.current().isTracked("WA-01129") }
        // Sign up for the email here, not on the site: a bad address is
        // refused before anything is sent; a good one is asked to confirm.
        // (Once the swipe's snackbar has gone, so the form is in full view.)
        compose.waitUntil(10_000) { compose.onAllNodesWithText("No longer following").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("digest").performScrollToKey("email")
        waitForText("Get this every Monday morning")
        val field = compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("digest-signup")))
        field.performTextInput("not an email")
        compose.onNodeWithText("Subscribe").performClick()
        waitForText("Please enter a valid email address")
        assertTrue(FakeSignup.asked.isEmpty())
        shot("1m-digest-signup-error")
        field.performTextClearance()
        field.performTextInput("reader@example.com")
        compose.onNodeWithText("Subscribe").performClick()
        waitForText("Check your inbox")
        assertEquals(listOf("reader@example.com"), FakeSignup.asked)
        compose.onNodeWithTag("digest").performScrollToKey("email")
        shot("1n-digest-signup-sent")
        compose.onNodeWithText("Use another address").performClick()
        waitForText("Get this every Monday morning")
        // The signup leads the digest until put away; with an address sent,
        // it stays away for good.
        compose.onNodeWithTag("digest").performScrollToIndex(0)
        compose.onNodeWithContentDescription("Dismiss email signup").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("digest-signup").fetchSemanticsNodes().isEmpty() }
        assertFalse(vm.signupShown)
        assertFalse(SignupPrompt.shows(app))
        // Dismissed without one, it's back after 60 days.
        val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
        settings.edit().remove(SignupPrompt.SIGNED_UP).commit()
        SignupPrompt.dismiss(app)
        assertFalse(SignupPrompt.shows(app))
        val pinned = Dates.clock
        Dates.clock = Clock.offset(pinned, Duration.ofDays(59))
        assertFalse(SignupPrompt.shows(app))
        Dates.clock = Clock.offset(pinned, Duration.ofDays(60))
        assertTrue(SignupPrompt.shows(app))
        Dates.clock = pinned

        // A row opens its merger; back returns to the digest.
        compose.onNodeWithTag("digest").performScrollToKey("ongoing-phase-2-MN-01072")
        // Anywhere on the card, not just its name: here its summary.
        compose.onNodeWithText("proposes to merge with Subsea7", substring = true).performClick()
        waitUntil { vm.backStack.lastOrNull() == Route.Merger("MN-01072") }
        back()
        waitUntil { vm.backStack.lastOrNull() == Route.Digest }
        back()
        waitUntil { vm.backStack.lastOrNull() == Route.Dashboard }
        // The weekly email's link to a section opens the digest there.
        compose.activity.onNewIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://mergers.fyi/digest#ongoing-public-benefit")))
        waitUntil { vm.backStack.lastOrNull() == Route.Digest && vm.digestSection == null }
        waitForText("Ongoing · public benefit phase")
        shot("1l-digest-from-link")
        back()
        waitUntil { vm.backStack.lastOrNull() == Route.Dashboard }

        // Decision times, from either headline card: the site's /current-status.
        compose.onNodeWithText("Notification – phase 1").performClick()
        waitUntil { vm.backStack.lastOrNull() == Route.CurrentStatus }
        waitForText("Waivers concluded")
        shot("1m-decision-times")
        compose.onNodeWithTag("current-status").performScrollToKey("phase1-curve")
        shot("1m2-decision-times-phase-1")
        // A tap along the curve reads it there.
        compose.onNodeWithContentDescription("phase 1 reviews concluded", substring = true).performTouchInput { click(center) }
        waitForText("By business day", substring = true)
        compose.onNodeWithTag("current-status").performScrollToKey("determinations")
        shot("1m3-decision-times-determinations")
        compose.onNodeWithTag("current-status").performScrollToKey("trend")
        waitForText("Nov 2026")
        shot("1m4-decision-times-trend")
        // The 90-day window.
        compose.onNodeWithTag("current-status").performScrollToIndex(0)
        compose.onNodeWithText("Last 90 days").performClick()
        waitForText("Matters decided in the last 90 days", substring = true)
        shot("1m5-decision-times-90")
        back()
        waitUntil { vm.backStack.lastOrNull() == Route.Dashboard }
        // A link to the site's page opens it too.
        compose.activity.onNewIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://mergers.fyi/current-status")))
        waitUntil { vm.backStack.lastOrNull() == Route.CurrentStatus }
        back()
        waitUntil { vm.backStack.lastOrNull() == Route.Dashboard }

        // Settings, from the cog on the dashboard's top bar. Dark is kept,
        // handed to the system, and the dashboard behind it is drawn dark.
        assertEquals(ThemeChoice.SYSTEM, vm.theme)
        compose.onNodeWithContentDescription("Settings").performClick()
        waitForText("Appearance")
        shot("1f-settings")
        // Feedback opens the mail app on a message to the app's address.
        compose.onNodeWithText("Send feedback").performScrollTo().performClick()
        val mail = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_SENDTO, mail.action)
        assertEquals("mailto:", mail.dataString)
        assertEquals(listOf(Feedback.ADDRESS), mail.getStringArrayExtra(Intent.EXTRA_EMAIL)?.toList())
        // About's "Weekly email" brings the signup back, ready to type in.
        compose.onNodeWithText("Weekly email").performScrollTo().performClick()
        waitUntil { vm.backStack.lastOrNull() == Route.Digest }
        waitForText("Get this every Monday morning")
        val signupField = compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("digest-signup")))
        compose.waitUntil(10_000) { runCatching { signupField.assertIsFocused() }.isSuccess }
        shot("1f2-digest-signup-from-settings")
        back()
        waitUntil { vm.backStack.lastOrNull() == Route.Settings }
        compose.onNodeWithText("Dark").performClick()
        waitUntil { vm.theme == ThemeChoice.DARK }
        assertEquals(ThemeChoice.DARK, Appearance.theme(app))
        assertEquals(
            UiModeManager.MODE_NIGHT_YES,
            shadowOf(app.getSystemService(UiModeManager::class.java)).applicationNightMode,
        )
        shot("1g-settings-dark")
        back()
        waitUntil { vm.backStack.lastOrNull() == Route.Dashboard }
        shot("1h-dashboard-dark")
        compose.runOnUiThread { vm.openDigest() }
        waitForText("Deals cleared")
        shot("1h-digest-dark")
        back()
        waitUntil { vm.backStack.lastOrNull() == Route.Dashboard }
        compose.runOnUiThread { vm.openCurrentStatus() }
        waitForText("Waivers concluded")
        shot("1h-decision-times-dark")
        compose.onNodeWithTag("current-status").performScrollToKey("determinations")
        shot("1h-decision-times-dark-determinations")
        back()
        waitUntil { vm.backStack.lastOrNull() == Route.Dashboard }
        // The phone's App info ("Additional settings in the app") opens it too.
        compose.activity.onNewIntent(Intent(Intent.ACTION_APPLICATION_PREFERENCES))
        waitUntil { vm.backStack.lastOrNull() == Route.Settings }
        compose.onNodeWithText("System").performClick()
        waitUntil { vm.theme == ThemeChoice.SYSTEM }
        assertEquals(ThemeChoice.SYSTEM, Appearance.theme(app))
        back()
        waitUntil { vm.backStack.lastOrNull() == Route.Dashboard }

        // Search from the dashboard's top bar: industries and mergers together,
        // the cursor already in the field.
        compose.onNodeWithContentDescription("Search").performClick()
        waitUntil { vm.backStack.lastOrNull() == Route.Search && !vm.focusSearch }
        compose.onNode(hasSetTextAction()).assertIsFocused()
        compose.onNode(hasSetTextAction()).performTextInput("retail")
        waitForText("Industries (26)")
        waitForText("Mergers", substring = true)
        shot("1d-search")
        compose.onNodeWithText("Show all 26 industries").performClick()
        compose.onNodeWithTag("search-results").performScrollToKey("i-4213")
        waitForText("Houseware Retailing")
        // An industry result opens its page; back returns to the search as it was.
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("supermarket")
        waitForText("Supermarket and Grocery Stores")
        compose.onNodeWithText("Supermarket and Grocery Stores").performClick()
        waitForText("ANZSIC 4110")
        assertEquals(listOf(Route.Dashboard, Route.Search, Route.Industry("4110")), vm.backStack.toList())
        back()
        waitForText("Supermarket and Grocery Stores")
        // Lots of mergers match: "See all" hands the search to the merger list.
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("pty")
        compose.onNodeWithTag("search-results").performScrollToKey("more-mergers")
        compose.onNodeWithText("See all", substring = true).performClick()
        waitUntil { vm.backStack.toList() == listOf(Route.Mergers) }
        assertEquals("pty", vm.filter.query)
        compose.runOnUiThread {
            vm.filter = fyi.mergers.app.ui.ListFilter()
            vm.selectTab(Route.Dashboard)
        }
        waitUntil { vm.tab == Route.Dashboard }
        waitForText("Recent determinations")

        // The merger list, from the bottom bar (tabs don't swipe), searched and cleared.
        val mergersTab = hasText("Mergers") and isSelectable()
        compose.onNode(mergersTab).performClick()
        waitUntil { vm.tab == fyi.mergers.app.ui.Route.Mergers }
        waitForText("40 matters")
        shot("2-mergers")
        // Tapping the tab that's showing scrolls it back to the top.
        compose.onNodeWithTag("mergers").performScrollToIndex(20)
        waitUntil { compose.onAllNodesWithText("Autosports Group", substring = true).fetchSemanticsNodes().isEmpty() }
        compose.onNode(mergersTab).performClick()
        waitForText("Autosports Group", substring = true)
        assertEquals(Route.Mergers, vm.tab)

        // A card swiped sideways follows its merger, showing what it'll do as
        // it moves, and springs back; swiped again, it unfollows.
        val psp = compose.onAllNodesWithText("PSP Investments", substring = true).onFirst()
        psp.performTouchInput {
            down(centerLeft + Offset(40f, 0f))
            // A third of the way across is past the quarter that counts.
            repeat(10) { moveBy(Offset(width * 0.033f, 0f)) }
        }
        compose.waitForIdle()
        shot("2a-swipe-follow")
        // Held still before letting go (no fling at all), a third of the way is enough.
        psp.performTouchInput {
            moveBy(Offset.Zero, delayMillis = 300)
            up()
        }
        waitUntil { Graph.store.current().isTracked("MN-55024") }
        waitForText("Following: you", substring = true)
        psp.performTouchInput { swipeRight() }
        waitUntil { !Graph.store.current().isTracked("MN-55024") }
        waitForText("No longer following")
        // A short, slow drag springs back without following.
        psp.performTouchInput {
            down(centerLeft + Offset(40f, 0f))
            repeat(5) { moveBy(Offset(width * 0.03f, 0f), delayMillis = 50) }
            moveBy(Offset.Zero, delayMillis = 300)
            up()
        }
        compose.waitForIdle()
        assertFalse(runBlocking { Graph.store.current().isTracked("MN-55024") })
        // With TalkBack, the card it reads out has the swipe as an action.
        val pspCard = compose.onAllNodes(hasText("PSP Investments", substring = true) and hasClickAction()).onFirst()
        pspCard.performCustomAccessibilityActionWithLabel("Follow")
        waitUntil { Graph.store.current().isTracked("MN-55024") }
        pspCard.performCustomAccessibilityActionWithLabel("Unfollow")
        waitUntil { !Graph.store.current().isTracked("MN-55024") }
        compose.onNode(hasSetTextAction()).performTextInput("asahi")
        waitForText("1 matter")
        compose.onNode(hasSetTextAction()).performTextClearance()
        waitForText("40 matters")

        // Press and hold a card to follow it from the list.
        compose.onNode(hasSetTextAction()).performTextInput("MN-01068")
        waitForText("1 matter")
        compose.onAllNodesWithText("Kalgoorlie", substring = true).onFirst().performTouchInput { longClick() }
        waitForText("Follow")
        shot("2b-mergers-hold")
        compose.onNodeWithText("Follow").performClick()
        waitUntil { Graph.store.current().isTracked("MN-01068") }
        compose.runOnUiThread { vm.toggleFollow("MN-01068") }
        waitUntil { !Graph.store.current().isTracked("MN-01068") }
        compose.onNode(hasSetTextAction()).performTextClearance()
        waitForText("40 matters")

        // Industries, from the list's link: searched, opened, followed, and up
        // the breadcrumb to its division.
        compose.onNodeWithText("By industry").performClick()
        waitForText("350 of 350 industries", substring = true)
        shot("2c-industries")
        compose.onNode(hasSetTextAction()).performTextInput("supermarket")
        waitForText("1 of 350 industries", substring = true)
        compose.onNodeWithText("Supermarket and Grocery Stores").performClick()
        waitForText("ANZSIC 4110")
        waitForText("Under assessment")
        shot("2d-industry")
        compose.onNodeWithContentDescription("Follow industry").performClick()
        waitUntil { Graph.store.current().isIndustryTracked("4110") }
        compose.onNodeWithText("Retail Trade").performClick()
        waitForText("ANZSIC G")
        waitForText("Sub-industries")
        shot("2e-industry-division")
        // Down to a sub-industry and back up: the breadcrumb returns to the
        // division already open rather than stacking another copy.
        compose.onNodeWithText("Food Retailing").performClick()
        waitForText("ANZSIC 41")
        compose.onNodeWithText("Retail Trade").performClick()
        waitForText("ANZSIC G")
        assertEquals(
            listOf(Route.Mergers, Route.Industries, Route.Industry("4110"), Route.Industry("G")),
            vm.backStack.toList(),
        )
        back(); back(); back()
        waitUntil { vm.backStack.size == 1 }

        // A live matter: open it and follow it.
        compose.onAllNodesWithText("Autosports Group", substring = true).onFirst().performClick()
        waitForText("Consultation responses due")
        shot("3-detail-live")
        // Scrolled past its header, the bar wears the header's colour and the merger's name.
        compose.onNodeWithTag("detail").performScrollToIndex(4)
        waitForText("Autosports Group - Mercedes-Benz", substring = true)
        shot("3b-detail-scrolled")
        compose.onNodeWithTag("detail").performScrollToIndex(0)
        compose.onNodeWithContentDescription("Follow").performClick()
        waitUntil { Graph.store.current().isTracked("MN-20046") }
        waitForText("Following: you", substring = true)
        back()

        // A decided matter under appeal and judicial review.
        compose.runOnUiThread { vm.openMerger("MN-01068") }
        waitForText("Tribunal hearing")
        shot("4-detail-appeal")

        // Its acquirer has a page of its own on the site: the name opens it,
        // every merger Coles has been named in, by the part it played.
        compose.onNodeWithTag("detail").performScrollToNode(hasText("Coles Group"))
        compose.onNodeWithText("Coles Group").performClick()
        waitUntil { vm.backStack.lastOrNull() == Route.Party("coles") }
        waitForText("As acquirer")
        waitForText("Also filed as", substring = true)
        shot("4a-party")
        // A merger from the list opens over it, and back returns to the party.
        compose.onNodeWithTag("party").performScrollToNode(hasText("Coles – supermarket and liquor site in Kalgoorlie, WA"))
        compose.onAllNodesWithText("Coles – supermarket and liquor site in Kalgoorlie, WA").onFirst().performClick()
        waitUntil { vm.backStack.lastOrNull() == Route.Merger("MN-01068") && vm.backStack.size == 4 }
        back()
        waitForText("As acquirer")
        back()
        waitUntil { vm.backStack.lastOrNull() == Route.Merger("MN-01068") }

        // Following a declined waiver also follows the notification it was
        // re-filed as, once the follow list is next brought up to date.
        compose.runOnUiThread { vm.openMerger("WA-01087") }
        // Its link to that notification says what the site says, on a card of its own.
        waitForText("Waiver declined – subsequently notified")
        compose.onNodeWithTag("detail").performScrollToNode(hasTestTag("related-merger"))
        shot("5-detail-waiver")
        compose.onNodeWithTag("detail").performScrollToIndex(0)
        compose.onNodeWithContentDescription("Follow").performClick()
        waitUntil { Graph.store.current().isTracked("WA-01087") }
        compose.runOnUiThread { vm.selectTab(fyi.mergers.app.ui.Route.Following) }
        waitUntil { Graph.store.current().isTracked("MN-20013") }
        waitForText("Mergers you follow (3)")
        waitForText("New", substring = true)
        shot("6-following")
        // A pull takes what's new as read, as Mark all read does.
        assertTrue(compose.onAllNodesWithText("New (", substring = true).fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithTag("following").performTouchInput { swipeDown() }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("New (", substring = true).fetchSemanticsNodes().isEmpty() }
        waitUntil { !vm.syncing }
        shot("6a-following-pulled")
        // The alert switches live in Settings; Following links there, saying how they're set.
        compose.onNodeWithTag("following").performScrollToKey("alerts")
        waitForText("Phase 2 matters", substring = true)
        shot("6b-following-alerts")
        compose.onNodeWithText("Alerts").performClick()
        waitForText("Every new filing")
        shot("6c-settings-from-following")
        back()
        waitUntil { vm.backStack.lastOrNull() == Route.Following }
        compose.onNodeWithTag("following").performScrollToIndex(0)
        // Elsewhere while the check below runs, so what it finds is still new on return.
        compose.runOnUiThread { vm.selectTab(Route.Dashboard) }

        // The followed matter moves on: the background check notices and posts it.
        val m = MergersJson.decodeFromString(MergerDetail.serializer(), Fixtures.read("mergers/MN-20046.json")!!)
        val moved = m.copy(
            end_of_determination_period = "2027-01-15T12:00:00Z",
            events = listOf(
                MergerEvent(
                    date = "2026-11-10T12:00:00Z",
                    title = "Timeline extended",
                    display_title = "Timeline extended by 10 business days",
                ),
            ) + m.events,
        )
        Fixtures.overrides["mergers/MN-20046.json"] = MergersJson.encodeToString(MergerDetail.serializer(), moved)

        // And a merger is filed in the followed industry.
        val g = MergersJson.decodeFromString(IndustryDivisionFile.serializer(), Fixtures.read("industries/G.json")!!)
        val filed = IndustryMerger(
            merger_id = "MN-99001",
            merger_name = "Grocer – Corner store",
            status = "Under assessment",
            phase = "Phase 1",
            notification_date = "2026-11-09T12:00:00Z",
        )
        val supermarkets = g.nodes.getValue("4110")
        val grown = g.copy(
            nodes = g.nodes + ("4110" to supermarkets.copy(mergers = listOf(filed.merger_id) + supermarkets.mergers)),
            mergers = g.mergers + (filed.merger_id to filed),
        )
        Fixtures.overrides["industries/G.json"] = MergersJson.encodeToString(IndustryDivisionFile.serializer(), grown)
        Fixtures.serveManifest = true
        val result = runBlocking { TestListenableWorkerBuilder<CheckWorker>(app).build().doWork() }
        assertEquals(ListenableWorker.Result.success(), result)
        val posted = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
        val autosports = posted.single { it.extras.getCharSequence("android.title").toString().startsWith("Autosports") }
        val text = autosports.extras.getCharSequence("android.text").toString()
        val lines = autosports.extras.getCharSequenceArray("android.textLines").orEmpty().map { it.toString() }
        // The new document, then the moved deadline; not the history from before the follow.
        assertEquals("Extended by 10 business days +1 more", text)
        assertEquals(listOf("Extended by 10 business days", "Determination due 15 Jan 2027"), lines)
        // The industry's one new filing; nothing from before it was followed.
        val industry = posted.single { it.extras.getCharSequence("android.title").toString() == "Supermarket and Grocery Stores" }
        assertEquals(
            "New merger: Grocer – Corner store",
            industry.extras.getCharSequence("android.text").toString(),
        )

        // A second check finds nothing new to say, and with nothing changed on
        // the site it asks for the manifest alone: every followed merger and
        // industry is read from the copy kept on the phone.
        val before = posted.size
        val fetchedBefore = synchronized(Fixtures.fetched) { Fixtures.fetched.size }
        runBlocking { TestListenableWorkerBuilder<CheckWorker>(app).build().doWork() }
        assertEquals(
            before,
            shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.size,
        )
        val secondCheck = synchronized(Fixtures.fetched) { Fixtures.fetched.drop(fetchedBefore) }
        assertEquals(listOf("manifest.json"), secondCheck)

        // A mergers.fyi link (as a notification sends) opens that merger.
        compose.activity.onNewIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://mergers.fyi/mergers/MN-01016/asahi-warehouse")),
        )
        waitForText("Asahi – Warehouse site on Tilburn Rd, Deer Park (Vic)")
        shot("7-detail-decided")
        // The determination's reasons lead the page, in a card under the facts
        // (which leave out the consultation date once it has passed); the
        // timeline doesn't repeat them.
        compose.onNodeWithText("Why the ACCC decided").assertExists()
        compose.onNodeWithText("Consultation responses due").assertDoesNotExist()
        compose.onNodeWithTag("detail").performScrollToNode(hasText("Timeline"))
        shot("7a-detail-timeline")
        compose.onNodeWithText("Show reasons").assertDoesNotExist()
        compose.onNodeWithTag("detail").performScrollToIndex(0)
        shot("7b-detail-reasons")

        // The merger last opened joins the launcher's shortcuts, after the fixed three.
        waitUntil { ShortcutManagerCompat.getDynamicShortcuts(app).any { it.id == "merger-MN-01016" } }
        val shortcuts = ShortcutManagerCompat.getDynamicShortcuts(app).sortedBy { it.rank }
        assertEquals(listOf("search", "following", "digest", "merger-MN-01016"), shortcuts.map { it.id })
        assertEquals("MN-01016", shortcuts.last().shortLabel.toString())
        assertEquals("Asahi – Warehouse site on Tilburn Rd, Deer Park (Vic)", shortcuts.last().longLabel.toString())
        // The assistant ("Ask about this screen") is told the page on screen.
        val assist = AssistContent()
        compose.runOnUiThread { compose.activity.onProvideAssistContent(assist) }
        assertEquals("https://mergers.fyi/mergers/MN-01016", assist.webUri.toString())

        // A page the app has no screen for goes to the browser, and the app stays put.
        val phase2 = "https://mergers.fyi/phase-2"
        compose.activity.onNewIntent(Intent(Intent.ACTION_VIEW, Uri.parse(phase2)))
        val handedOn = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, handedOn.action)
        assertEquals(phase2, handedOn.dataString)
        waitForText("Asahi – Warehouse site on Tilburn Rd, Deer Park (Vic)")

        // A party's page on the site opens its screen here; one the site
        // doesn't have (renamed, say) says so rather than showing nothing.
        compose.activity.onNewIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://mergers.fyi/parties/eli-lilly-and-company/eli-lilly-and-company")),
        )
        waitUntil { vm.backStack.lastOrNull() == Route.Party("eli-lilly-and-company") }
        waitForText("Eli Lilly")
        waitForText("As acquirer")
        shot("7c-party-from-link")
        compose.activity.onNewIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://mergers.fyi/parties/no-such-party-141")))
        waitForText("Party not found", substring = true)
        shot("7d-party-not-found")
        back(); back()
        waitForText("Asahi – Warehouse site on Tilburn Rd, Deer Park (Vic)")

        // A number someone knows before the register has it (a waiver appears
        // only once decided): search says so, and offers to follow it anyway.
        compose.runOnUiThread { vm.openSearch() }
        waitUntil { vm.backStack.lastOrNull() == Route.Search }
        compose.onNode(hasSetTextAction()).performTextInput("wa 99001")
        waitForText("WA-99001 isn't on the register")
        shot("8-search-unlisted")
        compose.onNodeWithText("Follow anyway").performClick()
        waitUntil { Graph.store.current().isAwaiting("WA-99001") }
        waitForText("Following WA-99001")
        // Typed without the hyphen, a number the register has finds that merger.
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("mn01016")
        waitForText("Asahi", substring = true)
        assertTrue(compose.onAllNodesWithTag("not-on-register").fetchSemanticsNodes().isEmpty())

        // Checks before it appears neither ask for its file nor count it a failure to retry.
        val fetchedBeforeWaiting = synchronized(Fixtures.fetched) { Fixtures.fetched.size }
        assertEquals(
            ListenableWorker.Result.success(),
            runBlocking { TestListenableWorkerBuilder<CheckWorker>(app).build().doWork() },
        )
        assertTrue("mergers/WA-99001.json" !in synchronized(Fixtures.fetched) { Fixtures.fetched.drop(fetchedBeforeWaiting) })
        assertTrue(runBlocking { Graph.store.current() }.isAwaiting("WA-99001"))
        // The site messages its own topic when it first appears.
        assertTrue("merger-WA-99001" in Push.topics(runBlocking { Graph.store.current() }))

        compose.runOnUiThread { vm.selectTab(Route.Following) }
        // What the check found waits under New...
        waitForText("New (", substring = true)
        compose.onNodeWithTag("following").performScrollToKey("f-WA-99001")
        waitForText("Not on the register yet")
        shot("9-following-waiting")
        compose.onNodeWithText("Not on the register yet").performClick()
        waitForText("It isn't on the register yet", substring = true)
        // ...and once the tab is left, it has been read.
        waitUntil {
            val t = Graph.store.current()
            val listed = TrackedEvents.inbox(Graph.tracker.last.value?.events.orEmpty(), t).filter { !it.upcoming }
            listed.isNotEmpty() && listed.all { it.key in t.seen }
        }
        shot("10-detail-waiting")

        // It's decided and published: the next check tells the follower.
        val template = MergersJson.decodeFromString(MergerDetail.serializer(), Fixtures.read("mergers/WA-01087.json")!!)
        Fixtures.overrides["mergers/WA-99001.json"] = MergersJson.encodeToString(
            MergerDetail.serializer(),
            template.copy(merger_id = "WA-99001", merger_name = "Acquirer – Waited-for target", related_merger = null),
        )
        val shownBefore = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.size
        runBlocking { TestListenableWorkerBuilder<CheckWorker>(app).build().doWork() }
        val nowPosted = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
        assertTrue(nowPosted.size > shownBefore)
        assertTrue(nowPosted.any { it.extras.getCharSequence("android.title").toString() == "Acquirer – Waited-for target" })
        assertFalse(runBlocking { Graph.store.current() }.isAwaiting("WA-99001"))
        Fixtures.overrides.remove("mergers/WA-99001.json")

        // A link to a number the register doesn't have says so, rather than failing to load.
        compose.activity.onNewIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://mergers.fyi/mergers/MN-99999")))
        waitForText("MN-99999 isn't on the register")

        // ---- launcher shortcuts -----------------------------------------------

        // Each opens what it says, through the intents the app already takes.
        val byId = ShortcutManagerCompat.getDynamicShortcuts(app).associateBy { it.id }
        // Still one merger: the last whose page loaded (MN-99999's didn't).
        val recent = byId.keys.single { it.startsWith("merger-") }
        assertTrue(recent != "merger-MN-99999")
        compose.activity.onNewIntent(byId.getValue("following").intent)
        waitUntil { vm.backStack.toList() == listOf(Route.Following) }
        // Following has no page on the site to hand the assistant.
        val nothing = AssistContent()
        compose.runOnUiThread { compose.activity.onProvideAssistContent(nothing) }
        assertEquals(null, nothing.webUri)
        compose.activity.onNewIntent(byId.getValue("digest").intent)
        waitUntil { vm.backStack.lastOrNull() == Route.Digest }
        compose.activity.onNewIntent(byId.getValue(recent).intent)
        waitUntil { vm.backStack.lastOrNull() == Route.Merger(recent.removePrefix("merger-")) }
        compose.activity.onNewIntent(byId.getValue("search").intent)
        waitUntil { vm.backStack.lastOrNull() == Route.Search }

        // ---- home-screen widgets ----------------------------------------------

        // The Search widget's tap lands in search, cursor in the field.
        widgetShot("9-widget-search", SearchWidget.views(app), 380, 56)
        compose.activity.onNewIntent(Intent(MainActivity.ACTION_SEARCH))
        waitUntil { vm.backStack.lastOrNull() == Route.Search && !vm.focusSearch }
        compose.onNode(hasSetTextAction()).assertIsFocused()

        // Coming up as it's added: every merger, every kind of date.
        val events = runBlocking { Graph.repo.keptUpcoming() }!!
        val followed = runBlocking { Graph.store.current() }.trackedSet
        widgetShot("9b-widget-upcoming", UpcomingWidget.views(app, UpcomingConfig(), events, followed), 380, 420)
        // Nothing kept yet, and nothing followed.
        widgetShot("9c-widget-upcoming-empty", UpcomingWidget.views(app, UpcomingConfig(), null, followed), 380, 200)

        // Its settings: leave out consultations, and keep to what's followed.
        // (Putting one on the home screen draws it from what's kept, and
        // queues a fetch for when there's a network.)
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        val widgetId = shadowOf(AppWidgetManager.getInstance(app))
            .createWidget(UpcomingWidget::class.java, R.layout.widget_upcoming)
        val config = Robolectric.buildActivity(
            UpcomingWidgetConfigActivity::class.java,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId),
        ).setup()
        waitForText("Dates to show")
        compose.onNodeWithText("Consultation responses due").performClick()
        compose.onNodeWithText("Only mergers I follow").performClick()
        compose.waitForIdle()
        File("build/screenshots/9d-widget-settings.png").outputStream().use {
            compose.onAllNodes(isRoot()).onLast().captureToImage().asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Done").performClick()
        waitUntil { config.get().isFinishing }
        assertEquals(Activity.RESULT_OK, shadowOf(config.get()).resultCode)
        val saved = WidgetPrefs.upcoming(app, widgetId)
        assertEquals(UpcomingConfig(followedOnly = true, hidden = setOf(EventKind.CONSULTATION)), saved)
        config.pause().stop().destroy()
        widgetShot("9e-widget-upcoming-filtered", UpcomingWidget.views(app, saved, events, followed), 380, 300)

        // Taking the widget off the home screen forgets its settings.
        UpcomingWidget().onDeleted(app, intArrayOf(widgetId))
        assertEquals(UpcomingConfig(), WidgetPrefs.upcoming(app, widgetId))

        // Concluded Tribunal decision: header pill, Facts rows, Tribunal review, same-party matters,
        // framed Dashboard recent determination, Digest leading section, and Industries type toggle.
        val decidedAppeal = AppealSummary(
            tribunal_number = "ACT 1 of 2026",
            tribunal_url = "https://www.competitiontribunal.gov.au/current-matters/act-1-of-2026",
            appeal_type = "party_denial",
            appellant = "Coles",
            status = "concluded",
            outcome = "set_aside",
            effective_determination = Status.APPROVED,
            filed_date = "2026-07-15",
            concluded_date = "2026-12-22",
            documents = listOf(
                TribunalDocument(
                    date = "2026-12-22",
                    description = "Summary of Determination",
                    filed_by = "Tribunal",
                    url_gh = "/mergers/MN-01068/2026ACOMPT0004.pdf",
                ),
            ),
        )
        val colesDecided = MergersJson.decodeFromString(MergerDetail.serializer(), Fixtures.read("mergers/MN-01068.json")!!)
            .copy(
                under_appeal = false,
                appeal = decidedAppeal,
                appeals = listOf(decidedAppeal),
                same_party_mergers = listOf(
                    SamePartyMerger(
                        merger_id = "WA-55004",
                        merger_name = "Coles – earlier Kalgoorlie site",
                        is_waiver = true,
                        effective_notification_datetime = "2025-05-01T12:00:00Z",
                        accc_determination = Status.APPROVED,
                        label = "Earlier site",
                    ),
                ),
            )
        Fixtures.overrides["mergers/MN-01068.json"] = MergersJson.encodeToString(MergerDetail.serializer(), colesDecided)
        val statsWithTribunal = MergersJson.decodeFromString(Stats.serializer(), Fixtures.read("stats.json")!!).let { s ->
            s.copy(
                recent_determinations = listOf(
                    RecentDetermination(
                        merger_id = "MN-01068",
                        merger_name = colesDecided.merger_name,
                        determination = Status.APPROVED,
                        determination_date = "2026-12-22T12:00:00Z",
                        determination_type = "tribunal",
                        stage = colesDecided.stage,
                        appeal = decidedAppeal,
                    ),
                ) + s.recent_determinations,
            )
        }
        Fixtures.overrides["stats.json"] = MergersJson.encodeToString(Stats.serializer(), statsWithTribunal)
        val digestWithTribunal = MergersJson.decodeFromString(Digest.serializer(), Fixtures.read("digest.json")!!).let { d ->
            d.copy(
                deals_decided_by_tribunal = listOf(
                    DigestMerger(
                        merger_id = "MN-01068",
                        merger_name = colesDecided.merger_name,
                        accc_determination = Status.NOT_APPROVED,
                        appeal = decidedAppeal,
                    ),
                ),
            )
        }
        Fixtures.overrides["digest.json"] = MergersJson.encodeToString(Digest.serializer(), digestWithTribunal)
        val splitIndustries = IndustryIndex(
            industries = listOf(
                IndustryEntry("6240", "Financial Asset Investing", merger_count = 295, notification_count = 74, waiver_count = 221),
                IndustryEntry("4110", "Supermarket and Grocery Stores", merger_count = 40, notification_count = 17, waiver_count = 23),
                IndustryEntry("9999", "Notifications Only Sector", merger_count = 5, notification_count = 5, waiver_count = 0),
            ),
            total_mergers = 340,
            total_notifications = 96,
            total_waivers = 244,
        )
        Fixtures.overrides["industries.json"] = MergersJson.encodeToString(IndustryIndex.serializer(), splitIndustries)

        compose.runOnUiThread {
            vm.selectTab(Route.Dashboard)
            vm.refreshDashboard()
        }
        waitForText("Approved · on appeal", substring = true)
        shot("11a-dashboard-tribunal")

        compose.runOnUiThread { vm.openDigest() }
        waitForText("Decided by the Competition Tribunal")
        shot("11b-digest-tribunal")
        back()

        compose.runOnUiThread {
            vm.openMerger("MN-01068")
            vm.loadDetail("MN-01068")
        }
        waitForText("Tribunal determination")
        shot("11c-detail-tribunal-decided")
        compose.onNodeWithTag("detail").performScrollToNode(hasText("Other matters between these parties"))
        waitForText("Earlier site", substring = true)
        shot("11d-detail-same-parties")
        back()

        compose.runOnUiThread {
            vm.openIndustries()
            vm.loadIndustries()
        }
        waitForText("3 of 3 industries · 340 reviews")
        compose.onNodeWithText("Waivers").performClick()
        waitForText("2 of 2 industries · 244 waivers")
        shot("11e-industries-waivers")
        back()

        // Search offers the levels above the tagged industries, and follows one from its row.
        Fixtures.overrides["industries.json"] = MergersJson.encodeToString(
            IndustryIndex.serializer(),
            splitIndustries.copy(
                broader = listOf(
                    IndustryEntry("K", "Financial and Insurance Services", "division", merger_count = 320),
                    IndustryEntry("62", "Finance", "subdivision", merger_count = 312),
                ),
            ),
        )
        compose.runOnUiThread {
            vm.openSearch()
            vm.searchQuery = "financ"
            vm.loadIndustries()
        }
        waitForText("ANZSIC division K · 320 mergers")
        compose.onNodeWithContentDescription("Follow Finance").performClick()
        waitUntil { Graph.store.current().isIndustryTracked("62") }
        compose.onNodeWithContentDescription("Unfollow Finance").assertExists()
        shot("11f-search-broader-industries")
        back()

        // A major party's page says what the business is.
        val shard = MergersJson.decodeFromString(PartyShardFile.serializer(), Fixtures.read("parties/shard-9d.json")!!)
        Fixtures.overrides["parties/shard-9d.json"] = MergersJson.encodeToString(
            PartyShardFile.serializer(),
            shard.copy(
                parties = shard.parties + ("coles" to shard.parties.getValue("coles").copy(
                    description = "Coles Group is an ASX-listed retailer (ASX: COL) principally operating Coles " +
                        "Supermarkets across Australia, and liquor stores under the Liquorland brands.",
                )),
            ),
        )
        compose.runOnUiThread { vm.openParty("coles") }
        waitForText("Coles Group is an ASX-listed retailer", substring = true)
        shot("11g-party-description")
        back()

        // The estimated start of pre-notification is a fact, and the foot of the timeline.
        val phase2Matter = MergersJson.decodeFromString(MergerDetail.serializer(), Fixtures.read("mergers/MN-01072.json")!!)
        Fixtures.overrides["mergers/MN-01072.json"] = MergersJson.encodeToString(
            MergerDetail.serializer(),
            phase2Matter.copy(pre_notification_summary = PreNotificationSummary("before", "2026-01-08", "low")),
        )
        compose.runOnUiThread { vm.openMerger("MN-01072") }
        waitForText("Before 8 Jan 2026")
        shot("11h-pre-notification-fact")
        compose.onNodeWithTag("detail").performScrollToNode(hasTestTag("pre-notification"))
        // Its confidence is in the colour under "Estimated", and named on a tap.
        compose.onNodeWithText("Low confidence").assertDoesNotExist()
        compose.onNodeWithContentDescription("Estimated, low confidence").performClick()
        waitForText("Low confidence")
        shot("11i-pre-notification-timeline")
        back()

        // With next to none, only the fact says so.
        Fixtures.overrides["mergers/MN-20013.json"] = MergersJson.encodeToString(
            MergerDetail.serializer(),
            MergersJson.decodeFromString(MergerDetail.serializer(), Fixtures.read("mergers/MN-20013.json")!!)
                .copy(pre_notification_summary = PreNotificationSummary("none", null, "high")),
        )
        compose.runOnUiThread { vm.openMerger("MN-20013") }
        waitForText("Little or none")
        compose.onNodeWithTag("pre-notification").assertDoesNotExist()
        Fixtures.overrides.clear()
    }

    /** A widget as the launcher would draw it, at [widthDp] by [heightDp]. */
    private fun widgetShot(name: String, views: RemoteViews, widthDp: Int, heightDp: Int) {
        val activity = compose.activity
        val density = activity.resources.displayMetrics.density
        val w = (widthDp * density).toInt()
        val h = (heightDp * density).toInt()
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread {
            // A list only takes its rows inside a widget host.
            val parent = AppWidgetHostView(activity)
            parent.addView(views.apply(activity, parent))
            repeat(2) {
                parent.measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
                )
                parent.layout(0, 0, w, h)
                shadowOf(Looper.getMainLooper()).idle()
            }
            parent.draw(Canvas(bitmap))
        }
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitForText(text: String, substring: Boolean = false) =
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }

    /**
     * Wait on app state rather than on the screen. Polls between idles: the
     * check blocks the main thread, which the coroutines it waits on need.
     */
    private fun waitUntil(check: suspend () -> Boolean) {
        repeat(100) {
            compose.waitForIdle()
            shadowOf(Looper.getMainLooper()).idle()
            if (runBlocking { check() }) return
            Thread.sleep(100)
        }
        throw AssertionError("Condition not met within 10 s")
    }

    private fun back() {
        compose.activity.onBackPressedDispatcher.onBackPressed()
        compose.waitForIdle()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.checkAccessibility(name)
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
