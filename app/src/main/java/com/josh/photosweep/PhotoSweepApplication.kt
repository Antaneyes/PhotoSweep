package com.josh.photosweep

import android.app.Application
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.video.VideoFrameDecoder
import com.josh.photosweep.gecko.GeckoBridge
import okio.Path.Companion.toPath

class PhotoSweepApplication : Application(), SingletonImageLoader.Factory {
    val bridge: GeckoBridge by lazy { GeckoBridge(this) }

    override fun newImageLoader(context: android.content.Context): ImageLoader =
        ImageLoader.Builder(context)
            // Keep grid thumbnails across recompositions and process restarts.
            // Signed Google URLs remain subject to their own expiry, while the
            // bridge fallback still refreshes an expired entry when required.
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("photosweep-images").absolutePath.toPath())
                    .maxSizeBytes(100L * 1024L * 1024L)
                    .build()
            }
            .components { add(VideoFrameDecoder.Factory()) }
            .build()
}
