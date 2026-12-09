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
    val deleted: Boolean
)

data class ChatInfo(
    val chat: String,
    val lastText: String,
    val lastTime: Long,
    val count: Int
)

class MessageDb private constructor(ctx: Context) :
    SQLiteOpenHelper(ctx.applicationContext, "waarchiv.db", null, 1) {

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
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // noch keine Migrationen nötig
    }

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
        return out
    }

    fun search(query: String): List<Msg> {
        val out = ArrayList<Msg>()
        val like = "%" + query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        readableDatabase.rawQuery(
            "SELECT id, chat, sender, text, time, deleted FROM messages " +
                "WHERE deleted < $FLAG_MARKER AND (" +
                "text LIKE ? ESCAPE '\\' OR chat LIKE ? ESCAPE '\\' OR sender LIKE ? ESCAPE '\\') " +
                "ORDER BY time DESC LIMIT 500",
            arrayOf(like, like, like)
        ).use { c ->
            while (c.moveToNext()) out.add(readMsg(c))
        }
        return out
    }

    @Synchronized
    fun deleteChat(chat: String) {
        writableDatabase.delete("messages", "chat = ?", arrayOf(chat))
    }

    private fun readMsg(c: android.database.Cursor) = Msg(
        id = c.getLong(0),
        chat = c.getString(1),
        sender = c.getString(2),
        text = c.getString(3),
        time = c.getLong(4),
        deleted = c.getInt(5) == FLAG_DELETED
    )

    companion object {
        @Volatile
        private var instance: MessageDb? = null

        fun get(ctx: Context): MessageDb =
            instance ?: synchronized(this) {
                instance ?: MessageDb(ctx).also { instance = it }
            }
    }
}
