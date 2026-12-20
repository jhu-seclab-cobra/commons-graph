/*
 * Tests of the grouped edge read (design-grouped-edge-read.md).
 *
 * - `identical grouping function returns the indexed read in order` -- uses readIndexed once and skips readAll
 * - `different grouping function filters the full read in order` -- falls back to readAll for identity or equal lambda
 * - `filterIndexed applies the expected grouping test to indexed results` -- filters readIndexed when flag is true
 */
package edu.jhu.cobra.commons.graph.storage

import kotlin.test.Test
import kotlin.test.assertEquals

internal class GroupedEdgeReadTest {
    private val expectedGroup: (String) -> String = { it.substringBefore('@') }

    @Test
    fun `identical grouping function returns the indexed read in order`() {
        val storage = NativeStorageImpl(tagGroup = expectedGroup)
        var indexedCalls = 0
        var fullCalls = 0
        val edges =
            storage.readEdgesInGroups(
                expectedTagGroup = expectedGroup,
                groups = setOf("write"),
                tagOf = { it },
                readIndexed = {
                    indexedCalls++
                    sequenceOf("write@2", "write@1", "other@0")
                },
                readAll = {
                    fullCalls++
                    sequenceOf("full")
                },
            )
        assertEquals(listOf("write@2", "write@1", "other@0"), edges.toList())
        assertEquals(1 to 0, indexedCalls to fullCalls)
    }

    @Test
    fun `different grouping function filters the full read in order`() {
        val equalLogic: (String) -> String = { it.substringBefore('@') }
        for (storage in listOf(NativeStorageImpl(), NativeStorageImpl(tagGroup = equalLogic))) {
            var indexedCalls = 0
            var fullCalls = 0
            val edges =
                storage.readEdgesInGroups(
                    expectedTagGroup = expectedGroup,
                    groups = setOf("write", "read"),
                    tagOf = { it },
                    readIndexed = {
                        indexedCalls++
                        sequenceOf("indexed")
                    },
                    readAll = {
                        fullCalls++
                        sequenceOf("write@2", "skip@1", "read@0", "write@1")
                    },
                )
            assertEquals(listOf("write@2", "read@0", "write@1"), edges.toList())
            assertEquals(0 to 1, indexedCalls to fullCalls)
        }
    }

    @Test
    fun `filterIndexed applies the expected grouping test to indexed results`() {
        val storage = NativeStorageImpl(tagGroup = expectedGroup)
        var indexedCalls = 0
        var fullCalls = 0
        val edges =
            storage.readEdgesInGroups(
                expectedTagGroup = expectedGroup,
                groups = setOf("write"),
                tagOf = { it },
                readIndexed = {
                    indexedCalls++
                    sequenceOf("write@2", "other@1", "write@1")
                },
                readAll = {
                    fullCalls++
                    sequenceOf("full")
                },
                filterIndexed = true,
            )
        assertEquals(listOf("write@2", "write@1"), edges.toList())
        assertEquals(1 to 0, indexedCalls to fullCalls)
    }
}
