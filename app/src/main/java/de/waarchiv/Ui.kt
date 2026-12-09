package de.waarchiv

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Row(
    val line1: String,
    val line2: String,
    val line3: String,
    val warn: Boolean = false,
    val tag: String = ""
)

/** Text der Nachricht; bei bearbeiteten Nachrichten mit den früheren Fassungen darunter. */
fun Msg.displayText(): String {
    if (history.isEmpty()) return text
    val sb = StringBuilder("Jetzt: ").append(text)
    history.asReversed().forEachIndexed { i, old ->
        sb.append("\n").append(if (i == 0) "Vorher: " else "Davor: ").append(old)
    }
    return sb.toString()
}

/** Hinweise hinter dem Absendernamen. */
fun Msg.titleSuffix(): String = buildString {
    if (history.isNotEmpty()) append("  ✎ bearbeitet")
    if (deleted) append("  ⚠ vermutlich gelöscht")
}

fun formatTime(t: Long): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(t))

class RowAdapter(private val ctx: Context, private val rows: List<Row>) : BaseAdapter() {

    override fun getCount() = rows.size

    override fun getItem(position: Int) = rows[position]

    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView
            ?: LayoutInflater.from(ctx).inflate(R.layout.item_row, parent, false)
        val r = rows[position]
        view.findViewById<TextView>(R.id.line1).apply {
            text = r.line1
            setTextColor(if (r.warn) 0xFFC62828.toInt() else 0xFF212121.toInt())
        }
        view.findViewById<TextView>(R.id.line2).text = r.line2
        view.findViewById<TextView>(R.id.line3).text = r.line3
        return view
    }
}
