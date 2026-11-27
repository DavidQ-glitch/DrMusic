package com.drmusic.player

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import com.drmusic.player.data.media.ArtworkFetcher
import com.drmusic.player.data.media.ArtworkKeyer
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class DrMusicApp : Application(), SingletonImageLoader.Factory {
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(ArtworkKeyer())
                add(ArtworkFetcher.Factory())
            }
            .crossfade(true)
            .build()
}
