package com.vknxworks.mailctrl.notify

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.vknxworks.mailctrl.AppContainer
import com.vknxworks.mailctrl.R
import com.vknxworks.mailctrl.container
import com.vknxworks.mailctrl.mail.Handover
import com.vknxworks.mailctrl.mail.LockedException
import com.vknxworks.mailctrl.mail.MaybeSentException
import com.vknxworks.mailctrl.mail.NotHandedException
import com.vknxworks.mailctrl.mail.NotNotedException
import com.vknxworks.mailctrl.ui.components.friendlyMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Schedules the work for "Send later", the Undo seconds and "Snooze" (Android's WorkManager; survives a restart). */
object LaterWork {
    private fun sendName(id: String) = "mailctrl-outbox-$id"
    private const val SNOOZE = "mailctrl-snooze"
    private const val CHANGES = "mailctrl-changes"

    /** Sends the waiting message [id] at [at] (or as soon after as the phone is online). */
    fun send(context: Context, id: String, at: Long) {
        val req = OneTimeWorkRequestBuilder<OutboxWorker>()
            .setInitialDelay((at - System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf(OutboxWorker.KEY_ID to id))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(sendName(id), ExistingWorkPolicy.REPLACE, req)
    }

    fun cancelSend(context: Context, id: String) {
        WorkManager.getInstance(context).cancelUniqueWork(sendName(id))
    }

    /** Wakes snoozed messages at [at], the earliest time one of them is due. */
    fun snooze(context: Context, at: Long) {
        val req = OneTimeWorkRequestBuilder<SnoozeWorker>()
            .setInitialDelay((at - System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(SNOOZE, ExistingWorkPolicy.REPLACE, req)
    }

    /** The connection to the server was never made, so the message certainly didn't go out: trying again is safe. */
    fun neverConnected(e: Throwable): Boolean = Handover.neverConnected(e)

    /** Does what was done to mail without a connection, as soon as there is one ([PendingWorker]). */
    fun changes(context: Context) {
        val req = OneTimeWorkRequestBuilder<PendingWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(CHANGES, ExistingWorkPolicy.KEEP, req)
    }
}

/** How sending a waiting message ended. */
enum class SendEnd {
    /** Gone, already being sent, or waiting for you: nothing was done. */
    NOTHING,
    /** It's still there, but can't be opened on this phone now. */
    UNOPENED,
    SENT,
    /** Sent, and there is no copy in the Sent folder. */
    SENT_NO_COPY,
    /** Sent; the copy for the Sent folder is still to be saved. */
    COPY_LATER,
    /** The server never had all of it: it goes out later. */
    LATER,
    /** It certainly didn't go out. */
    FAILED,
    /** It may have gone out, or waits for the unlock: it stays listed with the reason. */
    HELD,
}

class SendResult(val end: SendEnd, val error: String? = null)

/**
 * Sends one waiting message. Every message goes this way, also with "Send" and no Undo seconds: the list on storage says
 * how far it got, so MailCtrl can be ended at any moment without it being sent twice or getting lost.
 */
object Sending {
    /** How often it's tried again by itself. */
    const val MAX_TRIES = 5

    /** While the server can't be reached at all: with ever longer pauses, a day or more. Then you're told. */
    private const val MAX_UNREACHED = 12

    suspend fun send(context: Context, c: AppContainer, id: String, tries: Int): SendResult {
        fun text(res: Int) = context.getString(res)
        // Nothing is wrong with the message: it stays as it is, and goes when the accounts can be read again.
        if (c.accounts.areUnreadable()) return SendResult(SendEnd.NOTHING)
        suspend fun shown() = c.settings.current().notificationContentFor(c.vault.enabled)
        val claimed = try {
            c.outbox.begin(id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        // Gone, or already being sent. Or the list can't be opened.
        if (claimed == null) return SendResult(if (runCatching { c.outbox.isUnopened(id) }.getOrDefault(false)) SendEnd.UNOPENED else SendEnd.NOTHING)
        val (item, raw) = claimed
        // MailCtrl was ended while the server was taking this message: it may have gone out, so not by itself again.
        if (item.handed && item.error == null) {
            val note = text(R.string.later_maybe_sent)
            runCatching { c.outbox.finish(id, sent = false, error = note) }
            c.accounts.get(item.accountId)?.let { c.notifier.sendFailed(it, item.draft.subject, note, shown()) }
            return SendResult(SendEnd.HELD, note)
        }
        // A message that failed before waits for "Send now" (which clears the note); it never goes out by itself.
        if (item.error != null) {
            runCatching { c.outbox.finish(id, sent = false, error = item.error) }
            return SendResult(SendEnd.NOTHING)
        }
        val account = c.accounts.get(item.accountId)
        var accepted = item.sentAt != null
        var end = SendEnd.FAILED
        var error: String? = null
        try {
            when {
                account == null -> error = text(R.string.error_no_account)
                // The list is readable but this message isn't: it stays where it is, with the reason.
                raw == null -> {
                    error = text(R.string.later_unreadable)
                    end = SendEnd.HELD
                }
                // Passwords are sealed with the app PIN and MailCtrl is locked: it goes out once you unlock.
                c.backgroundBlocked() -> {
                    error = text(R.string.later_locked)
                    end = SendEnd.HELD
                }
                else -> {
                    val copied = if (item.sentAt != null) {
                        c.mail.saveCopy(item.accountId, raw, item.sentAt)
                    } else {
                        c.mail.sendPrepared(
                            item.accountId,
                            raw,
                            onHanded = { if (!c.outbox.handed(id)) throw NotNotedException() },
                            onAccepted = {
                                accepted = true
                                c.outbox.accepted(id, System.currentTimeMillis())
                            },
                        )
                    }
                    end = when {
                        copied -> SendEnd.SENT
                        c.mail.lacksSent(item.accountId) -> SendEnd.SENT_NO_COPY
                        tries < MAX_TRIES -> SendEnd.COPY_LATER
                        else -> {
                            error = text(R.string.sent_no_copy)
                            SendEnd.HELD
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            // Stopped by Android while it was being sent: it may or may not have gone out, so it is not tried again
            // by itself. It stays listed with that note until you send it again or cancel it.
            val note = if (accepted) null else text(R.string.later_interrupted)
            withContext(NonCancellable) { runCatching { c.outbox.finish(id, sent = false, error = note) } }
            throw e
        } catch (e: LockedException) {
            error = text(R.string.later_locked)
            end = SendEnd.HELD
        } catch (e: Throwable) {
            // Only when the server never had all of it is another try certain not to send it twice.
            if ((LaterWork.neverConnected(e) || e is NotHandedException) && tries < MAX_UNREACHED) {
                end = SendEnd.LATER
            } else {
                error = e.friendlyMessage()
                end = if (e is MaybeSentException) SendEnd.HELD else SendEnd.FAILED
            }
        }
        // Unlocked again while it was being held back: nothing would come to fetch it any more.
        if (error == text(R.string.later_locked) && !c.backgroundBlocked() && tries < MAX_TRIES) {
            error = null
            end = if (accepted) SendEnd.COPY_LATER else SendEnd.LATER
        }
        val sent = end == SendEnd.SENT || end == SendEnd.SENT_NO_COPY
        runCatching { c.outbox.finish(id, sent = sent, error = error) }
        if (sent) c.tidyFiles()
        // Once: when it goes out, not when only its copy follows.
        if (accepted && item.sentAt == null) runCatching { c.afterSent(item.draft) }
        if (error != null && !accepted && account != null) c.notifier.sendFailed(account, item.draft.subject, error, shown())
        return SendResult(end, error)
    }
}

/** Sends one waiting message when its time has come. */
class OutboxWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_ID) ?: return Result.success()
        val c = applicationContext.container
        return when (Sending.send(applicationContext, c, id, runAttemptCount).end) {
            SendEnd.LATER, SendEnd.COPY_LATER -> Result.retry()
            // Tried again for a few minutes, then you're told.
            SendEnd.UNOPENED -> if (runAttemptCount < 3) {
                Result.retry()
            } else {
                c.outbox.hold(id)
                c.notifier.sendUnopened(c.outbox.unopened.value)
                Result.success()
            }
            else -> Result.success()
        }
    }

    companion object {
        const val KEY_ID = "id"
    }
}

/** Does on the server what you did to mail without a connection. */
class PendingWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        // Sealed passwords: it's done when you open MailCtrl.
        if (c.backgroundBlocked()) return Result.success()
        return if (c.actions.catchUpAll() || runAttemptCount >= MAX_TRIES) Result.success() else Result.retry()
    }

    private companion object {
        /** After this it waits until MailCtrl opens or a list is refreshed. */
        const val MAX_TRIES = 8
    }
}

/** Shows snoozed messages again when their time has come, with a notification, and sets up the next wake-up. */
class SnoozeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        try {
            c.wakeSnoozed()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // The messages show again the next time MailCtrl opens.
        }
        return Result.success()
    }
}
