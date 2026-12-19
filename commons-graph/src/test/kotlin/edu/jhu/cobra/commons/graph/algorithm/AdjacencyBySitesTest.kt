/**
 * Behavioral tests for two-step adjacency projection over vertices and intermediate sites.
 *
 * - `a chain projects each vertex to the targets of its sites` -- a to b to c through sites
 * - `a vertex with no site keeps an empty set` -- empty site sequence still produces a map key
 * - `a site with no target leaves its vertex with an empty set` -- empty target sequence gives empty set
 * - `two sites sharing a target retain it once` -- repeated targets across sites are deduplicated
 * - `a target that is not a vertex stays in the set without an entry` -- non-vertex targets remain in the set
 * - `keys and targets preserve first-encounter order` -- vertex and first-seen target order are preserved
 * - `sites is called once per vertex and targets once per site in order` -- exact lazy call counts and order
 * - `cancel runs once per vertex before sites` -- cancellation check runs per vertex prior to reading sites
 * - `an exception from cancel leaves no partial result` -- failure propagates immediately
 * - `growth check reads 100000 vertices and 500000 sites once each` -- linear scaling and exact read counts
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

internal class AdjacencyBySitesTest {
    @Test
    fun `a chain projects each vertex to the targets of its sites`() {
        val siteTargets = mapOf("s1" to listOf("b"), "s2" to listOf("c"))
        val vertexSites = mapOf("a" to listOf("s1"), "b" to listOf("s2"), "c" to emptyList())
        val graph =
            adjacencyBySites(
                vertices = sequenceOf("a", "b", "c"),
                idOf = { it },
                sites = { vertexSites.getValue(it).asSequence() },
                targets = { siteTargets.getValue(it).asSequence() },
            )
        assertEquals(mapOf("a" to setOf("b"), "b" to setOf("c"), "c" to emptySet()), graph)
    }

    @Test
    fun `a vertex with no site keeps an empty set`() {
        val graph =
            adjacencyBySites(
                vertices = sequenceOf("isolated"),
                idOf = { it },
                sites = { emptySequence<String>() },
                targets = { emptySequence() },
            )
        assertEquals(mapOf("isolated" to emptySet()), graph)
    }

    @Test
    fun `a site with no target leaves its vertex with an empty set`() {
        val graph =
            adjacencyBySites(
                vertices = sequenceOf("a"),
                idOf = { it },
                sites = { sequenceOf("empty-site") },
                targets = { emptySequence() },
            )
        assertEquals(mapOf("a" to emptySet()), graph)
    }

    @Test
    fun `two sites sharing a target retain it once`() {
        val siteTargets = mapOf("s1" to listOf("x", "y"), "s2" to listOf("y", "z"))
        val graph =
            adjacencyBySites(
                vertices = sequenceOf("a"),
                idOf = { it },
                sites = { sequenceOf("s1", "s2") },
                targets = { siteTargets.getValue(it).asSequence() },
            )
        assertEquals(mapOf("a" to setOf("x", "y", "z")), graph)
    }

    @Test
    fun `a target that is not a vertex stays in the set without an entry`() {
        val graph =
            adjacencyBySites(
                vertices = sequenceOf("a"),
                idOf = { it },
                sites = { sequenceOf("s1") },
                targets = { sequenceOf("external") },
            )
        assertEquals(mapOf("a" to setOf("external")), graph)
        assertFalse("external" in graph)
    }

    @Test
    fun `keys and targets preserve first-encounter order`() {
        val siteTargets = mapOf("s1" to listOf(3, 1), "s2" to listOf(1, 2))
        val vertexSites = mapOf("v2" to listOf("s1", "s2"), "v1" to listOf("s2"))
        val graph =
            adjacencyBySites(
                vertices = sequenceOf("v2", "v1"),
                idOf = { it },
                sites = { vertexSites.getValue(it).asSequence() },
                targets = { siteTargets.getValue(it).asSequence() },
            )
        assertEquals(listOf("v2", "v1"), graph.keys.toList())
        assertEquals(listOf(3, 1, 2), graph.getValue("v2").toList())
        assertEquals(listOf(1, 2), graph.getValue("v1").toList())
    }

    @Test
    fun `sites is called once per vertex and targets once per site in order`() {
        val events = mutableListOf<String>()
        val vertexSites = mapOf("a" to listOf("s1", "s2"), "b" to listOf("s3"))
        val siteTargets = mapOf("s1" to listOf("x"), "s2" to listOf("y"), "s3" to emptyList())
        adjacencyBySites(
            vertices = sequenceOf("a", "b"),
            idOf = { it },
            sites = { v ->
                events += "sites:$v"
                vertexSites.getValue(v).asSequence()
            },
            targets = { s ->
                events += "targets:$s"
                siteTargets.getValue(s).asSequence()
            },
        )
        assertEquals(
            listOf("sites:a", "targets:s1", "targets:s2", "sites:b", "targets:s3"),
            events,
        )
    }

    @Test
    fun `cancel runs once per vertex before sites`() {
        val events = mutableListOf<String>()
        adjacencyBySites(
            vertices = sequenceOf("a", "b"),
            idOf = { it },
            sites = { v ->
                events += "sites:$v"
                emptySequence<String>()
            },
            targets = { emptySequence() },
            cancel = { events += "cancel" },
        )
        assertEquals(listOf("cancel", "sites:a", "cancel", "sites:b"), events)
    }

    @Test
    fun `an exception from cancel leaves no partial result`() {
        val visited = mutableListOf<String>()
        assertFailsWith<IllegalStateException> {
            adjacencyBySites(
                vertices = sequenceOf("a", "b"),
                idOf = { it },
                sites = { v ->
                    visited += v
                    emptySequence<String>()
                },
                targets = { emptySequence() },
                cancel = {
                    if (visited.size == 1) error("cancelled")
                },
            )
        }
        assertEquals(listOf("a"), visited)
    }

    @Test
    fun `growth check reads 100000 vertices and 500000 sites once each`() {
        val vertexCount = 100_000
        var sitesCalls = 0
        var targetsCalls = 0
        val startNanos = System.nanoTime()
        val graph =
            adjacencyBySites(
                vertices = (0 until vertexCount).asSequence(),
                idOf = { it },
                sites = { v ->
                    sitesCalls++
                    (0 until 5).asSequence().map { v * 5 + it }
                },
                targets = { s ->
                    targetsCalls++
                    val base = s % vertexCount
                    sequenceOf(base, (base + 1) % vertexCount, (base + 2) % vertexCount)
                },
            )
        val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000.0
        println("ADJACENCY_BY_SITES_GROWTH vertices=$vertexCount sitesCalls=$sitesCalls targetsCalls=$targetsCalls elapsedMs=$elapsedMs")
        assertEquals(vertexCount, graph.size)
        assertEquals(100_000, sitesCalls)
        assertEquals(500_000, targetsCalls)
    }
}
