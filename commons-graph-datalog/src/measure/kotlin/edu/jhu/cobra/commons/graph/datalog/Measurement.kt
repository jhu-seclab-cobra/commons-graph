package edu.jhu.cobra.commons.graph.datalog

import java.lang.management.ManagementFactory
import java.lang.management.MemoryType
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import kotlin.random.Random

// The reference uses three JVMs with five warmups and ten timed repetitions per JVM.
private const val FORKS = 3
private const val WARMUPS = 5
private const val REPETITIONS = 10

internal data class Trial(val id: String, val request: Request, val source: RelationSource)
internal data class Summary(val median: Double, val peak: Long, val rows: Int, val hash: Int)

internal fun main(args: Array<String>) {
    val directory = System.getenv("PROBE_DIR")?.let { Path.of(it) }
    when (args.first()) {
        "verify" -> verify(directory)
        "measure" -> measure(requireNotNull(directory) { "PROBE_DIR must contain the reference data and CSV" })
        "sample" -> sample(requireNotNull(directory), args)
        else -> error("Expected verify, measure or sample")
    }
}

private fun measure(directory: Path) {
    val reference = readBaseline(directory)
    val failures = mutableListOf<Case>()
    for ((workload, group) in reference.keys.groupBy { it.edges to it.shape }) {
        val results = collect(workload.first, workload.second, "queries")
        for (case in group) {
            val result = results.getValue("${case.query}-${case.start}")
            val baseline = reference.getValue(case)
            println("case=$case measured=$result baseline=$baseline")
            check(result.rows == baseline.rows && result.hash == baseline.hash) { "Input or answer differs for $case" }
            if (result.median >= baseline.median || case.edges == 1_000_000 && result.peak >= baseline.peak) {
                failures.add(case)
            }
        }
    }
    check(failures.isEmpty()) { "Cost check failed for $failures" }
    checkGrowth(collect(100_000, Shape.CHAIN, "growth"))
}

private fun collect(size: Int, shape: Shape, mode: String): Map<String, Summary> {
    val children = ArrayList<Process>(FORKS)
    try {
        val output = List(FORKS) { fork ->
            val child = launch(size, shape, mode, fork)
            children.add(child)
            CompletableFuture.supplyAsync {
                child.inputStream.bufferedReader(Charsets.UTF_8).use { it.readLines() }
            }
        }
        val lines = output.flatMap { it.get() }
        for (child in children) check(child.waitFor() == 0) { "Measurement process failed" }
        for (line in lines) println("edges=$size shape=$shape sample=$line")
        return lines.map { it.split(',') }.groupBy { it.first() }.mapValues { summarize(it.value) }
    } finally {
        for (child in children) if (child.isAlive) child.destroy()
    }
}

private fun launch(size: Int, shape: Shape, mode: String, fork: Int): Process =
    ProcessBuilder(
        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
        "-Xmx8g", "-XX:+UseG1GC", "-XX:ActiveProcessorCount=2", "-Dparallelism=1", "-Dsequential=true",
        "-DsmtStrategy=perThreadNaive", "-Dfile.encoding=UTF-8",
        "-Duser.country", "-Duser.language=en", "-Duser.variant",
        "-cp", System.getProperty("java.class.path"), "edu.jhu.cobra.commons.graph.datalog.MeasurementKt",
        "sample", size.toString(), shape.name, mode, fork.toString(),
    ).redirectError(ProcessBuilder.Redirect.INHERIT).start()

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

private fun sample(directory: Path, args: Array<String>) {
    val workload = Workload.from(directory, Shape.valueOf(args[2]), args[1].toInt())
    val trials = if (args[3] == "growth") growthTrials(workload) else queries(workload)
    val random = Random(122623 + args[4].toInt())
    val pools = ManagementFactory.getMemoryPoolMXBeans().filter { it.type == MemoryType.HEAP }
    repeat(WARMUPS + REPETITIONS) { round ->
        for (trial in trials.shuffled(random)) {
            for (pool in pools) pool.resetPeakUsage()
            val start = System.nanoTime()
            val rows = trial.request.evaluate(trial.source)
            val elapsed = System.nanoTime() - start
            val peak = pools.sumOf { it.peakUsage.used }
            val hash = getResultHash(rows)
            if (round >= WARMUPS) println("${trial.id},$elapsed,$peak,${rows.size},$hash,${args[4]},$round")
        }
    }
}

private fun queries(input: Workload): List<Trial> {
    val source = input.toSource()
    return input.starts.flatMap { start ->
        Query.entries.map { query -> Trial("$query-$start", query.getRequest(start), source) }
    }
}
