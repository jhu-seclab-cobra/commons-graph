package edu.jhu.cobra.commons.graph.storage

import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import org.slf4j.LoggerFactory

internal class PointReadPerformanceTest {
    private val memory = ManagementFactory.getThreadMXBean() as ThreadMXBean
    private val logger = LoggerFactory.getLogger(javaClass)

    @Test
    fun `measure frozen point reads at each row width`() {
        logger.info("java={} heap={}", System.getProperty("java.runtime.version"), Runtime.getRuntime().maxMemory())
        for (width in listOf(0, 1, 3, 6)) {
            StorageAccess(LayeredStorageImpl(StorageSchema(emptyList()))).use { access ->
                val view = InterpretationStorage(access, ::graphWriteMerge)
                val graph = PointReadGraph(view, size = 200_000, width = width)
                access.freeze()
                with(graph) {
                    measure("nodeType", width, nodes) { type.get(it).ordinal }
                    measure("nodeProperty", width, nodes) { it[key]?.hashCode() ?: 0 }
                    measure("edgeType", width, edges) { type.get(it).ordinal }
                    measure("edgeProperty", width, edges) { it[key]?.hashCode() ?: 0 }
                }
            }
        }
    }

    private inline fun <T> measure(kind: String, width: Int, items: Array<T>, read: (T) -> Int) {
        val times = ArrayList<Double>()
        val sizes = ArrayList<Double>()
        val expected = read(items.first()).toLong() * items.size
        repeat(12) { round ->
            var sum = 0L
            val before = memory.currentThreadAllocatedBytes
            val start = System.nanoTime()
            for (item in items) sum += read(item)
            val duration = System.nanoTime() - start
            val bytes = memory.currentThreadAllocatedBytes - before
            assertEquals(expected, sum)
            // Five complete scans let the JVM compile each call site before the seven measured scans.
            if (round >= 5) {
                times.add(duration.toDouble() / items.size)
                sizes.add(bytes.toDouble() / items.size)
            }
        }
        logger.info("point={} width={} ns={} bytes={}", kind, width, times, sizes)
    }
}
