/*
 * Order and stopping rules of foldVersions.
 * - `two paths expand a shared join once` checks first-pop visits even with a cycle.
 * - `a stopped path never requests prior` distinguishes stopping from following null.
 * - `null predecessors read prior once after all visits` checks deferred evaluation.
 * - `values combine in last arrival first order` checks the left fold and a previous version.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class VersionFoldTest {
    @Test
    fun `two paths expand a shared join once`() {
        val visits = mutableListOf<String>()
        val joins = mapOf("root" to listOf("left", "right"), "shared" to listOf("root"))

        foldVersions("root", "", String::plus, prior = { error("No path reaches null") }) { version, expand, follow ->
            visits += version
            val arrivals = joins[version]
            if (arrivals != null) {
                expand(arrivals)
            } else {
                follow("shared")
                version
            }
        }

        assertEquals(listOf("root", "right", "shared", "left"), visits)
    }

    @Test
    fun `a stopped path never requests prior`() {
        val result = foldVersions("end", "start", String::plus, prior = { error("Stopped") }) { version, _, _ ->
            version
        }

        assertEquals("startend", result)
    }

    @Test
    fun `null predecessors read prior once after all visits`() {
        val events = mutableListOf<String>()
        val result = foldVersions("root", "", String::plus, prior = {
            events += "prior"
            "P"
        }) { version, expand, follow ->
            events += version
            if (version == "root") {
                expand(listOf("a", null, "b"))
            } else {
                follow(null)
                version
            }
        }

        assertEquals(listOf("root", "b", "a", "prior"), events)
        assertEquals("baP", result)
    }

    @Test
    fun `values combine in last arrival first order`() {
        val result = foldVersions("join", "I", { left, right -> "($left$right)" }, { error("Stopped") }) {
            version, expand, follow ->
            when (version) {
                "join" -> expand(listOf("a", "b"))
                "b" -> {
                    follow("c")
                    version
                }
                else -> version
            }
        }

        assertEquals("(((Ib)c)a)", result)
    }
}
