/*
 * Input replay over sets of states.
 * - `no inputs keep the starting states` checks that no step runs.
 * - `one input replaces the starting states` checks all results of a step.
 * - `the second input visits only the first results` checks successive sets.
 * - `repeated results are stepped once` checks repeats within and across calls.
 * - `an empty result stays empty` checks that later inputs make no calls.
 * - `first appearances determine result order` checks insertion order across calls.
 * - `each result finishes before the next call` checks call and iteration order.
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals

internal class StateReplayTest {
    @Test
    fun `no inputs keep the starting states`() {
        val starting = setOf(2, 1)
        assertEquals(starting, replayInputs(starting, emptyList<Int>()) { _, _ -> error("Unexpected step") })
    }

    @Test
    fun `one input replaces the starting states`() {
        val reached = replayInputs(setOf(3), listOf(2)) { state, input -> listOf(state + input, state - input) }
        assertEquals(setOf(5, 1), reached)
    }

    @Test
    fun `the second input visits only the first results`() {
        val reached = replayInputs(setOf("a"), listOf('b', 'c')) { state, input -> listOf(state + input) }
        assertEquals(setOf("abc"), reached)
    }

    @Test
    fun `repeated results are stepped once`() {
        val visits = mutableListOf<Int>()
        replayInputs(setOf(1, 2), listOf(1, 2)) { state, input ->
            visits += state
            listOf(input, input)
        }
        assertEquals(listOf(1, 2, 1), visits)
    }

    @Test
    fun `an empty result stays empty`() {
        val visits = mutableListOf<Int>()
        val reached = replayInputs(setOf(1, 2), listOf(3, 4)) { _, input ->
            visits += input
            emptyList()
        }
        assertEquals(emptySet(), reached)
        assertEquals(listOf(3, 3), visits)
    }

    @Test
    fun `first appearances determine result order`() {
        val reached = replayInputs(setOf(3, 1), listOf(2)) { state, input -> listOf(state, input) }
        assertEquals(listOf(3, 2, 1), reached.toList())
    }

    @Test
    fun `each result finishes before the next call`() {
        val events = mutableListOf<Int>()
        replayInputs(setOf(3, 1), listOf(10)) { state, input ->
            events += state
            listOf(state + input, state - input).asSequence().onEach { events += it }.asIterable()
        }
        assertEquals(listOf(3, 13, -7, 1, 11, -9), events)
    }
}
