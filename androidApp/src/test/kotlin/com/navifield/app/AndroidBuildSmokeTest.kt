package com.navifield.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AndroidBuildSmokeTest {
    @Test
    fun buildConfigMatchesCanonicalApplicationId() {
        assertEquals("com.navifield.app", BuildConfig.APPLICATION_ID)
    }
}
