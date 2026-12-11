package com.example.ui.components

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private object SampledBitmapCache {
    private val cache = ConcurrentHashMap<Pair<Int, Int>, ImageBitmap>()

    fun get(resId: Int, maxDimPx: Int): ImageBitmap? = cache[resId to maxDimPx]

    fun put(resId: Int, maxDimPx: Int, bitmap: ImageBitmap) {
        cache[resId to maxDimPx] = bitmap
    }
}

/**
 * Decodes raster drawables off the main thread with [BitmapFactory.Options.inScaled] disabled,
 * RGB_565 memory footprint, and power-of-two subsampling after the first frame commits so large
 * JPEGs in res/drawable/ never stall initial window SurfaceSync.
 */
@Composable
fun SampledDrawableImage(
    @DrawableRes resId: Int,
    contentDescription: String?,
    maxDimensionPx: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val resources = LocalContext.current.applicationContext.resources
    val cached = SampledBitmapCache.get(resId, maxDimensionPx)
    val imageBitmapState = produceState<ImageBitmap?>(initialValue = cached, resId, maxDimensionPx) {
        if (value != null) return@produceState
        withFrameNanos { }
        val decoded = withContext(Dispatchers.IO) {
            decodeSampledBitmap(resources, resId, maxDimensionPx)
        }
        if (decoded != null) {
            SampledBitmapCache.put(resId, maxDimensionPx, decoded)
            value = decoded
        }
    }

    val bitmap = imageBitmapState.value
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh))
    }
}

private fun decodeSampledBitmap(
    resources: Resources,
    @DrawableRes resId: Int,
    maxDimensionPx: Int
): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        inScaled = false
    }
    BitmapFactory.decodeResource(resources, resId, bounds)
    val largestSide = maxOf(bounds.outWidth, bounds.outHeight)
    if (largestSide <= 0) return null

    var sampleSize = 1
    while (largestSide / (sampleSize * 2) >= maxDimensionPx) {
        sampleSize *= 2
    }

    val decodeOptions = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inScaled = false
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    val raw = BitmapFactory.decodeResource(resources, resId, decodeOptions) ?: return null
    raw.prepareToDraw()
    return raw.asImageBitmap()
}
