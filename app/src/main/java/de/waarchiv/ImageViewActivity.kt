package de.waarchiv

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.ImageView
import kotlin.math.max

class ImageViewActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val path = intent.getStringExtra(EXTRA_PATH)
        if (path == null) {
            finish()
            return
        }
        title = intent.getStringExtra(EXTRA_TITLE) ?: "Bild"

        val imageView = ImageView(this).apply {
            setBackgroundColor(Color.BLACK)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        setContentView(imageView)

        val dm = resources.displayMetrics
        val target = max(dm.widthPixels, dm.heightPixels)
        Thread {
            val bmp = Thumbs.decode(path, target)
            runOnUiThread { if (!isDestroyed && bmp != null) imageView.setImageBitmap(bmp) }
        }.start()
    }

    companion object {
        const val EXTRA_PATH = "path"
        const val EXTRA_TITLE = "title"
    }
}
