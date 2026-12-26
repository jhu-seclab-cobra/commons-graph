package edu.jhu.cobra.commons.graph.datalog

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

internal class RelationTest {
    private val number = Column("n", ColumnType.NUMBER)
    private val text = Column("text", ColumnType.SYMBOL)

    @Test
    fun `relation rejects invalid identifiers for names and columns`() {
        for (name in listOf("", "_", "1a", "a-b", "two words")) {
            assertFailsWith<IllegalArgumentException> { Relation(name, listOf(number), emptyList()) }
            assertFailsWith<IllegalArgumentException> { Relation("r", listOf(number.copy(name = name)), emptyList()) }
        }
    }

    @Test
    fun `column names must be unique even when types differ`() {
        assertFailsWith<IllegalArgumentException> {
            Relation("r", listOf(number, text.copy(name = number.name)), emptyList())
        }
    }

    @Test
    fun `short and long rows are rejected`() {
        for (row in listOf(emptyList(), listOf(1L, 2L))) {
            assertFailsWith<IllegalArgumentException> { Relation("r", listOf(number), listOf(row)) }
        }
    }

    @Test
    fun `a number must be Long and a symbol must be String`() {
        for (row in listOf(listOf(1, "a"), listOf("1", "a"), listOf(1L, 2L))) {
            assertFailsWith<IllegalArgumentException> { Relation("r", listOf(number, text), listOf(row)) }
        }
    }

    @Test
    fun `equal rows are retained once by value and order does not affect equality or hashing`() {
        val columns = mutableListOf(number, text)
        val row = mutableListOf(2L, "b")
        val input = mutableListOf(row, listOf(1L, "a"), listOf(2L, "b"))
        val relation = Relation("r", columns, input)
        columns.clear()
        row.clear()
        input.clear()
        assertEquals(listOf(listOf(2L, "b"), listOf(1L, "a")), relation.rows)
        val reordered = Relation("r", listOf(number, text), relation.rows.reversed())
        assertEquals(reordered, relation)
        assertEquals(reordered.hashCode(), relation.hashCode())
        assertNotEquals(relation, Relation("s", relation.columns, relation.rows))
        assertNotEquals(relation, Relation("r", listOf(number.copy(name = "x"), text), relation.rows))
        assertNotEquals(relation, Relation("r", relation.columns, listOf(listOf(2L, "c"), listOf(1L, "a"))))
    }

    @Test
    fun `source rejects repeated names even for identical inputs`() {
        val relation = Relation("r", listOf(number), emptyList())
        assertFailsWith<IllegalArgumentException> { RelationSource.of(listOf(relation, relation)) }
        val source = RelationSource.of(listOf(relation))
        assertSame(relation, source.lookupRelation("r"))
        assertNull(source.lookupRelation("missing"))
    }
}
