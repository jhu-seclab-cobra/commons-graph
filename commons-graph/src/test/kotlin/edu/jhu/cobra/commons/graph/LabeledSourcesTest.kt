package edu.jhu.cobra.commons.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/*
 * The pairs of a source and a label of incoming Edges.
 *
 * - `each edge is resolved once and yields a pair per label in order` -- two edges, several labels, an edge with none
 * - `a failed resolution reaches the caller` -- the resolve failure is not wrapped
 */
internal class LabeledSourcesTest {
    @Test
    fun `each edge is resolved once and yields a pair per label in order`() {
        val resolved = ArrayList<Int>()
        val labelsOf = mapOf(1 to listOf("a", "b"), 2 to emptyList(), 3 to listOf("c"))

        val resolve = { edge: Int ->
            resolved += edge
            "s$edge"
        }

        val pairs = labeledSources(sequenceOf(1, 2, 3), resolve, { labelsOf.getValue(it) })

        assertEquals(listOf("s1" to "a", "s1" to "b", "s3" to "c"), pairs)
        assertEquals(listOf(1, 2, 3), resolved)
    }

    @Test
    fun `a failed resolution reaches the caller`() {
        val resolve = { edge: Int -> error("dangling $edge") }
        val failure = assertFailsWith<IllegalStateException> { labeledSources(sequenceOf(1), resolve, { listOf("a") }) }

        assertEquals("dangling 1", failure.message)
    }
}
