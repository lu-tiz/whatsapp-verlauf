package de.waarchiv

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView
import java.io.File

class ImagesActivity : Activity() {

    private lateinit var db: MessageDb
    private lateinit var grid: GridView
    private lateinit var emptyView: TextView
    private var items: List<MediaItem> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_images)
        title = "Gespeicherte Bilder"

        db = MessageDb.get(this)
        grid = findViewById(R.id.grid)
        emptyView = findViewById(R.id.emptyImages)

        grid.setOnItemClickListener { _, _, position, _ ->
            val item = items.getOrNull(position) ?: return@setOnItemClickListener
            startActivity(
                Intent(this, ImageViewActivity::class.java)
                    .putExtra(ImageViewActivity.EXTRA_PATH, item.path)
                    .putExtra(ImageViewActivity.EXTRA_TITLE, formatTime(item.time))
            )
        }

        grid.setOnItemLongClickListener { _, _, position, _ ->
            items.getOrNull(position)?.let { confirmDelete(it) }
            true
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        // Einträge entfernen, deren Datei nicht mehr existiert
        items = db.media().filter { File(it.path).exists() }
        grid.adapter = ImageAdapter(this, items)
        if (items.isEmpty()) {
            emptyView.visibility = View.VISIBLE
            emptyView.text = "Noch keine Bilder gespeichert.\n\n" +
                "Es werden Bilder gesichert, die WhatsApp nach der Einrichtung auf dein Handy lädt. " +
                "Dafür muss der Bildzugriff erlaubt sein."
        } else {
            emptyView.visibility = View.GONE
        }
    }

    private fun confirmDelete(item: MediaItem) {
        AlertDialog.Builder(this)
            .setTitle("Bild aus dem Archiv löschen?")
            .setMessage("Das Bild wird nur aus WA-Archiv entfernt. In WhatsApp und deiner Galerie ändert sich nichts.")
            .setPositiveButton("Löschen") { _, _ ->
                File(item.path).delete()
                db.deleteMedia(item.id)
                refresh()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }
}

private class ImageAdapter(private val ctx: Context, private val items: List<MediaItem>) :
    BaseAdapter() {

    private val columns = 3
    private val size = ctx.resources.displayMetrics.widthPixels / columns

    override fun getCount() = items.size

    override fun getItem(position: Int) = items[position]

    override fun getItemId(position: Int) = items[position].id

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = (convertView as? ImageView) ?: ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = AbsListView.LayoutParams(size, size)
            setBackgroundColor(0xFFE0E0E0.toInt())
        }
        Thumbs.load(items[position].path, size, view)
        return view
    }
}
