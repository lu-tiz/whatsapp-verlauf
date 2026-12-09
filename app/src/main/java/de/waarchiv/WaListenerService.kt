package de.waarchiv

import android.app.Notification
import android.app.Person
import android.content.ContentUris
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max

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

/** exact = true: Zeitstempel stammt aus der Nachricht selbst (Voraussetzung für Bearbeitungs-Erkennung). */
private data class Parsed(val sender: String, val text: String, val time: Long, val exact: Boolean)

class WaListenerService : NotificationListenerService() {

    private val executor = Executors.newSingleThreadExecutor()
    private var imageObserver: ContentObserver? = null

    override fun onListenerConnected() {
        // Bereits sichtbare Benachrichtigungen beim Start nachholen
        try {
            activeNotifications?.forEach { handle(it) }
        } catch (_: Exception) {
        }
        registerImageObserver()
        executor.execute { scanImages() }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) handle(sbn)
    }

    override fun onDestroy() {
        imageObserver?.let { contentResolver.unregisterContentObserver(it) }
        imageObserver = null
        executor.shutdown()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ Nachrichten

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
                out.add(Parsed(sender, text, time, true))
            }
        }

        if (out.isEmpty()) {
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            if (text.isNotEmpty()) out.add(Parsed(title, text, fallbackTime, false))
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
        if (m.exact) {
            // Gleicher Zeitstempel, anderer Text = Nachricht wurde bearbeitet
            db.upsertMessage(chat, m.sender, m.text, m.time)
        } else {
            db.insert(chat, m.sender, m.text, m.time, FLAG_NORMAL)
        }
    }

    // ------------------------------------------------------------------ Bilder

    private fun registerImageObserver() {
        if (imageObserver != null) return
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                try {
                    executor.execute { scanImages() }
                } catch (_: Exception) {
                }
            }
        }
        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, obs
        )
        imageObserver = obs
    }

    /**
     * Sucht neue Bilder aus den WhatsApp-Bilderordnern (empfangene, nicht gesendete)
     * und kopiert sie in den privaten App-Speicher.
     */
    private fun scanImages() {
        val prefs = getSharedPreferences("state", MODE_PRIVATE)
        val last = prefs.getLong("img_last", -1L)
        val nowSec = System.currentTimeMillis() / 1000
        if (last < 0) {
            // Erster Start: nur Bilder sichern, die ab jetzt neu hinzukommen
            prefs.edit().putLong("img_last", nowSec).apply()
            return
        }

        val db = MessageDb.get(applicationContext)
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED
        )
        @Suppress("DEPRECATION")
        val data = MediaStore.Images.Media.DATA
        val selection = "${MediaStore.Images.Media.DATE_ADDED} >= ? AND $data LIKE ? " +
            "AND $data NOT LIKE ? AND $data NOT LIKE ?"
        val args = arrayOf(
            (last - 60).toString(),
            "%WhatsApp%Images%",
            "%/Sent/%",
            "%/Private/%"
        )

        var newest = last
        try {
            contentResolver.query(
                uri, projection, selection, args,
                "${MediaStore.Images.Media.DATE_ADDED} ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val name = c.getString(1) ?: continue
                    val added = c.getLong(2)
                    if (db.hasMedia(name) || copyImage(db, id, name, added * 1000)) {
                        newest = max(newest, added)
                    }
                }
            }
        } catch (_: SecurityException) {
            return // Bildzugriff noch nicht erlaubt
        } catch (_: Exception) {
            return
        }
        if (newest > last) prefs.edit().putLong("img_last", newest).apply()
    }

    private fun copyImage(db: MessageDb, id: Long, name: String, timeMs: Long): Boolean {
        val dest = File(File(filesDir, "media").apply { mkdirs() }, "${id}_$name")
        return try {
            val src = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
            val input = contentResolver.openInputStream(src) ?: return false
            input.use { i -> dest.outputStream().use { o -> i.copyTo(o) } }
            db.insertMedia(name, dest.absolutePath, timeMs)
            true
        } catch (_: Exception) {
            dest.delete()
            false
        }
    }
}
