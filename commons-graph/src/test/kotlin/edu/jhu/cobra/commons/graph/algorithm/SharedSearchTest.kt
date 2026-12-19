/*
 * Behavioral tests for shared target search reuse.
 *
 * - `two requests for one target share one search result` -- repeated target reuses cached result
 * - `each distinct target searches once at its first request in request order` -- distinct targets search on first encounter
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class SharedSearchTest {
    private data class Request(
        val id: String,
        val target: Int,
    )

    @Test
    fun `two requests for one target share one search result`() {
        val searches = mutableListOf<Int>()
        val requests = sequenceOf(Request("u1", 7), Request("u2", 7))

        val results =
            requests.sharedSearch(
                targetOf = Request::target,
                search = {
                    searches += it
                    "result-$it"
                },
            )

        assertEquals(listOf(7), searches)
        assertEquals(listOf(Request("u1", 7) to "result-7", Request("u2", 7) to "result-7"), results)
    }

    @Test
    fun `each distinct target searches once at its first request in request order`() {
        val searches = mutableListOf<Int>()
        val requests = sequenceOf(Request("u1", 2), Request("u2", 1), Request("u3", 2), Request("u4", 3))

        val results =
            requests.sharedSearch(
                targetOf = Request::target,
                search = {
                    searches += it
                    it * 10
                },
            )

        assertEquals(listOf(2, 1, 3), searches)
        assertEquals(
            listOf(
                Request("u1", 2) to 20,
                Request("u2", 1) to 10,
                Request("u3", 2) to 20,
                Request("u4", 3) to 30,
            ),
            results,
        )
    }
}
