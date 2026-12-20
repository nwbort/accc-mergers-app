package fyi.mergers.app

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import fyi.mergers.app.data.mergerPageUrl
import fyi.mergers.app.ui.DIGEST_URL

/**
 * The launcher's shortcuts (press and hold the icon; launcher search shows
 * them too): Search, Following and Catch me up, then the merger last opened.
 * They're dynamic, not res/xml/shortcuts.xml, because a static one has to
 * name its package and the debug, dev and Play copies each have their own.
 * Each opens [MainActivity] with the intent it already handles for the
 * Search widget, a mergers.fyi link or [MainActivity.ACTION_FOLLOWING].
 */
object Shortcuts {
    const val SEARCH = "search"
    const val FOLLOWING = "following"
    const val DIGEST = "digest"
    private const val MERGER = "merger-"

    /** At start: the fixed three, keeping the merger shortcut already there. */
    fun publish(context: Context) = set(context, recentMerger(context))

    /**
     * A merger's page has opened: it becomes the merger shortcut, replacing
     * the one before. Unchanged, it only counts as used.
     */
    fun openedMerger(context: Context, id: String, name: String) {
        val current = recentMerger(context)
        if (current?.id != MERGER + id || current.longLabel?.toString() != name.ifBlank { id }) {
            set(context, merger(context, id, name))
        }
        used(context, MERGER + id)
    }

    /** What a shortcut does was done, by whatever way: launchers rank their suggestions on it. */
    fun used(context: Context, id: String) {
        runCatching { ShortcutManagerCompat.reportShortcutUsed(context, id) }
    }

    private fun set(context: Context, merger: ShortcutInfoCompat?) {
        val all = listOfNotNull(
            shortcut(context, SEARCH, 0, R.string.shortcut_search, R.string.shortcut_search_long, R.drawable.ic_shortcut_search,
                Intent(MainActivity.ACTION_SEARCH)),
            shortcut(context, FOLLOWING, 1, R.string.shortcut_following, R.string.shortcut_following_long, R.drawable.ic_shortcut_following,
                Intent(MainActivity.ACTION_FOLLOWING)),
            shortcut(context, DIGEST, 2, R.string.shortcut_digest, R.string.shortcut_digest_long, R.drawable.ic_shortcut_digest,
                Intent(Intent.ACTION_VIEW, DIGEST_URL.toUri())),
            merger,
        )
        // Refused while the phone is locked or past the launcher's limit: the
        // shortcuts are a convenience, never worth a crash.
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, all) }
    }

    private fun recentMerger(context: Context): ShortcutInfoCompat? = runCatching {
        ShortcutManagerCompat.getDynamicShortcuts(context).firstOrNull { it.id.startsWith(MERGER) }
    }.getOrNull()

    private fun merger(context: Context, id: String, name: String) = ShortcutInfoCompat.Builder(context, MERGER + id)
        .setShortLabel(id)
        .setLongLabel(name.ifBlank { id })
        .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_merger))
        .setIntent(open(context, Intent(Intent.ACTION_VIEW, mergerPageUrl(id).toUri())))
        .setRank(3)
        .build()

    private fun shortcut(context: Context, id: String, rank: Int, short: Int, long: Int, icon: Int, intent: Intent) =
        ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(context.getString(short))
            .setLongLabel(context.getString(long))
            .setIcon(IconCompat.createWithResource(context, icon))
            .setIntent(open(context, intent))
            .setRank(rank)
            .build()

    /** Into this app, not whichever claims the link. */
    private fun open(context: Context, intent: Intent) = intent.setClass(context, MainActivity::class.java)
}
