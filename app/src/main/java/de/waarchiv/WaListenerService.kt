package de.waarchiv

import android.app.Notification
import android.app.Person
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.Executors

private val PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

/** Sammelbenachrichtigungen und Statusmeldungen, die keine echten Nachrichten sind. */
private val IGNORE = Regex(
    "^\\d+\\s+(neue\\s+|new\\s+)?(nachrichten|messages)|" +
        "nachrichten werden abgerufen|checking for new messages",
    RegexOption.IGNORE_CASE
)

/** Platzhalter, den WhatsApp anzeigt, wenn jemand eine Nachricht "für alle" löscht. */
private val DELETED = Regex(
    "diese nachricht wurde gelöscht|this message was deleted|" +
        "du hast diese nachricht gelöscht|you deleted this message",
    RegexOption.IGNORE_CASE
)

private data class Parsed(val sender: String, val text: String, val time: Long)

class WaListenerService : NotificationListenerService() {

    private val executor = Executors.newSingleThreadExecutor()

    override fun onListenerConnected() {
        // Bereits sichtbare Benachrichtigungen beim Start nachholen
        try {
            activeNotifications?.forEach { handle(it) }
        } catch (_: Exception) {
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) handle(sbn)
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }

    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName !in PACKAGES) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = n.extras ?: return

        val title = (extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_TITLE))
            ?.toString()?.trim().orEmpty()
        if (title.isEmpty() || title.equals("WhatsApp", ignoreCase = true)) return

        val parsed = parseMessages(extras, title, n.`when`)
        if (parsed.isEmpty()) return

        val appContext = applicationContext
        executor.execute {
            val db = MessageDb.get(appContext)
            for (m in parsed) store(db, title, m)
        }
    }

    @Suppress("DEPRECATION")
    private fun parseMessages(extras: Bundle, title: String, fallbackTime: Long): List<Parsed> {
        val out = ArrayList<Parsed>()

        val array = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (array != null) {
            for (item in array) {
                val b = item as? Bundle ?: continue
                val text = b.getCharSequence("text")?.toString()?.trim().orEmpty()
                if (text.isEmpty()) continue
                val time = b.getLong("time", fallbackTime)
                val person = b.getParcelable<Person>("sender_person")
                val sender = (person?.name?.toString()
                    ?: b.getCharSequence("sender")?.toString()
                    ?: title).trim().ifEmpty { title }
                out.add(Parsed(sender, text, time))
            }
        }

        if (out.isEmpty()) {
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            if (text.isNotEmpty()) out.add(Parsed(title, text, fallbackTime))
        }
        return out
    }

    private fun store(db: MessageDb, chat: String, m: Parsed) {
        if (IGNORE.containsMatchIn(m.text)) return

        if (DELETED.containsMatchIn(m.text)) {
            // Platzhalter nur einmal verarbeiten (UNIQUE-Constraint verhindert Doppelungen)
            if (db.insert(chat, m.sender, m.text, m.time, FLAG_MARKER)) {
                db.markDeleted(chat, m.sender, m.time)
            }
            return
        }
        db.insert(chat, m.sender, m.text, m.time, FLAG_NORMAL)
    }
}
