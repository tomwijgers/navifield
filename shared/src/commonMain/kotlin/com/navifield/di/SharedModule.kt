package com.navifield.di

import com.navifield.data.dispatchers.DefaultAppDispatchers
import com.navifield.domain.dispatchers.AppDispatchers
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Core KMP Koin module providing shared domain and data bindings.
 */
val sharedCoreModule: Module =
    module {
        single<AppDispatchers> { DefaultAppDispatchers() }
    }

/**
 * Platform-specific Koin module binding database and platform services.
 */
expect fun platformModule(): Module
