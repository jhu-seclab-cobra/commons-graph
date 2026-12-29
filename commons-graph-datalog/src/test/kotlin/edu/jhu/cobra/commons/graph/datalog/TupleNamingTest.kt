package edu.jhu.cobra.commons.graph.datalog

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.readLines
import kotlin.test.Test
import kotlin.test.assertEquals

internal class TupleNamingTest {
    @Test
    fun `main sources call relation members tuples`() {
        // Match a word or a camel-case component without matching Kotlin's throw.
        val forbidden = Regex("""(?<![a-zA-Z])(?i:r[o]ws?)|R[oO][wW]s?""")
        val sources = Files.walk(Path.of("src/main")).use { paths ->
            paths.filter { it.extension == "kt" }.sorted().toList()
        }
        val violations = sources.flatMap { path ->
            (listOf(path.fileName.toString()) + path.readLines()).mapIndexedNotNull { index, line ->
                if (forbidden.containsMatchIn(line)) "$path:$index" else null
            }
        }
        assertEquals(emptyList(), violations)
    }
}
