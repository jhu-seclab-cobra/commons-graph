/*
 * Tests of the canonical vertex selection (design-algorithm-canonical-vertices.md).
 *
 * - `two vertices with one identity keep the lower ID as text` -- IDs compare as text, not as numbers
 * - `the kept vertices are ordered by the key of their identity` -- not by input order or ID
 * - `an empty input gives an empty list and one identity gives one vertex` -- the size cases
 * - `the identity function runs once per vertex and the order key once per kept vertex` -- call counts
 * - `identities with one key keep the order of their first vertex` -- the sort is stable
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class CanonicalVerticesTest {
    // A vertex has an ID and an identity; the identity key is the identity text.
    private data class Vertex(
        val id: String,
        val identity: String,
    )

    private fun canonical(
        vertices: List<Vertex>,
        key: (String) -> String = { it },
    ): List<String> = canonicalVertices(vertices, Vertex::identity, Vertex::id, key).map(Vertex::id)

    @Test
    fun `two vertices with one identity keep the lower ID as text`() {
        assertEquals(listOf("10"), canonical(listOf(Vertex("9", "x"), Vertex("10", "x"))))
        assertEquals(listOf("a"), canonical(listOf(Vertex("b", "x"), Vertex("a", "x"))))
    }

    @Test
    fun `the kept vertices are ordered by the key of their identity`() {
        val vertices = listOf(Vertex("a", "z"), Vertex("b", "m"), Vertex("c", "z"), Vertex("d", "c"))
        assertEquals(listOf("d", "b", "a"), canonical(vertices))
        assertEquals(listOf("a", "d", "b"), canonical(vertices) { if (it == "z") "0" else it })
    }

    @Test
    fun `an empty input gives an empty list and one identity gives one vertex`() {
        assertEquals(emptyList(), canonical(emptyList()))
        assertEquals(listOf("b"), canonical(listOf(Vertex("c", "x"), Vertex("b", "x"), Vertex("d", "x"))))
    }

    @Test
    fun `the identity function runs once per vertex and the order key once per kept vertex`() {
        val vertices = listOf(Vertex("a", "x"), Vertex("b", "y"), Vertex("c", "x"), Vertex("d", "z"), Vertex("e", "y"))
        val identityCalls = mutableListOf<String>()
        val keyCalls = mutableListOf<String>()
        val kept =
            canonicalVertices(
                vertices,
                { vertex -> vertex.identity.also { identityCalls += vertex.id } },
                Vertex::id,
                { identity -> identity.also { keyCalls += it } },
            )
        assertEquals(listOf("a", "b", "d"), kept.map(Vertex::id))
        assertEquals(listOf("a", "b", "c", "d", "e"), identityCalls)
        assertEquals(listOf("x", "y", "z"), keyCalls)
    }

    @Test
    fun `identities with one key keep the order of their first vertex`() {
        val vertices = listOf(Vertex("a", "q"), Vertex("b", "p"), Vertex("c", "r"))
        assertEquals(listOf("a", "b", "c"), canonical(vertices) { "same" })
    }
}
