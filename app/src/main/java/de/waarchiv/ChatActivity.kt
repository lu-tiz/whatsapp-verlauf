package de.waarchiv

import android.app.Activity
import android.os.Bundle
import android.widget.ListView

class ChatActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        val chat = intent.getStringExtra(EXTRA_CHAT)
        if (chat == null) {
            finish()
            return
        }
        title = chat

        val rows = MessageDb.get(this).messages(chat).map {
            Row(
                line1 = it.sender + if (it.deleted) "  ⚠ vermutlich gelöscht" else "",
                line2 = it.text,
                line3 = formatTime(it.time),
                warn = it.deleted
            )
        }

        val list = findViewById<ListView>(R.id.chatList)
        list.adapter = RowAdapter(this, rows)
        if (rows.isNotEmpty()) list.setSelection(rows.size - 1)
    }

    companion object {
        const val EXTRA_CHAT = "chat"
    }
}
