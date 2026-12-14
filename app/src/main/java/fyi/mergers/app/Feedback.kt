package fyi.mergers.app

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast

/**
 * Feedback by email: the phone's mail app, opened on a message to
 * [ADDRESS] with what the app is running on filled in below the
 * space to write. With no mail app, the address goes to the clipboard.
 */
object Feedback {
    const val ADDRESS = "android@mergers.fyi"

    fun subject(context: Context): String =
        if (context.packageName.endsWith(".dev")) "mergers.fyi app feedback (dev)" else "mergers.fyi app feedback"

    /** The lines under the message: enough to place a bug, nothing about the person. */
    fun details(context: Context): String {
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
        return buildString {
            appendLine("App: ${context.packageName} ${version ?: ""}".trimEnd())
            append("Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        }
    }

    fun intent(context: Context): Intent =
        // SENDTO with mailto: is answered only by mail apps, not every app that shares text.
        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(ADDRESS))
            .putExtra(Intent.EXTRA_SUBJECT, subject(context))
            .putExtra(Intent.EXTRA_TEXT, "\n\n\n--\n${details(context)}")

    fun send(context: Context) {
        try {
            context.startActivity(intent(context))
        } catch (_: ActivityNotFoundException) {
            context.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("Feedback address", ADDRESS))
            Toast.makeText(context, "No email app. $ADDRESS is copied.", Toast.LENGTH_LONG).show()
        }
    }
}
