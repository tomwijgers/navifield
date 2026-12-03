package com.navifield.testing

import java.io.File

actual fun loadFixture(name: String): String {
    val stream = object {}.javaClass.classLoader?.getResourceAsStream("fixtures/$name")
    if (stream != null) {
        return stream.bufferedReader().use { it.readText() }
    }
    val candidates =
        listOf(
            File("src/commonTest/resources/fixtures/$name"),
            File("shared/src/commonTest/resources/fixtures/$name"),
        )
    return candidates.firstOrNull { it.isFile }?.readText()
        ?: error("Missing test fixture: fixtures/$name")
}
