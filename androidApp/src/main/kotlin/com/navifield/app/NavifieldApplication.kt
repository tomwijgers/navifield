package com.navifield.app

import android.app.Application
import com.navifield.di.platformModule
import com.navifield.di.sharedCoreModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin

/**
 * Application entry point initializing Koin dependency injection.
 */
class NavifieldApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (GlobalContext.getOrNull() == null) {
            startKoin {
                androidContext(this@NavifieldApplication)
                modules(sharedCoreModule, platformModule())
            }
        }
    }
}
