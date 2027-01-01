package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.strVal
import java.nio.file.Path
import java.util.concurrent.FutureTask
import kotlin.test.Ignore
import kotlin.test.Test
import kotlin.test.assertEquals

/** Each storage call that ends in a stack overflow must leave the lock free for another thread. */
internal class LockReleaseOverflowTest {
    @Test
    @Ignore("A stack overflow inside the unlock of a storage read outside a section keeps its read hold")
    fun `a read that exhausts the stack lets another thread write`() {
        checkOverflow(NativeConcurStorageImpl()) { storage -> readUntilOverflow(storage) }
    }

    @Test
    @Ignore("A stack overflow inside the unlock of a storage write outside a section keeps its write hold")
    fun `a write that exhausts the stack lets another thread write`() {
        checkOverflow(NativeConcurStorageImpl()) { storage -> writeUntilOverflow(storage) }
    }

    @Test
    @Ignore("The exit of a critical section releases write holds only, not a read hold a nested call left")
    fun `a section whose reads exhaust the stack lets another thread write`() {
        checkOverflow(NativeConcurStorageImpl()) { storage ->
            storage.criticalSection { readUntilOverflow(storage) }
        }
    }

    @Test
    fun `a node content read of a view that exhausts the stack lets another thread write`() {
        checkInNewProcess("node")
    }

    @Test
    fun `an edge content read of a view that exhausts the stack lets another thread write`() {
        checkInNewProcess("edge")
    }

    @Test
    fun `a node row read of a view that exhausts the stack lets another thread write`() {
        checkInNewProcess("row")
    }

    @Test
    fun `a relation read of a view that exhausts the stack lets another thread write`() {
        checkInNewProcess("relation")
    }

    /**
     * Runs [OverflowingViewRead] in its own process. Whether a read or the unlock after it needs more stack depends on
     * the methods compiled so far, which the tests that ran before in this process would decide.
     */
    private fun checkInNewProcess(read: String) {
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        val path = System.getProperty("java.class.path")
        val process = ProcessBuilder(java, "-cp", path, OverflowingViewRead::class.java.name, read)
            .redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        assertEquals(0, process.waitFor(), output)
    }

    /** Repeats [operation] below different stack depths, since only some depths overflow inside the unlock. */
    fun <S : IStorage> checkOverflow(storage: S, operation: (S) -> Unit) {
        val lock = checkNotNull(storage.criticalSectionLock)
        val trial = FutureTask {
            repeat(DEPTHS) { depth ->
                try {
                    callBelow(depth, storage, operation)
                    error("Expected stack exhaustion")
                } catch (_: StackOverflowError) {
                    if (!lock.tryLock()) return@FutureTask "read hold at depth $depth"
                    lock.unlock()
                    if (lock.holdsOfCurrentThread() != 0) return@FutureTask "write hold at depth $depth"
                }
            }
            "released"
        }
        Thread(null, trial, "storage-overflow", STACK_BYTES).start()
        val result = trial.get()
        val entered = lock.tryLock()
        if (entered) lock.unlock()
        assertEquals("released" to true, result to entered)
    }

    private fun <S : IStorage> callBelow(depth: Int, storage: S, operation: (S) -> Unit) {
        if (depth == 0) operation(storage) else callBelow(depth - 1, storage, operation)
    }

    private fun readUntilOverflow(storage: IStorage) {
        storage.containsNode(0)
        readUntilOverflow(storage)
    }

    private fun writeUntilOverflow(storage: IStorage) {
        storage.setMeta("key", StrVal("value"))
        writeUntilOverflow(storage)
    }

    private companion object {
        const val DEPTHS = 256
        const val STACK_BYTES = 256L * 1024
    }
}

/**
 * Repeats one read of a buffered entity until the stack overflows. Each read finds its result without a deep call, so
 * the overflow can land inside the unlock.
 */
internal object OverflowingViewRead {
    private const val ROUNDS = 6

    /**
     * Runs the read the only entry of [arguments] names: `node` a property of the node, `edge` the frozen layer of the
     * edge, `row` the whole node row, `relation` the edges that leave the node.
     */
    @JvmStatic
    fun main(arguments: Array<String>) {
        val view = InterpretationStorage(createGraphStorage(), ::graphWriteMerge)
        view.openBuffer()
        val node = view.addNode(mapOf("name" to "buffered".strVal))
        val edge = view.addEdge(node, node, "loop", mapOf("name" to "buffered".strVal))
        val test = LockReleaseOverflowTest()
        repeat(ROUNDS) {
            when (val read = arguments.single()) {
                "node" -> test.checkOverflow(view) { nodeContentUntilOverflow(it, node) }
                "edge" -> test.checkOverflow(view) { edgeContentUntilOverflow(it, edge) }
                "row" -> test.checkOverflow(view) { nodeRowUntilOverflow(it, node) }
                "relation" -> test.checkOverflow(view) { outgoingEdgesUntilOverflow(it, node) }
                else -> error("Unknown read $read")
            }
        }
    }

    private fun nodeContentUntilOverflow(view: InterpretationStorage, node: Int) {
        view.getNodeContent(node, "name")
        nodeContentUntilOverflow(view, node)
    }

    private fun edgeContentUntilOverflow(view: InterpretationStorage, edge: Int) {
        view.getEdgeContent(edge, "name", StorageLayer.FROZEN)
        edgeContentUntilOverflow(view, edge)
    }

    private fun nodeRowUntilOverflow(view: InterpretationStorage, node: Int) {
        view.getNodeContents(node)
        nodeRowUntilOverflow(view, node)
    }

    private fun outgoingEdgesUntilOverflow(view: InterpretationStorage, node: Int) {
        view.getOutgoingEdges(node)
        outgoingEdgesUntilOverflow(view, node)
    }
}
