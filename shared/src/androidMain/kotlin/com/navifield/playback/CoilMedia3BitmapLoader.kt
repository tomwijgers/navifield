package com.navifield.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import coil3.ImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.navifield.domain.dispatchers.AppDispatchers
import com.navifield.domain.model.CoverArtRequest
import com.navifield.domain.model.CoverArtSizeBucket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Media3 [BitmapLoader] backed by Coil 3's disk-first [ImageLoader] so lock-screen and Bluetooth
 * artwork loads offline using `coverArtId` cache keys without leaking auth tokens.
 */
@UnstableApi
class CoilMedia3BitmapLoader(
    context: Context,
    private val imageLoader: ImageLoader,
    private val dispatchers: AppDispatchers,
) : BitmapLoader {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)

    override fun supportsMimeType(mimeType: String): Boolean =
        mimeType.startsWith("image/", ignoreCase = true)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size)
        if (bitmap != null) {
            future.set(bitmap)
        } else {
            future.setException(IllegalArgumentException("Could not decode image bytes"))
        }
        return future
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        val coverArtId = Media3MetadataMapper.parseCoverArtId(uri)
        if (coverArtId == null) {
            future.setException(IllegalArgumentException("Unsupported artwork URI: $uri"))
            return future
        }

        val request =
            ImageRequest.Builder(appContext)
                .data(CoverArtRequest(coverArtId = coverArtId, sizeBucket = CoverArtSizeBucket.CARD))
                .allowHardware(false)
                .build()

        scope.launch {
            try {
                when (val result = imageLoader.execute(request)) {
                    is SuccessResult -> future.set(result.image.toBitmap())
                    is ErrorResult -> future.setException(result.throwable)
                }
            } catch (t: Throwable) {
                future.setException(t)
            }
        }
        return future
    }
}
