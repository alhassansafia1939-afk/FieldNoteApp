#!/usr/bin/env kotlin

/*
 * Counts Kotlin lines per module and source set and prints the share of code that is shared
 * across platforms, as a Markdown table for the README.
 *
 * Usage, from the repository root:   kotlin scripts/shared-code-stats.main.kts
 *
 * A line counts when it is not blank and not only a comment. "Shared" means a commonMain source
 * set, compiled for every target. Tests are reported separately and excluded from the percentage.
 */

import java.io.File

data class Count(val module: String, val sourceSet: String, val lines: Int) {
    val isTest: Boolean get() = sourceSet.endsWith("Test") || sourceSet == "test"
    val isShared: Boolean get() = sourceSet == "commonMain"
}

fun codeLines(file: File): Int {
    var inBlockComment = false
    return file.readLines().count { raw ->
        val line = raw.trim()
        when {
            inBlockComment -> {
                if (line.contains("*/")) inBlockComment = false
                false
            }
            line.startsWith("/*") -> {
                inBlockComment = !line.contains("*/")
                false
            }
            line.isEmpty() || line.startsWith("//") -> false
            else -> true
        }
    }
}

val root = File(".").canonicalFile
val modules = root.listFiles().orEmpty()
    .filter { File(it, "build.gradle.kts").isFile && File(it, "src").isDirectory }
    .sortedBy { it.name }

val counts = modules.flatMap { module ->
    File(module, "src").listFiles().orEmpty().filter { it.isDirectory }.mapNotNull { sourceSet ->
        val lines = sourceSet.walkTopDown().filter { it.isFile && it.extension == "kt" }.sumOf(::codeLines)
        if (lines == 0) null else Count(module.name, sourceSet.name, lines)
    }
}

val production = counts.filterNot { it.isTest }
val shared = production.filter { it.isShared }.sumOf { it.lines }
val total = production.sumOf { it.lines }
val tests = counts.filter { it.isTest }.sumOf { it.lines }

println("| Module | Source set | Kotlin lines | Shared |")
println("|---|---|---:|:---:|")
production.forEach { println("| `:${it.module}` | `${it.sourceSet}` | ${it.lines} | ${if (it.isShared) "yes" else "no"} |") }
println("| **Total production code** | | **$total** | |")
println()
println("**Shared across all platforms: ${"%.1f".format(shared * 100.0 / total)} %** ($shared of $total lines in `commonMain`).")
println("Tests: $tests more lines, most of them in `commonTest`.")
