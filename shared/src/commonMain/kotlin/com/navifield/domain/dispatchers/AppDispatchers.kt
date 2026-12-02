package com.navifield.domain.dispatchers

import kotlinx.coroutines.CoroutineDispatcher

/**
 * Injectable coroutine dispatcher bundle enabling deterministic unit testing.
 */
interface AppDispatchers {
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
    val main: CoroutineDispatcher
}
