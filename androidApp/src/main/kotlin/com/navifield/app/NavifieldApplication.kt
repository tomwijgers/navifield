package com.navifield.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.navifield.data.repository.ReconnectSyncFlusher
import com.navifield.data.telemetry.PlaybackTelemetryObserver
import com.navifield.di.platformModule
import com.navifield.di.sharedCoreModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin

/**
 * Application entry point initializing Koin dependency injection and Coil 3 [SingletonImageLoader].
 */
class NavifieldApplication : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        if (GlobalContext.getOrNull() == null) {
            startKoin {
                androidContext(this@NavifieldApplication)
                modules(sharedCoreModule, platformModule())
            }
        }
        GlobalContext.get().get<PlaybackTelemetryObserver>().start()
        GlobalContext.get().get<ReconnectSyncFlusher>().start()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        GlobalContext.get().get<ImageLoader>()
}
