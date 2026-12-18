/*
 * Work of one operation after nested writes.
 * - `nested buffer reads grow linearly` counts root and enumeration reads, parent steps and subtree collections.
 */
package edu.jhu.cobra.commons.graph.storage

import com.sun.jdi.Bootstrap
import com.sun.jdi.ClassType
import com.sun.jdi.IntegerValue
import com.sun.jdi.ObjectReference
import com.sun.jdi.VirtualMachine
import com.sun.jdi.event.BreakpointEvent
import com.sun.jdi.event.ClassPrepareEvent
import com.sun.jdi.event.MethodExitEvent
import com.sun.jdi.event.VMDeathEvent
import com.sun.jdi.event.VMDisconnectEvent
import edu.jhu.cobra.commons.value.strVal
import java.io.File
import java.net.URLClassLoader
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val depths = listOf(0, 1, 4, 16, 64)
private val operations = listOf("hold", "discard", "publish", "retire", "ordinary", "projected")

internal class BufferTraversalTest {
    @Test
    fun `nested buffer reads grow linearly`() {
        val samples = measureTraversals()
        assertEquals(operations.size * depths.size, samples.size)
        val byOperation = operations.zip(samples.chunked(depths.size)).toMap()
        for ((operation, counts) in byOperation) {
            val passes = when (operation) {
                "ordinary", "projected" -> 0
                "retire" -> 2
                else -> 1
            }
            for ((depth, sample) in depths.zip(counts)) {
                assertEquals(List(passes) { depth + 1 }, sample.subtrees, "$operation at depth $depth")
            }
        }
        val ordinary = byOperation.getValue("ordinary").map { it.reads }
        val projected = byOperation.getValue("projected").map { it.reads }
        val published = byOperation.getValue("publish")
        assertTrue(published.all { it.roots > 0 && it.enumerations > 0 })
        assertLinear(published.map { it.reads }, "publication")
        assertLinear(ordinary, "ordinary commit")
        assertLinear(projected, "projected commit")
        val extra = projected.zip(ordinary) { withEdge, without -> withEdge.zip(without, Int::minus) }
        assertEquals(List(depths.size) { extra.first() }, extra)
    }

    private fun assertLinear(samples: List<List<Int>>, operation: String) {
        val slope = samples[1].zip(samples[0], Int::minus)
        for ((depth, sample) in depths.zip(samples)) {
            assertEquals(samples[0].zip(slope) { start, step -> start + depth * step }, sample, operation)
        }
    }
}

// The JDK debugger counts real getter calls, including calls through a parent, without changing the library.
private class Traversals {
    val subtrees = mutableListOf<Int>()
    var roots = 0
        private set
    private var rootSteps = 0
    var enumerations = 0
        private set
    private var enumerationSteps = 0
    val reads: List<Int> get() = listOf(roots, rootSteps, enumerations, enumerationSteps)

    fun record(event: MethodExitEvent) {
        val name = event.method().name().substringBefore('$')
        when (name) {
            "getRoot" -> if (event.isNested(name)) rootSteps++ else roots++
            "getEnumeration" -> if (event.isNested(name)) enumerationSteps++ else enumerations++
            "subtreeSegments" -> {
                val result = event.returnValue() as ObjectReference
                val size = (result.referenceType() as ClassType).concreteMethodByName("size", "()I")
                subtrees += (result.invokeMethod(event.thread(), size, emptyList(), 0) as IntegerValue).value()
            }
        }
    }

    private fun MethodExitEvent.isNested(name: String): Boolean =
        thread().frames().drop(1).any { it.location().method().name().substringBefore('$') == name }
}

private fun measureTraversals(): List<Traversals> {
    val connector = Bootstrap.virtualMachineManager().defaultConnector()
    val arguments = connector.defaultArguments()
    val loader = BufferWorkload::class.java.classLoader
    val path = if (loader is URLClassLoader) {
        loader.urLs.joinToString(File.pathSeparator) { File(it.toURI()).path }
    } else {
        System.getProperty("java.class.path")
    }
    arguments.getValue("options").setValue("-cp \"$path\"")
    arguments.getValue("main").setValue(BufferWorkload::class.java.name)
    val vm = connector.launch(arguments)
    val process = vm.process()
    try {
        val samples = vm.collectSamples()
        check(process.waitFor(1, TimeUnit.MINUTES)) { "The buffer workload did not exit" }
        assertEquals(0, process.exitValue(), process.errorReader().use { it.readText() })
        return samples
    } finally {
        if (process.isAlive) process.destroyForcibly()
    }
}

private fun VirtualMachine.collectSamples(): List<Traversals> {
    val requests = eventRequestManager()
    requests.createClassPrepareRequest().apply {
        addClassFilter(BufferWorkload::class.java.name)
        enable()
    }
    val exits = listOf(WriteBuffer::class.java, HoldableBuffer::class.java, BufferStack::class.java).map { type ->
        requests.createMethodExitRequest().apply { addClassFilter(type.name) }
    }
    val samples = mutableListOf<Traversals>()
    fun measure(method: String) {
        if (method == "perform") samples += Traversals()
        exits.forEach { it.setEnabled(method == "perform") }
    }
    while (true) {
        val events = checkNotNull(eventQueue().remove(60_000)) { "Timed out waiting for a buffer operation" }
        for (event in events) {
            when (event) {
                is VMDeathEvent, is VMDisconnectEvent -> return samples
                is ClassPrepareEvent -> event.installBreakpoints()
                is BreakpointEvent -> measure(event.location().method().name())
                is MethodExitEvent -> samples.last().record(event)
            }
        }
        events.resume()
    }
}

private fun ClassPrepareEvent.installBreakpoints() {
    for (name in listOf("perform", "finish")) {
        val location = referenceType().methodsByName(name).single().location()
        virtualMachine().eventRequestManager().createBreakpointRequest(location).enable()
    }
}

// Only perform runs with method exit events enabled. Preparation and verification are outside the measurement.
private object BufferWorkload {
    @JvmStatic
    fun main(args: Array<String>) {
        for (operation in operations) for (depth in depths) runSample(operation, depth)
    }

    private fun runSample(operation: String, depth: Int) {
        val projection = AdjacencyProjection("link", "kind", "key")
        val base = StorageAccess(LayeredStorageImpl(StorageSchema(emptyList()), projection))
        val view = InterpretationStorage(base, ::graphWriteMerge)
        val source = view.addNode()
        val plain = operation == "ordinary" || operation == "projected"
        val root = if (plain) view.openBuffer() else view.openBuffer(ReferenceEnumerationFixture())
        val buffers = ArrayList<WriteBuffer>()
        for (level in 0..depth) {
            if (level > 0) buffers += view.openBuffer()
            val row = mapOf("note" to "level$level".strVal)
            if (plain) view.setNodeProperties(source, row) else view.addNode(row)
        }
        if (operation == "projected") {
            view.attachExact(source, view.addNode(mapOf("kind" to "type".strVal, "key" to "item".strVal)))
        }
        for (child in buffers.asReversed()) child.commit()
        if (operation == "publish" || operation == "retire") (root as HoldableBuffer).hold()
        perform(operation, view, root)
        finish(root)
    }

    private fun perform(operation: String, view: InterpretationStorage, root: WriteBuffer) {
        when (operation) {
            "hold" -> (root as HoldableBuffer).hold()
            "discard" -> root.discard()
            "publish" -> view.publish(listOf(root))
            "retire" -> view.retire(listOf(root), emptyList())
            else -> root.commit()
        }
    }

    private fun finish(root: WriteBuffer) {
        check(root.state != WriteBuffer.State.OPEN)
    }
}
