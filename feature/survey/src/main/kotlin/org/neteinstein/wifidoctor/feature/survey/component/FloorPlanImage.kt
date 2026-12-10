package org.neteinstein.wifidoctor.feature.survey.component

import android.content.Context
import android.graphics.ImageDecoder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The floor plan picture at [uri], scaled down for the screen; `null` while it loads or if it can't be read. */
@Composable
internal fun rememberFloorPlan(uri: String?): ImageBitmap? {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, uri) { value = uri?.let { decodeFloorPlan(context, it) } }
    return bitmap
}

/**
 * Reads the picture the user picked. The photo picker grants this app read access to it until the
 * process ends, which is as long as the in-memory survey lasts: nothing is copied or kept.
 */
internal suspend fun decodeFloorPlan(context: Context, uri: String): ImageBitmap? = withContext(Dispatchers.IO) {
    try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri.toUri())) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > MAX_SIDE_PX) {
                val scale = MAX_SIDE_PX.toFloat() / longest
                decoder.setTargetSize((info.size.width * scale).roundToInt(), (info.size.height * scale).roundToInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }.asImageBitmap()
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        // Access ended (the process was restarted): the user picks the plan again.
        null
    }
}

private const val MAX_SIDE_PX = 1_600
