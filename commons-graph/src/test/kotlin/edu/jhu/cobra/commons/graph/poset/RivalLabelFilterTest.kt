/*
 * Tests of onlyRivalLabels (design-rival-label-filter.md).
 *
 * - `a null classification is stored and not recomputed`
 * - `a record with only rival labels holds` -- including a mix of rival and unclassified labels
 * - `a record with own and rival labels or no rival labels does not hold`
 * - `keys are tried in order and stop at the first key that holds` -- every label of a reached key is classified
 */
package edu.jhu.cobra.commons.graph.poset

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class RivalLabelFilterTest {
    private val own = Label("own")
    private val rival = Label("rival")
    private val neutral = Label("neutral")

    @Test
    fun `a null classification is stored and not recomputed`() {
        var calls = 0
        val predicate =
            onlyRivalLabels(listOf("k")) { _, _ ->
                calls++
                null
            }

        assertFalse(predicate(setOf(neutral)))
        assertFalse(predicate(setOf(neutral)))
        assertEquals(1, calls)
    }

    @Test
    fun `a record with only rival labels holds`() {
        val classes = mapOf(own to true, rival to false, neutral to null)
        val predicate = onlyRivalLabels(listOf("k")) { _, label -> classes[label] }

        assertTrue(predicate(setOf(rival)))
        assertTrue(predicate(setOf(rival, neutral)))
    }

    @Test
    fun `a record with own and rival labels or no rival labels does not hold`() {
        val classes = mapOf(own to true, rival to false, neutral to null)
        val predicate = onlyRivalLabels(listOf("k")) { _, label -> classes[label] }

        assertFalse(predicate(setOf(own, rival)))
        assertFalse(predicate(setOf(own)))
        assertFalse(predicate(emptySet()))
    }

    @Test
    fun `keys are tried in order and stop at the first key that holds`() {
        val seen = ArrayList<Pair<String, Label>>()
        val predicate =
            onlyRivalLabels(listOf("first", "second", "third")) { key, label ->
                seen.add(key to label)
                when (key) {
                    "first" -> true
                    "second" -> if (label == rival) false else null
                    else -> false
                }
            }

        assertTrue(predicate(listOf(rival, neutral)))
        assertEquals(
            listOf("first" to rival, "first" to neutral, "second" to rival, "second" to neutral),
            seen,
        )
    }
}
