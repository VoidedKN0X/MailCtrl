package com.vknxworks.mailctrl.notify

/**
 * Says once that a mail server refused the saved password: it isn't sent again by itself, so no new mail comes in until you
 * sign in again. Only for reading; a waiting message that couldn't be sent says so itself ([Notifier.sendFailed]). It goes
 * when the password works after all, when another one is saved, or when the account is removed.
 */
class RefusedNotice(
    private val refused: () -> Set<String>,
    private val told: () -> Set<String>,
    private val keep: (Set<String>) -> Unit,
    private val cancel: (String) -> Unit,
) {
    /** After a check of [id]. [show] returns false when notifications aren't allowed: then the next check tries again. */
    @Synchronized
    fun tell(id: String, show: () -> Boolean) {
        if (id !in refused() || id in told()) return
        if (show()) keep(told() + id)
    }

    /** The sign-ins that are refused changed to [now]. */
    @Synchronized
    fun changed(now: Set<String>) {
        val gone = told() - now
        if (gone.isEmpty()) return
        keep(told() - gone)
        gone.forEach(cancel)
    }

    companion object {
        const val KEY = "told"
    }
}
