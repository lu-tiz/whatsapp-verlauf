package de.waarchiv

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var db: MessageDb
    private lateinit var listView: ListView
    private lateinit var emptyView: TextView
    private lateinit var statusView: TextView
    private lateinit var btnAccess: Button
    private lateinit var searchBox: EditText

    private var rows: List<Row> = emptyList()
    private var searching = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        title = "WA-Archiv"

        db = MessageDb.get(this)
        listView = findViewById(R.id.list)
        emptyView = findViewById(R.id.empty)
        statusView = findViewById(R.id.status)
        btnAccess = findViewById(R.id.btnAccess)
        searchBox = findViewById(R.id.search)

        btnAccess.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        findViewById<Button>(R.id.btnBattery).setOnClickListener {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }

        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = refresh()
        })

        listView.setOnItemClickListener { _, _, position, _ ->
            val chat = rows.getOrNull(position)?.tag ?: return@setOnItemClickListener
            startActivity(
                Intent(this, ChatActivity::class.java).putExtra(ChatActivity.EXTRA_CHAT, chat)
            )
        }

        listView.setOnItemLongClickListener { _, _, position, _ ->
            val chat = rows.getOrNull(position)?.tag
            if (!searching && chat != null) confirmDelete(chat)
            true
        }
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
        refresh()
    }

    private fun isListenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return flat?.contains(packageName) == true
    }

    private fun updateStatus() {
        if (isListenerEnabled()) {
            statusView.text = "✓ Zugriff aktiv – neue WhatsApp-Nachrichten werden gespeichert."
            btnAccess.visibility = View.GONE
        } else {
            statusView.text = "Zugriff fehlt. Erlaube WA-Archiv unter „Benachrichtigungszugriff“, " +
                "sonst werden keine Nachrichten gespeichert."
            btnAccess.visibility = View.VISIBLE
        }
    }

    private fun refresh() {
        val query = searchBox.text.toString().trim()
        searching = query.isNotEmpty()

        rows = if (searching) {
            db.search(query).map {
                Row(
                    line1 = "${it.chat} · ${it.sender}" + if (it.deleted) "  ⚠ vermutlich gelöscht" else "",
                    line2 = it.text,
                    line3 = formatTime(it.time),
                    warn = it.deleted,
                    tag = it.chat
                )
            }
        } else {
            db.chats().map {
                Row(
                    line1 = it.chat,
                    line2 = it.lastText,
                    line3 = "${formatTime(it.lastTime)} · ${it.count} Nachrichten",
                    tag = it.chat
                )
            }
        }

        listView.adapter = RowAdapter(this, rows)
        if (rows.isEmpty()) {
            emptyView.visibility = View.VISIBLE
            emptyView.text = if (searching) {
                "Keine Treffer."
            } else {
                "Noch keine Nachrichten gespeichert.\nSobald dir jemand bei WhatsApp schreibt, erscheint der Chat hier."
            }
        } else {
            emptyView.visibility = View.GONE
        }
    }

    private fun confirmDelete(chat: String) {
        AlertDialog.Builder(this)
            .setTitle("Chat aus dem Archiv löschen?")
            .setMessage("Alle gespeicherten Nachrichten von „$chat“ werden aus WA-Archiv entfernt. Bei WhatsApp selbst ändert sich nichts.")
            .setPositiveButton("Löschen") { _, _ ->
                db.deleteChat(chat)
                refresh()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }
}
