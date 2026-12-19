package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.graph.GraphFixtures.permutations
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.SetVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

/*
 * Black-box tests for the member merge: writer-relative additions and removals of the members of a stored
 * value, with the key-presence options (spec-property-merge-operations.md Member Merge). The stored value is a
 * sorted list of texts; the members are its texts.
 *
 * - `writers adding different members keep both in either order` -- writer-relative additions
 * - `a member one writer adds and another removes fails` -- opposing changes
 * - `a removal of a base member applies once for repeated writers` -- writer-relative removals
 * - `a merge that changes no member returns the base object` -- unchanged base
 * - `an option set that ignores removals gives the additions-only union` -- applyRemovals
 * - `creating and deleting the key fail by option` -- failOnCreateAndDelete
 * - `a deletion that leaves no member is an absent key by option` -- deleteDropsEmptyKey
 * - `a created key with no member stays present or absent by option` -- createdEmptyKeyStays
 * - `the member merge law reads and writes stored values` -- memberMergeLaw over IValue
 */
internal class MemberMergeTest {
    private val full =
        MemberMergeOptions(
            applyRemovals = true,
            failOnCreateAndDelete = true,
            deleteDropsEmptyKey = true,
            createdEmptyKeyStays = true,
        )

    private fun merge(
        base: List<String>?,
        changes: List<WriterChange<List<String>?>>,
        options: MemberMergeOptions = full,
    ): List<String>? = mergeMembers(base, changes, options, { it.toSet() }, { it.sorted() })

    private fun change(
        before: List<String>?,
        after: List<String>?,
    ) = WriterChange(before, after)

    @Test
    fun `writers adding different members keep both in either order`() {
        val base = listOf("z")
        val changes = listOf(change(base, listOf("x", "z")), change(base, listOf("y", "z")))

        val results = permutations(changes).map { merge(base, it) }.toSet()

        assertEquals(setOf<List<String>?>(listOf("x", "y", "z")), results)
    }

    @Test
    fun `a member one writer adds and another removes fails`() {
        val base = listOf("x")
        val changes = listOf(change(base, listOf("x", "y")), change(listOf("x", "y"), base))

        for (order in permutations(changes)) assertFailsWith<MergeConflictException> { merge(base, order) }
    }

    @Test
    fun `a removal of a base member applies once for repeated writers`() {
        val base = listOf("x", "y")
        val removal = change(base, listOf("y"))

        assertEquals(listOf("y"), merge(base, listOf(removal, removal)))
    }

    @Test
    fun `a merge that changes no member returns the base object`() {
        val base = listOf("x")
        val stale = change(listOf("x", "old"), listOf("x", "old"))

        assertSame(base, merge(base, listOf(stale, change(base, listOf("x")))))
        assertNull(merge(null, listOf(change(null, null))))
    }

    @Test
    fun `an option set that ignores removals gives the additions-only union`() {
        val additionsOnly = full.copy(applyRemovals = false)
        val base = listOf("x", "y")
        val changes = listOf(change(base, listOf("y")), change(base, listOf("x", "y", "z")))

        assertEquals(listOf("x", "y", "z"), merge(base, changes, additionsOnly))
        assertEquals(listOf("y", "z"), merge(base, changes))
    }

    @Test
    fun `creating and deleting the key fail by option`() {
        val changes = listOf(change(null, listOf("x")), change(listOf("y"), null))

        assertFailsWith<MergeConflictException> { merge(null, changes) }
        assertEquals(listOf("x"), merge(null, changes, full.copy(failOnCreateAndDelete = false)))
    }

    @Test
    fun `a deletion that leaves no member is an absent key by option`() {
        val deletion = listOf(change(listOf("x"), null))

        assertNull(merge(listOf("x"), deletion))
        assertEquals(emptyList<String>(), merge(listOf("x"), deletion, full.copy(deleteDropsEmptyKey = false)))
    }

    @Test
    fun `a created key with no member stays present or absent by option`() {
        val creation = listOf(change(null, emptyList()))

        assertEquals(emptyList<String>(), merge(null, creation))
        assertNull(merge(null, creation, full.copy(createdEmptyKeyStays = false)))
    }

    @Test
    fun `the member merge law reads and writes stored values`() {
        fun owners(vararg names: String): IValue = SetVal(names.map(::StrVal).toSet())
        val law =
            memberMergeLaw(
                full,
                { (it as SetVal).core },
                { SetVal(it) },
            )
        val base = owners("a")

        val merged = law.merge(base, listOf(WriterChange(base, owners("a", "b")), WriterChange(base, owners("a", "c"))))

        assertEquals(owners("a", "b", "c"), merged)
    }
}
