package com.navifield.architecture

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DomainLayerIsolationTest {
    private val forbiddenPrefixes = listOf(
        "android.",
        "androidx.",
        "io.ktor.",
        "ktor.",
        "coil3.",
        "org.koin.",
        "org.jetbrains.compose.",
        "org.jetbrains.androidx.",
        "com.navifield.data.",
        "com.navifield.ui.",
        "java.",
        "javax.",
    )

    private val inlineForbiddenRegex =
        Regex(
            "(?<![A-Za-z0-9_.])(?:android|androidx|io\\.ktor|ktor|coil3|org\\.koin|org\\.jetbrains\\.compose|org\\.jetbrains\\.androidx|java|javax|com\\.navifield\\.data|com\\.navifield\\.ui)\\.[A-Za-z0-9_]+",
        )

    @Test
    fun commonMainDomainContainsZeroFrameworkImports() {
        val domainDir = locateDomainDirectory()
        assertTrue("Expected domain directory to exist at ${domainDir.absolutePath}", domainDir.isDirectory)

        val kotlinFiles = domainDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected at least one Kotlin source file in ${domainDir.absolutePath}", kotlinFiles.isNotEmpty())

        val violations = mutableListOf<String>()
        for (file in kotlinFiles) {
            file.readLines().forEachIndexed { index, rawLine ->
                val line = rawLine.trim()
                if (line.startsWith("import ") || line.startsWith("import\t")) {
                    val target = line.removePrefix("import").trim()
                    if (forbiddenPrefixes.any { target.startsWith(it) }) {
                        violations += "${file.name}:${index + 1} -> $line"
                    }
                } else if (!line.startsWith("//") && !line.startsWith("*") && !line.startsWith("/*") && !line.startsWith("package ")) {
                    val match = inlineForbiddenRegex.find(line)
                    if (match != null) {
                        violations += "${file.name}:${index + 1} (inline reference '${match.value}') -> $line"
                    }
                }
            }
        }

        assertTrue(
            "Forbidden framework imports found in commonMain/domain:\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    private fun locateDomainDirectory(): File {
        val candidates = listOf(
            File("src/commonMain/kotlin/com/navifield/domain"),
            File("shared/src/commonMain/kotlin/com/navifield/domain"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate commonMain/domain from ${File(".").absolutePath}")
    }
}
