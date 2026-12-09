package de.waarchiv

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** deleted = 0: normal, 1: Löschhinweis erkannt, 2: interne Markierungszeile (wird nie angezeigt) */
const val FLAG_NORMAL = 0
const val FLAG_DELETED = 1
const val FLAG_MARKER = 2

data class Msg(
    val id: Long,
    val chat: String,
    val sender: String,
    val text: String,
    val time: Long,
    val deleted: Boolean,
    /** Frühere Fassungen dieser Nachricht (älteste zuerst), falls sie bearbeitet wurde. */
    val history: List<String> = emptyList()
)

data class ChatInfo(
    val chat: String,
    val lastText: String,
    val lastTime: Long,
    val count: Int
)

data class MediaItem(
    val id: Long,
    val name: String,
    val path: String,
    val time: Long
)

class MessageDb private constructor(ctx: Context) :
    SQLiteOpenHelper(ctx.applicationContext, "waarchiv.db", null, 3) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE messages(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                chat TEXT NOT NULL,
                sender TEXT NOT NULL,
                text TEXT NOT NULL,
                time INTEGER NOT NULL,
                deleted INTEGER NOT NULL DEFAULT 0,
                UNIQUE(chat, sender, text, time)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_chat_time ON messages(chat, time)")
        createMediaTable(db)
        createEditsTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createMediaTable(db)
        if (oldVersion < 3) createEditsTable(db)
    }

    private fun createMediaTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS media(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL UNIQUE,
                path TEXT NOT NULL,
                time INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createEditsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS edits(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                msg_id INTEGER NOT NULL,
                old_text TEXT NOT NULL,
                new_text TEXT NOT NULL,
                seen INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_edits_msg ON edits(msg_id)")
    }

    // ------------------------------------------------------------------ Nachrichten

    /** Gibt true zurück, wenn die Zeile neu war (nicht schon vorhanden). */
    @Synchronized
    fun insert(chat: String, sender: String, text: String, time: Long, flag: Int): Boolean {
        val cv = ContentValues().apply {
            put("chat", chat)
            put("sender", sender)
            put("text", text)
            put("time", time)
            put("deleted", flag)
        }
        return writableDatabase.insertWithOnConflict(
            "messages", null, cv, SQLiteDatabase.CONFLICT_IGNORE
        ) != -1L
    }

    /**
     * Speichert eine Nachricht mit echtem Zeitstempel. Gibt es schon eine Nachricht desselben
     * Absenders im selben Chat mit genau diesem Zeitstempel, aber anderem Text, gilt das als
     * Bearbeitung: Die bisherige Fassung wandert in den Verlauf, der neue Text wird aktuell.
     */
    @Synchronized
    fun upsertMessage(chat: String, sender: String, text: String, time: Long) {
        val db = writableDatabase
        var id = -1L
        var current = ""
        db.rawQuery(
            "SELECT id, text FROM messages " +
                "WHERE chat = ? AND sender = ? AND time = ? AND deleted < $FLAG_MARKER " +
                "ORDER BY id LIMIT 1",
            arrayOf(chat, sender, time.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                id = c.getLong(0)
                current = c.getString(1)
            }
        }

        if (id < 0) {
            insert(chat, sender, text, time, FLAG_NORMAL)
            return
        }
        if (current == text) return

        // Eine ältere Fassung, die erneut auftaucht, ist keine neue Bearbeitung
        val known = db.rawQuery(
            "SELECT 1 FROM edits WHERE msg_id = ? AND old_text = ? LIMIT 1",
            arrayOf(id.toString(), text)
        ).use { it.moveToFirst() }
        if (known) return

        val changed = db.updateWithOnConflict(
            "messages",
            ContentValues().apply { put("text", text) },
            "id = ?",
            arrayOf(id.toString()),
            SQLiteDatabase.CONFLICT_IGNORE
        )
        if (changed > 0) {
            val ev = ContentValues().apply {
                put("msg_id", id)
                put("old_text", current)
                put("new_text", text)
                put("seen", System.currentTimeMillis())
            }
            db.insert("edits", null, ev)
        }
    }

    /**
     * Markiert die Nachricht als "vermutlich gelöscht". Zuerst wird versucht, die Nachricht
     * mit genau diesem Zeitstempel zu treffen, sonst die letzte Nachricht dieses Absenders.
     */
    @Synchronized
    fun markDeleted(chat: String, sender: String, time: Long) {
        val db = writableDatabase
        db.execSQL(
            "UPDATE messages SET deleted = $FLAG_DELETED " +
                "WHERE chat = ? AND sender = ? AND time = ? AND deleted = $FLAG_NORMAL",
            arrayOf<Any?>(chat, sender, time)
        )
        val changed = db.compileStatement("SELECT changes()").simpleQueryForLong()
        if (changed > 0) return
        db.execSQL(
            "UPDATE messages SET deleted = $FLAG_DELETED WHERE id = (" +
                "SELECT id FROM messages WHERE chat = ? AND sender = ? AND deleted = $FLAG_NORMAL " +
                "ORDER BY time DESC LIMIT 1)",
            arrayOf<Any?>(chat, sender)
        )
    }

    fun chats(): List<ChatInfo> {
        val out = ArrayList<ChatInfo>()
        val sql = """
            SELECT m.chat, m.text, m.time, c.cnt
            FROM messages m
            JOIN (
                SELECT chat, MAX(time) AS mt, COUNT(*) AS cnt
                FROM messages WHERE deleted < $FLAG_MARKER GROUP BY chat
            ) c ON m.chat = c.chat AND m.time = c.mt
            WHERE m.deleted < $FLAG_MARKER
            GROUP BY m.chat
            ORDER BY m.time DESC
        """.trimIndent()
        readableDatabase.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                out.add(ChatInfo(c.getString(0), c.getString(1), c.getLong(2), c.getInt(3)))
            }
        }
        return out
    }

    fun messages(chat: String): List<Msg> {
        val out = ArrayList<Msg>()
        readableDatabase.rawQuery(
            "SELECT id, chat, sender, text, time, deleted FROM messages " +
                "WHERE chat = ? AND deleted < $FLAG_MARKER ORDER BY time ASC, id ASC",
            arrayOf(chat)
        ).use { c ->
            while (c.moveToNext()) out.add(readMsg(c))
        }
        return withHistory(out)
    }

    fun search(query: String): List<Msg> {
        val out = ArrayList<Msg>()
        val like = "%" + query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        readableDatabase.rawQuery(
            "SELECT id, chat, sender, text, time, deleted FROM messages " +
                "WHERE deleted < $FLAG_MARKER AND (" +
                "text LIKE ? ESCAPE '\\' OR chat LIKE ? ESCAPE '\\' OR sender LIKE ? ESCAPE '\\' " +
                "OR id IN (SELECT msg_id FROM edits WHERE old_text LIKE ? ESCAPE '\\')) " +
                "ORDER BY time DESC LIMIT 500",
            arrayOf(like, like, like, like)
        ).use { c ->
            while (c.moveToNext()) out.add(readMsg(c))
        }
        return withHistory(out)
    }

    @Synchronized
    fun deleteChat(chat: String) {
        val db = writableDatabase
        db.execSQL(
            "DELETE FROM edits WHERE msg_id IN (SELECT id FROM messages WHERE chat = ?)",
            arrayOf<Any?>(chat)
        )
        db.delete("messages", "chat = ?", arrayOf(chat))
    }

    private fun withHistory(list: List<Msg>): List<Msg> {
        if (list.isEmpty()) return list
        val map = HashMap<Long, MutableList<String>>()
        readableDatabase.rawQuery(
            "SELECT msg_id, old_text FROM edits ORDER BY id ASC", null
        ).use { c ->
            while (c.moveToNext()) {
                map.getOrPut(c.getLong(0)) { ArrayList() }.add(c.getString(1))
            }
        }
        if (map.isEmpty()) return list
        return list.map { m -> map[m.id]?.let { m.copy(history = it) } ?: m }
    }

    private fun readMsg(c: android.database.Cursor) = Msg(
        id = c.getLong(0),
        chat = c.getString(1),
        sender = c.getString(2),
        text = c.getString(3),
        time = c.getLong(4),
        deleted = c.getInt(5) == FLAG_DELETED
    )

    // ------------------------------------------------------------------ Bilder

    fun hasMedia(name: String): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM media WHERE name = ? LIMIT 1", arrayOf(name))
            .use { it.moveToFirst() }

    @Synchronized
    fun insertMedia(name: String, path: String, time: Long): Boolean {
        val cv = ContentValues().apply {
            put("name", name)
            put("path", path)
            put("time", time)
        }
        return writableDatabase.insertWithOnConflict(
            "media", null, cv, SQLiteDatabase.CONFLICT_IGNORE
        ) != -1L
    }

    fun media(): List<MediaItem> {
        val out = ArrayList<MediaItem>()
        readableDatabase.rawQuery(
            "SELECT id, name, path, time FROM media ORDER BY time DESC, id DESC", null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(MediaItem(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3)))
            }
        }
        return out
    }

    @Synchronized
    fun deleteMedia(id: Long) {
        writableDatabase.delete("media", "id = ?", arrayOf(id.toString()))
    }

    companion object {
        @Volatile
        private var instance: MessageDb? = null

        fun get(ctx: Context): MessageDb =
            instance ?: synchronized(this) {
                instance ?: MessageDb(ctx).also { instance = it }
            }
    }
}
