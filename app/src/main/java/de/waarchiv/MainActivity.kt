package de.waarchiv

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
    private lateinit var btnMedia: Button
    private lateinit var searchBox: EditText

    private var rows: List<Row> = emptyList()
    private var searching = false

    private val imagePermission: String
        get() = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        title = "WA-Archiv"

        db = MessageDb.get(this)
        listView = findViewById(R.id.list)
        emptyView = findViewById(R.id.empty)
        statusView = findViewById(R.id.status)
        btnAccess = findViewById(R.id.btnAccess)
        btnMedia = findViewById(R.id.btnMedia)
        searchBox = findViewById(R.id.search)

        btnAccess.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        btnMedia.setOnClickListener {
            requestPermissions(arrayOf(imagePermission), REQUEST_IMAGES)
        }
        findViewById<Button>(R.id.btnBattery).setOnClickListener {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        findViewById<Button>(R.id.btnImages).setOnClickListener {
            startActivity(Intent(this, ImagesActivity::class.java))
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

        // Beim ersten Start gleich um Bildzugriff bitten
        if (!hasImagePermission()) {
            requestPermissions(arrayOf(imagePermission), REQUEST_IMAGES)
        }
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
        refresh()
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        updateStatus()
    }

    private fun hasImagePermission() =
        checkSelfPermission(imagePermission) == PackageManager.PERMISSION_GRANTED

    private fun isListenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return flat?.contains(packageName) == true
    }

    private fun updateStatus() {
        val listener = isListenerEnabled()
        val images = hasImagePermission()

        val lines = ArrayList<String>()
        lines.add(
            if (listener) {
                "✓ Nachrichten: Zugriff aktiv, neue WhatsApp-Nachrichten werden gespeichert."
            } else {
                "Nachrichten: Zugriff fehlt. Erlaube WA-Archiv unter „Benachrichtigungszugriff“, " +
                    "sonst werden keine Nachrichten gespeichert."
            }
        )
        lines.add(
            if (images) {
                "✓ Bilder: Zugriff erlaubt, neue empfangene WhatsApp-Bilder werden gesichert."
            } else {
                "Bilder: Zugriff fehlt. Tippe auf „Bildzugriff erlauben“ und wähle „Alle zulassen“."
            }
        )
        statusView.text = lines.joinToString("\n\n")

        btnAccess.visibility = if (listener) View.GONE else View.VISIBLE
        btnMedia.visibility = if (images) View.GONE else View.VISIBLE
    }

    private fun refresh() {
        val query = searchBox.text.toString().trim()
        searching = query.isNotEmpty()

        rows = if (searching) {
            db.search(query).map {
                Row(
                    line1 = "${it.chat} · ${it.sender}" + it.titleSuffix(),
                    line2 = it.displayText(),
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

    companion object {
        private const val REQUEST_IMAGES = 1
    }
}
