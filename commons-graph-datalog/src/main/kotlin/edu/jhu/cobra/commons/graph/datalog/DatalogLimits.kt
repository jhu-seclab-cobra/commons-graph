package edu.jhu.cobra.commons.graph.datalog

import java.util.concurrent.TimeUnit

/**
 * Cooperative evaluation bounds. Both must be positive.
 *
 * @property maxDerivedTuples Maximum distinct derived tuples including facts, from 1 through 536,870,912.
 * @property maxSeconds Maximum elapsed seconds from call entry through output sorting.
 * @throws IllegalArgumentException if either bound is below one or the tuple count exceeds storage capacity.
 */
public data class DatalogLimits(
    public val maxDerivedTuples: Long = 1_000_000,
    public val maxSeconds: Int = 60,
) {
    init {
        require(maxDerivedTuples in 1..MAX_DERIVED_TUPLES) { "Expected 1 to $MAX_DERIVED_TUPLES derived tuples" }
        require(maxSeconds > 0) { "Datalog time limit must be positive" }
    }
}

/**
 * A program error with [message] at one-based [line], or no line for an unknown output-only name.
 */
public class DatalogProgramException(message: String, public val line: Int?) : IllegalArgumentException(message)

/**
 * Evaluation stopped without returning tuples.
 *
 * @property limit The exceeded bound, `maxDerivedTuples` or `maxSeconds`.
 * @property derivedTuples Number of distinct derived tuples admitted before stopping.
 * @property elapsedSeconds Whole seconds elapsed since entry.
 */
public class DatalogLimitExceededException(
    public val limit: String,
    public val derivedTuples: Long,
    public val elapsedSeconds: Long,
) : RuntimeException("Datalog evaluation passed $limit after $derivedTuples derived tuples and $elapsedSeconds seconds")

// The cooperative check must run at least once per 1,024 join or index steps.
private const val CHECK_INTERVAL = 1_024

internal class Budget(private val limits: DatalogLimits, private val clock: () -> Long = System::nanoTime) {
    private val start = clock()
    private var remaining = CHECK_INTERVAL
    var derived = 0L
        private set

    fun step() {
        if (--remaining == 0) {
            remaining = CHECK_INTERVAL
            checkTime()
        }
    }

    fun admit() {
        if (derived == limits.maxDerivedTuples) fail("maxDerivedTuples")
        derived++
    }

    fun checkTime() {
        if (elapsedSeconds() >= limits.maxSeconds) fail("maxSeconds")
        if (Thread.interrupted()) throw InterruptedException()
    }

    private fun fail(limit: String): Nothing = throw DatalogLimitExceededException(limit, derived, elapsedSeconds())

    private fun elapsedSeconds(): Long = TimeUnit.NANOSECONDS.toSeconds(clock() - start)
}
