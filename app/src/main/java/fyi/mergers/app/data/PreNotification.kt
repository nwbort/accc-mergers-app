package fyi.mergers.app.data

/**
 * How a merger's estimated pre-notification start is worded: the ACCC's
 * engagement with the parties before they file, which the register never
 * shows. The site's pipeline infers it and publishes only the reading
 * (`pre_notification_summary`), whose `kind` says how to read its date, as
 * the site's `frontend/src/utils/preNotification.js` has it. Keep the two in
 * step. A kind the app doesn't know says nothing rather than something wrong.
 */
object PreNotification {
    /** "Around 10 Mar 2026", "Before 8 Jan 2026": when it began, or null with no date to give. */
    fun start(s: PreNotificationSummary?): String? {
        val date = Dates.format(s?.start_date) ?: return null
        return when (s?.kind) {
            "around" -> "Around $date"
            "after" -> "After $date"
            "before" -> "Before $date"
            else -> null
        }
    }

    /** The case number was issued as the notification landed, so there was next to no pre-notification. */
    fun none(s: PreNotificationSummary?): Boolean = s?.kind == "none"

    /** "Medium confidence": how far to trust the estimate, or null with no rating the app knows. */
    fun confidence(s: PreNotificationSummary?): String? =
        s?.confidence?.takeIf { it in RATINGS }?.let { "${it.replaceFirstChar(Char::uppercase)} confidence" }

    private val RATINGS = setOf("high", "medium", "low")
}
