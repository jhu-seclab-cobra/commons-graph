package edu.jhu.cobra.commons.graph.datalog

import java.nio.file.Path
import kotlin.io.path.readLines

internal data class Case(val edges: Int, val shape: Shape, val query: Query, val start: Int)

internal data class Baseline(
    val median: Double,
    val peak: Long,
    val rows: Int,
    val hash: Int,
)

// Read the Formulog 0.8.0 measurements without putting an engine on the library classpath.
internal fun readBaseline(directory: Path): Map<Case, Baseline> {
    val lines = directory.resolve("measurements.csv").readLines()
    val headers = lines.first().split(",").withIndex().associate { it.value to it.index }
    val entries = HashMap<Case, MutableMap<String, Baseline>>()
    for (line in lines.drop(1)) {
        val fields = line.split(",")
        fun field(name: String): String = fields[headers.getValue(name)]
        if (field("status") != "complete" || field("n") != "30") continue
        val case = Case(
            field("edges").toInt(), Shape.valueOf(field("shape")),
            Query.valueOf(field("query")), field("start").toInt(),
        )
        entries.getOrPut(case) { HashMap() }[field("engine")] = Baseline(
            field("total_p50_ns").toDouble(), field("max_pool_bytes").toLong(),
            field("rows").toInt(), field("result_hash").toInt(),
        )
    }
    return entries.filterValues { it.keys.containsAll(listOf("KOTLIN", "FORMULOG", "ABC")) }
        .mapValues { it.value.getValue("FORMULOG") }
        .also { check(it.size == 48) { "Expected 48 complete comparisons, got ${it.size}" } }
}

// The reference CSV encodes an ungrouped answer as (vertex, -1, 0, 0).
internal fun getResultHash(rows: List<List<Any>>): Int {
    var hash = 1
    for (row in rows) {
        val vertex = row.first().hashCode()
        val fields = if (row.size == 1) {
            (vertex * 31 - 1) * 31 * 31
        } else {
            ((vertex * 31 + row[1].hashCode()) * 31 + row[2].hashCode()) * 31 + row[3].hashCode()
        }
        hash = 31 * hash + fields
    }
    return hash
}
