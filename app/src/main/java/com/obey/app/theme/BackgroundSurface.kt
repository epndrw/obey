package com.obey.app.theme

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Paints the chosen background behind the whole launcher.
 *
 * Bitmaps decode off the main thread via produceState. Until the decode lands
 * the flat theme colour shows through, which is exactly the PURE look, so there
 * is never a blank flash.
 */
@Composable
fun BackgroundSurface(
    source: BackgroundSource,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (source) {
            is BackgroundSource.Pure -> Unit

            is BackgroundSource.Gradient -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(source.top, source.bottom))),
            )

            is BackgroundSource.Asset -> {
                val context = LocalContext.current
                val bitmap by produceState<ImageBitmap?>(initialValue = null, source.path) {
                    value = withContext(Dispatchers.IO) {
                        runCatching {
                            context.assets.open(source.path).use { stream ->
                                BitmapFactory.decodeStream(stream)?.asImageBitmap()
                            }
                        }.getOrNull()
                    }
                }
                bitmap?.let { image ->
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
        content()
    }
}

/**
 * Draws everything inside at zero saturation.
 *
 * Implemented with saveLayer + a ColorMatrix filter rather than
 * `Modifier.graphicsLayer`: the graphics-layer scope exposes renderEffect but no
 * colour filter, and the RenderEffect route would be API 31+ only. This works
 * from minSdk 26.
 */
fun Modifier.grayscale(enabled: Boolean): Modifier =
    if (!enabled) this else drawWithContent {
        val paint = Paint().apply {
            colorFilter = ColorFilter.colorMatrix(
                ColorMatrix().apply { setToSaturation(0f) },
            )
        }
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(Offset.Zero, size), paint)
            drawContent()
            canvas.restore()
        }
    }
