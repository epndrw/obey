package com.obey.app.verse

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.obey.app.theme.BackgroundSource
import com.obey.app.theme.legibility.LegibilityPlan
import com.obey.app.theme.legibility.TextTone
import java.io.File

/** The minimum a verse needs to be shareable, from either the home screen or the reader. */
data class ShareableVerse(val reference: String, val text: String)

/** Aspect variants: a story-shaped one and a square one. */
enum class ShareFormat(val width: Int, val height: Int, val fileName: String) {
    STORY(1080, 1920, "verse_story.png"),
    SQUARE(1080, 1080, "verse_square.png"),
}

/**
 * Renders a verse to a shareable image over the user's current background.
 *
 * Drawn with the platform text stack rather than screenshotting the composable:
 * a share image should be a deliberate composition at a fixed size, not whatever
 * happened to be on screen. It reuses the SAME [LegibilityPlan] the home screen
 * uses, so a shared image can never be less readable than the app itself.
 */
object VerseShare {

    private const val SHARE_DIR = "shared"
    private const val AUTHORITY_SUFFIX = ".fileprovider"

    /** Simple text-only share, used where no themed render is available. */
    fun share(context: Context, verse: ShareableVerse) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "${verse.text}\n\n${verse.reference}")
        }
        launchChooser(context, intent)
    }

    /**
     * Themed share. Writes both formats and shares [format]; the other is left
     * in the cache so a future picker can offer it without re-rendering.
     */
    fun shareImage(
        context: Context,
        verse: ShareableVerse,
        background: BackgroundSource,
        plan: LegibilityPlan,
        includeWordmark: Boolean,
        format: ShareFormat = ShareFormat.STORY,
    ) {
        val uri = runCatching {
            // Render BOTH variants: the story shape for feeds and the square for
            // posts. Sharing hands over [format]; the other stays in the cache so
            // a future format picker costs nothing to add.
            var shared: File? = null
            for (variant in ShareFormat.entries) {
                val bitmap = render(context, verse, background, plan, includeWordmark, variant)
                val file = write(context, bitmap, variant)
                bitmap.recycle()
                if (variant == format) shared = file
            }
            fileUri(context, requireNotNull(shared))
        }.getOrNull()

        if (uri == null) {
            // Rendering failed; still let the user share, just as text.
            share(context, verse)
            return
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "${verse.text}\n\n${verse.reference}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        launchChooser(context, intent)
    }

    private fun launchChooser(context: Context, intent: Intent) {
        runCatching {
            context.startActivity(
                Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun write(context: Context, bitmap: Bitmap, format: ShareFormat): File {
        val directory = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
        val file = File(directory, format.fileName)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    private fun fileUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)

    // ---- rendering ---------------------------------------------------------

    private fun render(
        context: Context,
        verse: ShareableVerse,
        background: BackgroundSource,
        plan: LegibilityPlan,
        includeWordmark: Boolean,
        format: ShareFormat,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(format.width, format.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val dark = plan.tone == TextTone.DARK
        val textColour = if (dark) Color.parseColor("#0A0A0A") else Color.WHITE
        val scrimColour = if (dark) Color.WHITE else Color.BLACK

        drawBackground(context, canvas, background, format, dark)
        drawScrim(canvas, format, scrimColour, plan.scrimAlpha)

        val margin = format.width * 0.11f
        val maxWidth = (format.width - margin * 2).toInt()

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColour
            textSize = format.width * 0.052f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        val body = StaticLayout.Builder
            .obtain(verse.text, 0, verse.text.length, bodyPaint, maxWidth)
            .setLineSpacing(bodyPaint.textSize * 0.45f, 1f)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()

        val referencePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColour
            alpha = 160
            textSize = format.width * 0.026f
            letterSpacing = 0.18f
        }

        val referenceGap = format.height * 0.035f
        val blockHeight = body.height + referenceGap + referencePaint.textSize
        val top = (format.height - blockHeight) / 2f

        canvas.save()
        canvas.translate(margin, top)
        body.draw(canvas)
        canvas.restore()

        canvas.drawText(
            verse.reference.uppercase(),
            margin,
            top + body.height + referenceGap,
            referencePaint,
        )

        if (includeWordmark) drawWordmark(canvas, format, textColour, margin)
        return bitmap
    }

    private fun drawBackground(
        context: Context,
        canvas: Canvas,
        background: BackgroundSource,
        format: ShareFormat,
        darkText: Boolean,
    ) {
        when (background) {
            is BackgroundSource.Pure ->
                canvas.drawColor(if (darkText) Color.WHITE else Color.parseColor("#0A0A0A"))

            is BackgroundSource.Gradient -> {
                val paint = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, format.height.toFloat(),
                        background.top.toArgb(), background.bottom.toArgb(),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(
                    0f, 0f, format.width.toFloat(), format.height.toFloat(), paint,
                )
            }

            is BackgroundSource.Asset -> {
                val decoded = runCatching {
                    context.assets.open(background.path).use { BitmapFactory.decodeStream(it) }
                }.getOrNull()

                if (decoded == null) {
                    canvas.drawColor(if (darkText) Color.WHITE else Color.parseColor("#0A0A0A"))
                    return
                }
                // Centre-crop to fill, matching ContentScale.Crop on the home screen.
                val scale = maxOf(
                    format.width.toFloat() / decoded.width,
                    format.height.toFloat() / decoded.height,
                )
                val scaledWidth = decoded.width * scale
                val scaledHeight = decoded.height * scale
                val left = (format.width - scaledWidth) / 2f
                val top = (format.height - scaledHeight) / 2f
                canvas.drawBitmap(
                    decoded,
                    null,
                    android.graphics.RectF(left, top, left + scaledWidth, top + scaledHeight),
                    Paint(Paint.FILTER_BITMAP_FLAG),
                )
                decoded.recycle()
            }
        }
    }

    /** Same shape as the on-screen scrim: transparent at top, strongest at the base. */
    private fun drawScrim(canvas: Canvas, format: ShareFormat, colour: Int, alpha: Float) {
        if (alpha <= 0f) return
        val paint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, format.height.toFloat(),
                intArrayOf(
                    withAlpha(colour, 0f),
                    withAlpha(colour, alpha * 0.85f),
                    withAlpha(colour, alpha),
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, format.width.toFloat(), format.height.toFloat(), paint)
    }

    private fun withAlpha(colour: Int, alpha: Float): Int =
        Color.argb(
            (alpha.coerceIn(0f, 1f) * 255).toInt(),
            Color.red(colour), Color.green(colour), Color.blue(colour),
        )

    /**
     * Small corner wordmark. This is what makes a shared verse recognisable as
     * coming from Obey; it is deliberately quiet, and can be turned off.
     */
    private fun drawWordmark(canvas: Canvas, format: ShareFormat, colour: Int, margin: Float) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colour
            alpha = 110
            textSize = format.width * 0.021f
            letterSpacing = 0.32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val label = "OBEY"
        val bounds = Rect()
        paint.getTextBounds(label, 0, label.length, bounds)
        canvas.drawText(label, margin, format.height - margin * 0.62f, paint)
    }

    private fun androidx.compose.ui.graphics.Color.toArgb(): Int = android.graphics.Color.argb(
        (alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt(),
    )
}
