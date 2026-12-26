package edu.jhu.cobra.commons.graph.datalog

import java.nio.file.Path
import kotlin.io.path.useLines

// The workload has one traversed type and three other types included only in the groups.
internal const val KINDS = 4

internal enum class Shape { CHAIN, DENSE, SKEW }

internal data class InputEdge(
    val source: Int,
    val destination: Int,
    val kind: Int,
    val value: Long,
    val text: String,
)

internal class Workload(
    val shape: Shape,
    val edges: List<InputEdge>,
    private val one: Set<Int>,
    private val twenty: Set<Int>,
) {
    val vertices = edges.size / 10
    val starts = listOf(0, vertices - vertices / 10, vertices - maxOf(1, vertices / 1_000))
        .mapIndexed { i, start -> if (i > 0 && shape == Shape.CHAIN) start - 1 else start }

    fun getExcluded(query: Query): Set<Int> = when (query) {
        Query.EXCLUDE_ONE -> one
        Query.EXCLUDE_TWENTY -> twenty
        else -> emptySet()
    }

    fun toSource(): RelationSource {
        val columns = listOf("id", "src", "dst", "kind", "value").map { Column(it, ColumnType.NUMBER) }
        val rows = object : AbstractList<List<Any>>() {
            override val size: Int = edges.size

            override fun get(index: Int): List<Any> {
                val edge = edges[index]
                return listOf(
                    index.toLong(), edge.source.toLong(), edge.destination.toLong(),
                    edge.kind.toLong(), edge.value, edge.text,
                )
            }
        }
        return RelationSource.of(
            listOf(
                Relation("edge", columns + Column("text", ColumnType.SYMBOL), rows),
                numbers("kind", 0..<KINDS),
                numbers("excludedOne", one),
                numbers("excludedTwenty", twenty),
            ),
        )
    }

    companion object {
        // The generator's tab-separated columns are source, destination, type, numeric and text properties.
        fun from(directory: Path, shape: Shape, size: Int): Workload {
            val stem = directory.resolve("${shape.name}-$size")
            val edges = Path.of("$stem.tsv").useLines { lines ->
                lines.map { line ->
                    val fields = line.split('\t', limit = 5)
                    InputEdge(fields[0].toInt(), fields[1].toInt(), fields[2].toInt(), fields[3].toLong(), fields[4])
                }.toList()
            }
            check(edges.size == size)
            return Workload(shape, edges, readSet(Path.of("$stem.one")), readSet(Path.of("$stem.twenty")))
        }

        private fun readSet(path: Path): Set<Int> = path.useLines { it.map(String::toInt).toSet() }
    }
}

internal fun numbers(name: String, values: Iterable<Int>): Relation =
    Relation(name, listOf(Column("id", ColumnType.NUMBER)), values.map { listOf(it.toLong()) })
