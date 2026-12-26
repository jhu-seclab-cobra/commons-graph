package edu.jhu.cobra.commons.graph.datalog

import java.lang.management.ManagementFactory
import java.lang.management.MemoryType
import java.nio.file.Path
import java.util.Collections
import java.util.Random
import kotlin.io.path.createDirectories
import kotlin.io.path.createFile
import kotlin.io.path.readLines

// Each fork discards the first five passes over the shuffled queries.
private const val FORKS = 3
private const val WARMUPS = 5
private const val REPETITIONS = 10

internal data class Trial(val id: String, val run: () -> Sample)
internal data class Sample(val elapsed: Long, val rows: Int, val hash: Int)
internal data class Summary(val median: Double, val peak: Long, val rows: Int, val hash: Int)

internal fun main(args: Array<String>) {
    when (args.first()) {
        "verify" -> verify()
        "group" -> {
            val directory = Path.of(args[1]).createDirectories()
            val current = collect(directory, 1_000_000, Shape.CHAIN, "group").getValue("GROUP-0")
            val comparison = collect(directory, 1_000_000, Shape.CHAIN, "group-formulog").getValue("GROUP-0")
            check(current.rows == comparison.rows && current.hash == comparison.hash)
            println("group=$current formulog=$comparison ratio=${current.median / comparison.median}")
        }
        "measure" -> {
            val directory = requireNotNull(System.getenv("PROBE_DIR")) { "PROBE_DIR must contain measurements.csv" }
            measure(readBaseline(Path.of(directory)), Path.of(args[1]).createDirectories())
        }
        "sample" -> sample(generateGraph(args[1].toInt(), Shape.valueOf(args[2])), args[3], args[4].toInt())
        else -> error("Expected verify, measure or sample")
    }
}

private fun measure(reference: Map<Case, Baseline>, directory: Path) {
    val results = linkedMapOf<Case, Pair<Summary, Baseline>>()
    val workloads = reference.keys.groupBy { it.edges to it.shape }
    for ((workload, group) in workloads.toSortedMap(compareBy({ it.first }, { it.second }))) {
        val (size, shape) = workload
        val current = collect(directory, size, shape, "datalog")
        val comparison = if (shape == Shape.CHAIN) collect(directory, size, shape, "formulog") else emptyMap()
        for (case in group) {
            val key = "${case.query}-${case.start}"
            val actual = current.getValue(key)
            val previous = reference.getValue(case)
            val baseline = comparison[key]?.let { Baseline(it.median, it.peak, it.rows, it.hash) } ?: previous
            check(actual.rows == previous.rows && actual.hash == previous.hash) { "Wrong Datalog result for $case" }
            check(baseline.rows == previous.rows && baseline.hash == previous.hash) { "Wrong Formulog result for $case" }
            results[case] = actual to baseline
        }
    }
    val growth = collect(directory, 100_000, Shape.CHAIN, "growth")
    val failures = results.filter { (case, pair) ->
        val (result, baseline) = pair
        println("case=$case measured=$result baseline=$baseline")
        result.median >= baseline.median || case.edges == 1_000_000 && result.peak >= baseline.peak
    }
    val growthPassed = checkGrowth(growth)
    check(failures.isEmpty() && growthPassed) { "Cost check failed for ${failures.size} cases, growth=$growthPassed" }
}

private fun collect(directory: Path, size: Int, shape: Shape, mode: String): Map<String, Summary> {
    val children = mutableMapOf<Path, Process>()
    try {
        for (fork in 1..FORKS) {
            val file = directory.resolve("$mode-$size-$shape-$fork.csv").createFile()
            children[file] = launch(size, shape, mode, fork).redirectOutput(file.toFile()).start()
        }
        val lines = children.flatMap { (file, child) ->
            val status = child.waitFor()
            println("file=$file exit=$status")
            check(status == 0) { "Measurement process failed for $file" }
            file.readLines().filterNot { it.startsWith("#") }.map { it.split(',') }
                .filter { it.last().toInt() > WARMUPS }
        }
        return lines.groupBy { it.first() }.mapValues { summarize(it.value) }
    } finally {
        for (child in children.values) if (child.isAlive) child.destroy()
    }
}

private fun launch(size: Int, shape: Shape, mode: String, fork: Int): ProcessBuilder =
    ProcessBuilder(
        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
        "-Xmx8g", "-XX:+UseG1GC", "-XX:ActiveProcessorCount=2", "-Dparallelism=1", "-Dsequential=true",
        "-DsmtStrategy=perThreadNaive", "-Dfile.encoding=UTF-8",
        "-Duser.country", "-Duser.language=en", "-Duser.variant",
        "-cp", System.getProperty("java.class.path"), "edu.jhu.cobra.commons.graph.datalog.MeasurementKt",
        "sample", size.toString(), shape.name, mode, fork.toString(),
    ).redirectError(ProcessBuilder.Redirect.INHERIT)

private fun summarize(samples: List<List<String>>): Summary {
    check(samples.size == FORKS * REPETITIONS) { "Incomplete samples" }
    val times = samples.map { it[1].toLong() }.sorted()
    val middle = times.size / 2
    return Summary(
        (times[middle - 1] + times[middle]) / 2.0,
        samples.maxOf { it[2].toLong() },
        samples.map { it[3].toInt() }.distinct().single(),
        samples.map { it[4].toInt() }.distinct().single(),
    )
}

private fun sample(graph: Workload, mode: String, fork: Int) {
    val vm = ManagementFactory.getRuntimeMXBean()
    println("# pid=${vm.pid} flags=${vm.inputArguments.joinToString(" ")}")
    println("# query-start,ns,peakBytes,rows,hash,fork,round")
    val trials = when (mode) {
        "growth" -> growthTrials(graph)
        "group" -> listOf(datalogTrial("GROUP-0", Query(Kind.GROUP, start = 0).getRequest(), graph.toSource()))
        "group-formulog", "formulog" -> graph.queries().filter {
            mode == "formulog" || it.kind == Kind.GROUP && it.start == 0
        }.map { query ->
            Trial("${query.kind}-${query.start}") { time({ evaluateFormulog(graph, query) }) { it.hashCode() } }
        }
        "datalog" -> queries(graph)
        else -> error("Unknown measurement $mode")
    }.toMutableList()
    val random = Random(SEED + fork)
    val pools = ManagementFactory.getMemoryPoolMXBeans().filter { it.type == MemoryType.HEAP }
    for (round in 1..WARMUPS + REPETITIONS) {
        Collections.shuffle(trials, random)
        for (trial in trials) {
            for (pool in pools) pool.resetPeakUsage()
            val result = trial.run()
            if (round == WARMUPS + REPETITIONS) ManagementFactory.getMemoryMXBean().gc()
            val peak = pools.sumOf { it.peakUsage.used }
            println("${trial.id},${result.elapsed},$peak,${result.rows},${result.hash},$fork,$round")
        }
    }
}

private fun queries(input: Workload): List<Trial> {
    val source = input.toSource()
    return input.queries().map { query ->
        datalogTrial("${query.kind}-${query.start}", query.getRequest(), source)
    }
}

internal fun datalogTrial(id: String, request: Request, source: RelationSource): Trial =
    Trial(id) { time({ request.evaluate(source) }, ::getResultHash) }

private inline fun <T> time(evaluate: () -> List<T>, hash: (List<T>) -> Int): Sample {
    val start = System.nanoTime()
    val rows = evaluate()
    val elapsed = System.nanoTime() - start
    return Sample(elapsed, rows.size, hash(rows))
}
