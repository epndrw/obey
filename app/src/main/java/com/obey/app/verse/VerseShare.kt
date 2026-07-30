package com.obey.app.verse

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.obey.app.data.verse.DisplayVerse
import java.io.File

/**
 * Renders a verse to a shareable image.
 *
 * Drawn with the platform text stack rather than screenshotting the composable:
 * the share image should be a clean composition at a fixed size, not whatever
 * happened to be on screen behind it.
 */
object VerseShare {

    private const val WIDTH = 1080
    private const val HEIGHT = 1080
    private const val MARGIN = 96
    private const val SHARE_DIR = "shared"
    private const val FILE_NAME = "verse.png"

    fun share(context: Context, verse: DisplayVerse) {
        val uri = runCatching { writeImage(context, verse) }.getOrNull()

        val intent = if (uri != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "${verse.text}\n\n${verse.reference}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            // Rendering failed: still let the user share, just as text.
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "${verse.text}\n\n${verse.reference}")
            }
        }

        runCatching {
            context.startActivity(
                Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun writeImage(context: Context, verse: DisplayVerse): android.net.Uri {
        val bitmap = createBitmap(verse)
        val directory = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
        val file = File(directory, FILE_NAME)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()

        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun createBitmap(verse: DisplayVerse): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0A0A0A")
            textSize = 46f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val body = StaticLayout.Builder
            .obtain(verse.text, 0, verse.text.length, bodyPaint, WIDTH - MARGIN * 2)
            .setLineSpacing(14f, 1f)
            .build()

        val referencePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0A0A0A")
            alpha = 150
            textSize = 28f
            letterSpacing = 0.15f
        }

        // Vertically centre the block rather than pinning it to the top.
        val totalHeight = body.height + 64 + referencePaint.textSize
        val top = (HEIGHT - totalHeight) / 2f

        canvas.save()
        canvas.translate(MARGIN.toFloat(), top)
        body.draw(canvas)
        canvas.restore()

        canvas.drawText(
            verse.reference.uppercase(),
            MARGIN.toFloat(),
            top + body.height + 64,
            referencePaint,
        )
        return bitmap
    }
}
