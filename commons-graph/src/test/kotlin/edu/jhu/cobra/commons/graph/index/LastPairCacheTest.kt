/*
 * Behavioral tests for LastPairCache.
 *
 * - `first ask loads once and returns the loaded value` -- initial miss and load
 * - `repeating the last pair hits without loading even for equal non-identical keys` -- last-pair fast path
 * - `asking an earlier pair reads the nested map without loading` -- secondary map hit
 * - `a throw from load caches nothing and leaves the last pair unchanged` -- exception safety
 * - `a sibling shares the nested map and starts with no last pair` -- shared backing map with independent last pair
 */
package edu.jhu.cobra.commons.graph.index

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class LastPairCacheTest {
    private data class Key(
        val id: String,
    )

    @Test
    fun `first ask loads once and returns the loaded value`() {
        val cache = LastPairCache<Key, Key, Int>()
        var loads = 0

        val value =
            cache.get(Key("a"), Key("b")) { _, _ ->
                loads++
                42
            }

        assertEquals(42, value)
        assertEquals(1, loads)
    }

    @Test
    fun `repeating the last pair hits without loading even for equal non-identical keys`() {
        val cache = LastPairCache<Key, Key, String>()
        var loads = 0

        val first =
            cache.get(Key("s1"), Key("c1")) { a, b ->
                loads++
                "${a.id}:${b.id}"
            }
        val second =
            cache.get(Key("s1"), Key("c1")) { _, _ ->
                loads++
                "unexpected"
            }

        assertEquals("s1:c1", first)
        assertEquals("s1:c1", second)
        assertEquals(1, loads)
    }

    @Test
    fun `asking an earlier pair reads the nested map without loading`() {
        val cache = LastPairCache<String, String, Int>()
        var loads = 0

        assertEquals(1, cache.get("a", "1") { _, _ -> ++loads })
        assertEquals(2, cache.get("b", "2") { _, _ -> ++loads })
        assertEquals(1, cache.get("a", "1") { _, _ -> ++loads })
        assertEquals(2, loads)
    }

    @Test
    fun `a throw from load caches nothing and leaves the last pair unchanged`() {
        val cache = LastPairCache<String, String, Int>()
        var loads = 0
        assertEquals(10, cache.get("a", "1") { _, _ -> ++loads * 10 })

        assertFailsWith<IllegalStateException> {
            cache.get("b", "2") { _, _ -> error("boom") }
        }

        assertEquals(
            10,
            cache.get("a", "1") { _, _ ->
                loads++
                99
            },
        )
        assertEquals(
            20,
            cache.get("b", "2") { _, _ ->
                loads++
                20
            },
        )
        assertEquals(2, loads)
    }

    @Test
    fun `a sibling shares the nested map and starts with no last pair`() {
        val parent = LastPairCache<String, String, Int>()
        var loads = 0
        assertEquals(1, parent.get("a", "1") { _, _ -> ++loads })
        assertEquals(2, parent.get("b", "2") { _, _ -> ++loads })

        val sibling = parent.sibling()
        assertEquals(1, sibling.get("a", "1") { _, _ -> ++loads })
        assertEquals(1, sibling.get("a", "1") { _, _ -> ++loads })
        assertEquals(2, parent.get("b", "2") { _, _ -> ++loads })
        assertEquals(3, sibling.get("c", "3") { _, _ -> ++loads })
        assertEquals(3, parent.get("c", "3") { _, _ -> ++loads })
        assertEquals(3, loads)
    }
}
