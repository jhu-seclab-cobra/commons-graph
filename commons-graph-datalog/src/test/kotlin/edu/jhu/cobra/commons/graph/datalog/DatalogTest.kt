package edu.jhu.cobra.commons.graph.datalog

internal abstract class DatalogTest {
    protected val empty = RelationSource.of(emptyList())

    protected fun program(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("$name.dl")).bufferedReader(Charsets.UTF_8).use { it.readText() }

    protected fun evaluateTuples(text: String, source: RelationSource = empty): List<List<Any>> =
        evaluateDatalog(text, listOf("result"), source).single().tuples

    protected fun allocatedBytes(operation: () -> Unit): Long {
        val counters = java.lang.management.ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val before = counters.currentThreadAllocatedBytes
        operation()
        return counters.currentThreadAllocatedBytes - before
    }
}
