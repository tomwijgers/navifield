package com.navifield.di

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.navifield.data.local.NavifieldDatabase
import com.navifield.data.local.dao.SchemaMetaDao
import com.navifield.domain.dispatchers.AppDispatchers
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KoinGraphTest {
    private var resolvedDatabase: NavifieldDatabase? = null

    @Before
    fun setUp() {
        if (GlobalContext.getOrNull() != null) {
            stopKoin()
        }
    }

    @After
    fun tearDown() {
        resolvedDatabase?.close()
        resolvedDatabase = null
        stopKoin()
    }

    @Test
    fun sharedCoreModuleAndPlatformModuleResolveCoreBindings() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val koinApp =
            startKoin {
                androidContext(context)
                modules(sharedCoreModule, platformModule())
            }
        val koin = koinApp.koin

        val dispatchers = koin.get<AppDispatchers>()
        val database = koin.get<NavifieldDatabase>().also { resolvedDatabase = it }
        val dao = koin.get<SchemaMetaDao>()

        assertNotNull(dispatchers.io)
        assertNotNull(dispatchers.default)
        assertNotNull(dispatchers.main)
        assertNotNull(database)
        assertNotNull(dao)
    }
}
