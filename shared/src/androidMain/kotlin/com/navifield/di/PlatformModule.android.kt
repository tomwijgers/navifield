package com.navifield.di

import com.navifield.data.local.NavifieldDatabase
import com.navifield.data.local.createNavifieldDatabase
import com.navifield.data.local.dao.SchemaMetaDao
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Android Koin module providing [NavifieldDatabase] and its DAOs.
 */
actual fun platformModule(): Module =
    module {
        single<NavifieldDatabase> {
            createNavifieldDatabase(
                context = androidContext(),
                appDispatchers = get(),
            )
        }
        single<SchemaMetaDao> { get<NavifieldDatabase>().schemaMetaDao() }
    }
