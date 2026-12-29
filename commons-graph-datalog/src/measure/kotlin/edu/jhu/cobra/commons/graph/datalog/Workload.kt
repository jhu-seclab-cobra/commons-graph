package edu.jhu.cobra.commons.graph.datalog

import java.util.Random

// The seed and four kinds are fixed across engines and forks.
internal const val SEED = 122623L
internal const val KINDS = 4

internal enum class Shape { CHAIN, DENSE, SKEW }

internal enum class Kind(val excludedPercent: Int = 0) {
    REACH, EXCLUDE_ONE(1), EXCLUDE_TWENTY(20), GROUP,
}

internal data class Query(val kind: Kind, val start: Int)

internal class Workload(val size: Int, val shape: Shape) {
    val nodes = size / 10
    val sources = IntArray(size)
    val targets = IntArray(size)
    val kinds = ByteArray(size)
    val numbers = IntArray(size)
    val strings = Array(size) { "" }
    val starts = intArrayOf(0, nodes - nodes / 10, nodes - maxOf(1, nodes / 1_000))
    val exclusionOrder = IntArray(nodes) { it }

    fun queries(): List<Query> = starts.flatMap { start -> Kind.entries.map { Query(it, start) } }

    fun exclusions(query: Query): BooleanArray {
        val excluded = BooleanArray(nodes)
        for (i in 0..<nodes * query.kind.excludedPercent / 100) excluded[exclusionOrder[i]] = true
        return excluded
    }
}

internal fun generateGraph(size: Int, shape: Shape): Workload {
    val graph = Workload(size, shape)
    val random = Random(SEED)
    val labels = arrayOf("red", "a\tb", "雪\n\"\\", "", "a\u0000b")
    for (i in 0..<size) {
        graph.numbers[i] = random.nextInt(101) - 50
        graph.strings[i] = labels[random.nextInt(labels.size)]
    }
    for (i in graph.nodes - 1 downTo 1) {
        val other = random.nextInt(i + 1)
        graph.exclusionOrder[i] = graph.exclusionOrder[other]
        graph.exclusionOrder[other] = i
    }
    val used = graph.connect()
    for (i in used..<size) {
        val hub = shape == Shape.SKEW && random.nextBoolean()
        graph.sources[i] = if (hub) graph.starts[random.nextInt(graph.starts.size)] else random.nextInt(graph.nodes)
        graph.targets[i] = random.nextInt(graph.nodes)
        graph.kinds[i] = (1 + random.nextInt(KINDS - 1)).toByte()
    }
    return graph
}

// Successive segments have one-way links so the same graph admits all three reach shares.
private fun Workload.connect(): Int {
    for (i in 0..<nodes - 1) {
        sources[i] = i
        targets[i] = i + 1
    }
    if (shape == Shape.CHAIN) {
        for (i in 1..<starts.size) starts[i]--
        return nodes - 1
    }
    var nextEdge = nodes - 1
    for ((index, start) in starts.withIndex()) {
        val end = starts.getOrElse(index + 1) { nodes }
        nextEdge = connectSegment(start, end, nextEdge)
    }
    return nextEdge
}

private fun Workload.connectSegment(start: Int, end: Int, offset: Int): Int {
    var nextEdge = offset
    for (node in start..<end) {
        if (shape == Shape.SKEW) {
            sources[nextEdge] = start
            targets[nextEdge++] = node
            continue
        }
        // Eight-vertex cliques leave room for all other kinds even at the smallest size.
        val first = node - (node - start) % 8
        for (target in first..<minOf(first + 8, end)) {
            if (target == node + 1) continue
            sources[nextEdge] = node
            targets[nextEdge++] = target
        }
    }
    return nextEdge
}

// Supply the same column values to the text evaluator. Edge IDs keep parallel edges distinct.
internal fun Workload.toSource(): RelationSource {
    val columns = listOf("id", "src", "dst", "kind", "value").map { Column(it, ColumnType.NUMBER) }
    val tuples = object : AbstractList<List<Any>>() {
        override val size: Int = sources.size

        override fun get(index: Int): List<Any> = listOf(
            index.toLong(), sources[index].toLong(), targets[index].toLong(),
            kinds[index].toLong(), numbers[index].toLong(), strings[index],
        )
    }
    return RelationSource.of(
        listOf(
            Relation("edge", columns + Column("text", ColumnType.SYMBOL), tuples),
            numbers("kind", 0..<KINDS),
            numbers("excludedOne", exclusionOrder.take(nodes * Kind.EXCLUDE_ONE.excludedPercent / 100)),
            numbers("excludedTwenty", exclusionOrder.take(nodes * Kind.EXCLUDE_TWENTY.excludedPercent / 100)),
        ),
    )
}

internal fun numbers(name: String, values: Iterable<Int>): Relation =
    Relation(name, listOf(Column("id", ColumnType.NUMBER)), values.map { listOf(it.toLong()) })
