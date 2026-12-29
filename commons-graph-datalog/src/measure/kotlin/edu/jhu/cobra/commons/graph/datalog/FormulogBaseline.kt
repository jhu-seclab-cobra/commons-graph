package edu.jhu.cobra.commons.graph.datalog

import java.nio.file.Path
import kotlin.io.path.readLines

internal data class Case(val edges: Int, val shape: Shape, val query: Kind, val start: Int)

internal data class Baseline(
    val tupleCount: Int,
    val hash: Int,
)

// Use the same combinations for which every engine completed all three forks.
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
            Kind.valueOf(field("query")), field("start").toInt(),
        )
        entries.getOrPut(case) { HashMap() }[field("engine")] = Baseline(
            field("tuples").toInt(), field("result_hash").toInt(),
        )
    }
    return entries.filterValues { it.keys.containsAll(listOf("KOTLIN", "FORMULOG", "ABC")) }
        .mapValues { it.value.getValue("FORMULOG") }
        .also { check(it.size == 48) { "Expected 48 complete comparisons, got ${it.size}" } }
}

// The reference CSV encodes an ungrouped answer as (vertex, -1, 0, 0).
internal fun getResultHash(tuples: List<List<Any>>): Int {
    var hash = 1
    for (tuple in tuples) {
        val vertex = tuple.first().hashCode()
        val fields = if (tuple.size == 1) {
            (vertex * 31 - 1) * 31 * 31
        } else {
            ((vertex * 31 + tuple[1].hashCode()) * 31 + tuple[2].hashCode()) * 31 + tuple[3].hashCode()
        }
        hash = 31 * hash + fields
    }
    return hash
}
