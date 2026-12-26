package edu.jhu.cobra.commons.graph.datalog

import java.nio.file.Path
import kotlin.random.Random

internal fun verify(directory: Path?) {
    for (size in listOf(1_000, 100_000)) {
        for (shape in Shape.entries) {
            val input = if (directory == null) generate(shape, size) else Workload.from(directory, shape, size)
            compare(input)
        }
    }
}

private fun compare(input: Workload) {
    val reference = Reference(input)
    val source = input.toSource()
    for (start in input.starts) {
        for (query in Query.entries) {
            val expected = reference.getRows(query, start)
            val actual = query.getRequest(start).evaluate(source)
            check(actual == expected) {
                val index = (0..<maxOf(expected.size, actual.size)).first {
                    expected.getOrNull(it) != actual.getOrNull(it)
                }
                val mismatch = "expected=${expected.getOrNull(index)} actual=${actual.getOrNull(index)}"
                "shape=${input.shape} edges=${input.edges.size} start=$start query=$query row=$index $mismatch"
            }
            val case = Case(input.edges.size, input.shape, query, start)
            println("verified case=$case rows=${actual.size}")
        }
    }
}

// Standalone correctness inputs. Timing comparisons always use the exported baseline data.
private fun generate(shape: Shape, size: Int): Workload {
    val random = Random(122623)
    val vertices = size / 10
    val edges = ArrayList<InputEdge>(size)
    fun connect(source: Int, target: Int, kind: Int) {
        edges.add(InputEdge(source, target, kind, random.nextLong(-100, 101), "v$target"))
    }
    for (i in 0..<vertices) {
        if (i + 1 < vertices) connect(i, i + 1, kind = 0)
        if (shape == Shape.DENSE) {
            val first = (i / 8) * 8
            for (j in first..<minOf(first + 8, vertices)) if (j != i && j != i + 1) connect(i, j, kind = 0)
        }
        if (shape == Shape.SKEW) connect((i / 100) * 100, i, kind = 0)
    }
    repeat(size - edges.size) {
        val source = if (shape == Shape.SKEW && it % 2 == 0) 0 else random.nextInt(vertices)
        connect(source, random.nextInt(vertices), random.nextInt(1, KINDS))
    }
    val order = (0..<vertices).shuffled(random)
    return Workload(shape, edges, order.take(vertices / 100).toSet(), order.take(vertices / 5).toSet())
}
