package fyi.mergers.app

import android.app.assist.AssistContent
import android.content.Intent
import androidx.core.net.toUri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import fyi.mergers.app.ui.AppViewModel
import fyi.mergers.app.ui.MergersApp
import fyi.mergers.app.ui.Route
import fyi.mergers.app.ui.openInBrowser
import fyi.mergers.app.ui.theme.MergersTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent, fresh = true)
        if (isFinishing) return
        val crash = CrashReport.read(this)
        setContent {
            // After a crash, show what happened before touching any app state.
            var report by remember { mutableStateOf(crash) }
            val shown = report
            if (shown != null) {
                CrashScreen(shown, onDismiss = { CrashReport.clear(this); report = null })
                return@setContent
            }
            MergersTheme(vm.theme) { MergersApp(vm) }
        }
    }

    // Public so the UI test can deliver one the way a notification would.
    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /**
     * What's on screen, for the assistant (Gemini's "Ask about this screen",
     * Circle to Search) and the recent apps screen's link: the site's page for
     * it, so they get the page rather than only a screenshot. Nothing for a
     * screen the site has no page for (Following, search, settings).
     */
    override fun onProvideAssistContent(outContent: AssistContent) {
        super.onProvideAssistContent(outContent)
        vm.pageUrl?.let { outContent.webUri = it.toUri() }
    }

    /**
     * A mergers.fyi link (from a notification, or tapped anywhere) opens the
     * page it names. One the app has no screen for goes to the browser, and
     * if it's what launched the app, the app closes behind it rather than
     * sitting on a screen that has nothing to do with the link.
     */
    private fun handle(intent: Intent, fresh: Boolean = false) {
        if (intent.action == ACTION_SEARCH) {
            vm.openSearch()
            return
        }
        if (intent.action == ACTION_FOLLOWING) {
            vm.selectTab(Route.Following)
            return
        }
        if (intent.action == Intent.ACTION_APPLICATION_PREFERENCES) {
            vm.openSettings()
            return
        }
        if (intent.action != Intent.ACTION_VIEW) return
        val url = intent.data?.toString() ?: return
        when (val link = SiteLink.from(url)) {
            is SiteLink.Merger -> vm.openMerger(link.id)
            is SiteLink.Industry -> vm.openIndustry(link.code)
            is SiteLink.Party -> vm.openParty(link.id)
            SiteLink.Industries -> vm.openIndustries()
            SiteLink.Mergers -> vm.selectTab(Route.Mergers)
            SiteLink.Dashboard -> vm.selectTab(Route.Dashboard)
            is SiteLink.Digest -> vm.openDigest(link.section)
            SiteLink.CurrentStatus -> vm.openCurrentStatus()
            null -> if (openInBrowser(this, url) && fresh) finish()
        }
    }

    companion object {
        /** The Search widget: straight to search, with the cursor in the field. */
        const val ACTION_SEARCH = "fyi.mergers.app.action.SEARCH"

        /** The Following launcher shortcut ([Shortcuts]): the tab itself, which has no page on the site to link to. */
        const val ACTION_FOLLOWING = "fyi.mergers.app.action.FOLLOWING"

        /** "https://mergers.fyi/mergers/MN-01016/asahi-…" → "MN-01016". */
        fun mergerIdFrom(url: String?): String? = (SiteLink.from(url) as? SiteLink.Merger)?.id

        /** "https://mergers.fyi/industries/4110/supermarket-…" → "4110". */
        fun industryCodeFrom(url: String?): String? = (SiteLink.from(url) as? SiteLink.Industry)?.code
    }
}
