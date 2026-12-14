package fyi.mergers.app

import android.Manifest
import android.appwidget.AppWidgetHostView
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import fyi.mergers.app.ui.AppViewModel
import fyi.mergers.app.ui.Route
import fyi.mergers.app.widget.SearchWidget
import fyi.mergers.app.widget.UpcomingConfig
import fyi.mergers.app.widget.UpcomingWidget
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The Google Play store listing's screenshots, drawn from the fixtures as
 * [AppTest] draws its own: a phone set at 1080 × 1920 and a tablet set at
 * 2560 × 1440, both 16:9 as Play asks, into app/build/play-screenshots/. The
 * build workflow uploads them, and attaches them to each release.
 *
 * Debug has no resources of its own, so these show the Play copy
 * (fyi.mergers.app), not the red dev one. One method, as in [AppTest], with
 * the window resized from phone to tablet partway.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = PlayScreenshots.PHONE)
class PlayScreenshots {
    companion object {
        /** 1080 × 1920 at xxhdpi. */
        const val PHONE = "w360dp-h640dp-port-xxhdpi"

        /** 2560 × 1440 at xhdpi: a 10-inch tablet sideways, and big enough for Play's 7-inch slot too. */
        const val TABLET = "w1280dp-h720dp-land-xhdpi"
    }

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val vm get() = ViewModelProvider(compose.activity)[AppViewModel::class.java]

    private val out = File("build/play-screenshots")

    @Test
    fun store_listing() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Fixtures.serveManifest = false

        // ---- phone --------------------------------------------------------

        waitForText("Recent determinations")
        shot("phone/1-dashboard", 1080, 1920)

        // The register, from the bottom bar.
        compose.onNode(hasText("Mergers") and isSelectable()).performClick()
        waitUntil { vm.tab == Route.Mergers }
        waitForText("40 matters")
        shot("phone/2-mergers", 1080, 1920)

        // A live matter, its dates still to come.
        compose.runOnUiThread { vm.openMerger("MN-20046") }
        waitForText("Consultation responses due")
        shot("phone/3-merger-live", 1080, 1920)

        // A decided one, scrolled to its timeline.
        compose.runOnUiThread { vm.openMerger("MN-01016") }
        waitForText("Asahi – Warehouse site on Tilburn Rd, Deer Park (Vic)")
        compose.onNodeWithTag("detail").performScrollToNode(hasText("Timeline"))
        shot("phone/4-merger-timeline", 1080, 1920)
        compose.onNodeWithTag("detail").performScrollToIndex(0)

        // Following: a few mergers followed, as someone would.
        compose.runOnUiThread {
            vm.selectTab(Route.Dashboard)
            listOf("MN-20046", "MN-01068", "MN-01016").forEach { vm.toggleFollow(it) }
        }
        waitUntil { vm.tracking.value.trackedSet.size == 3 }
        compose.runOnUiThread { vm.selectTab(Route.Following) }
        waitUntil { vm.tab == Route.Following }
        waitForText("Mergers you follow (3)")
        shot("phone/5-following", 1080, 1920)

        // Catch me up, from its card on the dashboard.
        compose.runOnUiThread { vm.selectTab(Route.Dashboard) }
        waitUntil { vm.tab == Route.Dashboard }
        compose.onNodeWithText("11 notified · 33 cleared").performClick()
        waitForText("26 October to 1 November 2026")
        waitForText("Deals cleared")
        // Without the email signup, which leads the page until it's put away.
        compose.onNodeWithContentDescription("Dismiss email signup").performClick()
        waitUntil { !vm.signupShown }
        shot("phone/6-digest", 1080, 1920)

        // The home-screen widgets, on a plain wallpaper.
        val events = runBlocking { Graph.repo.keptUpcoming() }!!
        val followed = runBlocking { Graph.store.current() }.trackedSet
        homeScreen(
            "phone/7-widgets", 1080, 1920,
            SearchWidget.views(app) to 56,
            UpcomingWidget.views(app, UpcomingConfig(), events, followed) to 470,
        )

        // ---- tablet -------------------------------------------------------

        compose.runOnUiThread { vm.selectTab(Route.Dashboard) }
        waitUntil { vm.backStack.toList() == listOf<Route>(Route.Dashboard) }
        RuntimeEnvironment.setQualifiers(TABLET)
        compose.activityRule.scenario.recreate()
        waitForText("Recent determinations")
        shot("tablet/1-dashboard", 2560, 1440)

        // The register with a merger open beside it.
        compose.runOnUiThread { vm.selectTab(Route.Mergers) }
        waitUntil { vm.tab == Route.Mergers }
        waitForText("40 matters")
        compose.runOnUiThread { vm.openMerger("MN-20046") }
        waitForText("Consultation responses due")
        assertEquals(listOf(Route.Mergers, Route.Merger("MN-20046")), vm.backStack.toList())
        shot("tablet/2-mergers-and-merger", 2560, 1440)

        // Following, with a decided merger beside it.
        compose.runOnUiThread { vm.selectTab(Route.Following) }
        waitUntil { vm.tab == Route.Following }
        compose.runOnUiThread { vm.openMerger("MN-01016") }
        waitForText("Mergers you follow (3)")
        waitForText("Asahi – Warehouse site on Tilburn Rd, Deer Park (Vic)")
        shot("tablet/3-following-and-merger", 2560, 1440)

        // Catch me up, across the window.
        compose.runOnUiThread { vm.selectTab(Route.Dashboard) }
        waitUntil { vm.backStack.toList() == listOf<Route>(Route.Dashboard) }
        compose.onNodeWithText("11 notified · 33 cleared").performClick()
        waitForText("26 October to 1 November 2026")
        shot("tablet/4-digest", 2560, 1440)
    }

    /** The screen as it stands, at exactly [width] × [height]. */
    private fun shot(name: String, width: Int, height: Int) {
        compose.waitForIdle()
        save(name, fit(compose.onRoot().captureToImage().asAndroidBitmap(), width, height))
    }

    /**
     * Play wants exactly 16:9, and the window the app draws in may come a
     * few pixels off it: scale to the width, then trim or pad at the bottom
     * in the screen's own bottom colour.
     */
    private fun fit(src: Bitmap, width: Int, height: Int): Bitmap {
        if (src.width == width && src.height == height) return src
        val scaledHeight = src.height * width / src.width
        val scaled = Bitmap.createScaledBitmap(src, width, scaledHeight, true)
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(scaled.getPixel(width / 2, scaledHeight - 1))
        canvas.drawBitmap(scaled, 0f, 0f, null)
        return out
    }

    /** Widgets as a launcher would show them, stacked on the app's green, each with its height in dp. */
    private fun homeScreen(name: String, width: Int, height: Int, vararg widgets: Pair<RemoteViews, Int>) {
        val activity = compose.activity
        val density = activity.resources.displayMetrics.density
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawRect(
            Rect(0, 0, width, height),
            Paint().apply {
                shader = LinearGradient(
                    0f, 0f, 0f, height.toFloat(),
                    Color.rgb(0x4A, 0x6E, 0x5F), Color.rgb(0x22, 0x3A, 0x30), Shader.TileMode.CLAMP,
                )
            },
        )
        val margin = (16 * density).toInt()
        val w = width - 2 * margin
        var top = (48 * density).toInt()
        for ((views, heightDp) in widgets) {
            val h = (heightDp * density).toInt()
            val piece = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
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
                parent.draw(Canvas(piece))
            }
            canvas.drawBitmap(piece, margin.toFloat(), top.toFloat(), null)
            top += h + margin
        }
        save(name, bitmap)
    }

    private fun save(name: String, bitmap: Bitmap) {
        val file = File(out, "$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitForText(text: String, substring: Boolean = false) =
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }

    private fun waitUntil(check: () -> Boolean) {
        repeat(100) {
            compose.waitForIdle()
            shadowOf(Looper.getMainLooper()).idle()
            if (check()) return
            Thread.sleep(100)
        }
        throw AssertionError("Condition not met within 10 s")
    }
}
