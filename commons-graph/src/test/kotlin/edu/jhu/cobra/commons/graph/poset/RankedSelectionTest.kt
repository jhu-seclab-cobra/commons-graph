/*
 * Tests of the ranked selection over a visible layer and a frozen layer (design-ranked-selection.md).
 *
 * - `the least rank keeps every tie in input order` -- ties and the empty list
 * - `a visible rank of zero skips the frozen read of that record` -- the frozen function runs for the other record only
 * - `a lone record ranked in its visible layer reads no frozen layer` -- rank above zero, one record
 * - `a frozen label ranks a record the visible layer left open` -- the least of both layers
 * - `a record that owns the read label ends the scan at rank zero` -- no frozen read, no context read
 * - `a frozen label of a context an active label wrote is skipped` -- the nearer frozen label of that context loses
 * - `an earlier record wins a tie` -- two records at one rank
 * - `rows report the visible labels at the best rank, else the frozen ones` -- the layer of the row
 * - `a frozen label of a written context is not held by a row` -- the context hides it
 * - `a visible layer equal to the frozen layer is read as the active layer` -- the active labels count as written
 * - `enumeration takes the supremum, else the infimum, else all` -- the three cases of records and of rows
 */
package edu.jhu.cobra.commons.graph.poset

import edu.jhu.cobra.commons.graph.storage.StorageLayer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class RankedSelectionTest {
    private class Rec(
        val name: String,
        val visible: Set<Label> = emptySet(),
        val active: Set<Label>? = null,
        val frozen: Set<Label>? = null,
    )

    private val a = Label("a")
    private val b = Label("b")
    private val c = Label("c")
    private val ranks = mapOf(a to 0, b to 1, c to 2)

    // The context of a label: `c1` and `c2` belong to the context `ctx`, every other label is its own context.
    private val contexts = mapOf(Label("c1") to Label("ctx"), Label("c2") to Label("ctx"))
    private val contextOf = { label: Label -> contexts[label] ?: label }
    private val rankWithContexts = mapOf(Label("c1") to 3, Label("c2") to 1)

    @Test
    fun `the least rank keeps every tie in input order`() {
        assertEquals(listOf("x", "z"), leastRanked(listOf("x" to 1, "y" to 2, "z" to 1)))
        assertEquals(emptyList(), leastRanked(emptyList<Pair<String, Int>>()))
    }

    @Test
    fun `a visible rank of zero skips the frozen read of that record`() {
        val records = listOf(Rec("x", visible = setOf(a)), Rec("y", visible = setOf(b)))
        var frozenReads = 0

        val ranked =
            rankedRecords(records, { it.visible }, { it.frozen.also { frozenReads++ } }) { _, label -> ranks[label] }

        assertEquals(listOf("x" to 0, "y" to 1), ranked.map { it.first.name to it.second })
        assertEquals(1, frozenReads)
    }

    @Test
    fun `a lone record ranked in its visible layer reads no frozen layer`() {
        val records = listOf(Rec("x", visible = setOf(c), frozen = setOf(a)))
        var frozenReads = 0

        val ranked =
            rankedRecords(records, { it.visible }, { it.frozen.also { frozenReads++ } }) { _, label -> ranks[label] }

        assertEquals(listOf(2), ranked.map { it.second })
        assertEquals(0, frozenReads)
    }

    @Test
    fun `a frozen label ranks a record the visible layer left open`() {
        val records = listOf(Rec("x", visible = setOf(c), frozen = setOf(b)), Rec("y", frozen = setOf(a)))

        val ranked = rankedRecords(records, { it.visible }, { it.frozen }) { _, label -> ranks[label] }

        assertEquals(listOf("x" to 1, "y" to 0), ranked.map { it.first.name to it.second })
    }

    @Test
    fun `a record that owns the read label ends the scan at rank zero`() {
        val records = listOf(Rec("x"), Rec("y", active = setOf(b)))
        var contextReads = 0
        var frozenReads = 0

        val selected =
            leastRankedRecord(
                records,
                owns = { it.name == "x" },
                active = { it.active },
                frozen = { it.frozen.also { frozenReads++ } },
                rank = { ranks[it] },
                contextOf = { it.also { contextReads++ } },
            )

        assertEquals("x", selected?.name)
        assertEquals(0, frozenReads)
        assertEquals(0, contextReads)
    }

    @Test
    fun `a frozen label of a context an active label wrote is skipped`() {
        val c1 = Label("c1")
        val c2 = Label("c2")
        val records = listOf(Rec("x", active = setOf(c1)), Rec("y", frozen = setOf(c2)), Rec("z", frozen = setOf(b)))

        val selected =
            leastRankedRecord(
                records,
                owns = { false },
                active = { it.active },
                frozen = { it.frozen },
                rank = { rankWithContexts[it] ?: ranks[it] },
                contextOf = contextOf,
            )

        assertEquals("z", selected?.name)
        assertNull(
            leastRankedRecord(
                listOf(Rec("w")),
                owns = { false },
                active = { it.active },
                frozen = { it.frozen },
                rank = { ranks[it] },
                contextOf = contextOf,
            ),
        )
    }

    @Test
    fun `an earlier record wins a tie`() {
        val records = listOf(Rec("x", active = setOf(b)), Rec("y", active = setOf(b)), Rec("z", frozen = setOf(b)))

        val selected =
            leastRankedRecord(records, { false }, { it.active }, { it.frozen }, { ranks[it] }, contextOf)

        assertEquals("x", selected?.name)
    }

    @Test
    fun `rows report the visible labels at the best rank, else the frozen ones`() {
        val visibleFirst = listOf(Rec("x", visible = setOf(a, b), frozen = setOf(a)), Rec("y", visible = setOf(c)))
        val frozenOnly = listOf(Rec("x", visible = setOf(c), frozen = setOf(a)), Rec("y", visible = setOf(c)))

        val first = rows(visibleFirst, alone = false)
        val second = rows(frozenOnly, alone = false)

        assertEquals(listOf(Triple("x", setOf(a), StorageLayer.VISIBLE) to 0), first.filter { it.second == 0 })
        assertEquals(
            listOf(Triple("x", setOf(a), StorageLayer.FROZEN) to 0, Triple("y", setOf(c), StorageLayer.VISIBLE) to 2),
            second,
        )
    }

    @Test
    fun `a frozen label of a written context is not held by a row`() {
        val c1 = Label("c1")
        val c2 = Label("c2")
        val records = listOf(Rec("x", visible = setOf(c1), active = setOf(c1)), Rec("y", frozen = setOf(c2, b)))

        val rows = rows(records, alone = false, rank = { rankWithContexts[it] ?: ranks[it] })

        assertEquals(
            listOf(Triple("x", setOf(c1), StorageLayer.VISIBLE) to 3, Triple("y", setOf(b), StorageLayer.FROZEN) to 1),
            rows,
        )
    }

    @Test
    fun `a visible layer equal to the frozen layer is read as the active layer`() {
        val c1 = Label("c1")
        val records =
            listOf(Rec("x", visible = setOf(c1), active = setOf(a), frozen = setOf(c1)), Rec("y", visible = setOf(c)))

        val rows = rows(records, alone = false)

        assertEquals(
            listOf(Triple("x", setOf(a), StorageLayer.FROZEN) to 0, Triple("y", setOf(c), StorageLayer.VISIBLE) to 2),
            rows,
        )
    }

    @Test
    fun `enumeration takes the supremum, else the infimum, else all`() {
        val top = Rec("t", visible = setOf(Label.SUPREMUM), frozen = setOf(a))
        val bottom = Rec("u", visible = setOf(a), frozen = setOf(Label.INFIMUM))
        val plain = Rec("v", visible = setOf(a, b))

        fun names(records: List<Rec>) = enumeratedRecords(records, { it.visible }, { it.frozen }).map { it.name }
        assertEquals(listOf("t"), names(listOf(top, bottom, plain)))
        assertEquals(listOf("u"), names(listOf(bottom, plain)))
        assertEquals(listOf("v"), names(listOf(plain)))

        val toRow = { rec: Rec, labels: Set<Label>, layer: StorageLayer -> Triple(rec.name, labels, layer) }
        assertEquals(
            listOf(Triple("u", setOf(Label.INFIMUM), StorageLayer.FROZEN)),
            enumeratedRows(listOf(bottom, plain), { it.visible }, { it.frozen }, toRow),
        )
        assertEquals(
            listOf(Triple("v", setOf(a, b), StorageLayer.VISIBLE)),
            enumeratedRows(listOf(plain), { it.visible }, { it.frozen }, toRow),
        )
    }

    private fun rows(
        records: List<Rec>,
        alone: Boolean,
        rank: (Label) -> Int? = { ranks[it] },
    ): List<Pair<Triple<String, Set<Label>, StorageLayer>, Int>> =
        rankedRows(
            records,
            alone,
            visible = { it.visible },
            active = { it.active },
            frozen = { it.frozen },
            rank = { _, label -> rank(label) },
            contextOf = contextOf,
        ) { rec, labels, layer -> Triple(rec.name, labels, layer) }
}
