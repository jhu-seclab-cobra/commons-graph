package edu.jhu.cobra.commons.graph.datalog

import java.util.Collections

internal typealias Row = List<Any>

internal open class Table(
    val columns: List<Column>,
    val rows: List<Row>,
    val budget: Budget,
) {
    private val indexes = HashMap<List<Int>, RowIndex>()
    var visible = rows.size
        protected set
    var previous = rows.size
        protected set

    fun getIndex(keys: List<Int>): RowIndex = indexes.getOrPut(keys) { RowIndex(this, keys.toIntArray()) }

    fun toRelation(name: String): Relation {
        val sorted = ArrayList(rows)
        sorted.sortWith { first, second ->
            budget.step()
            compareRows(first, second)
        }
        return Relation(name, RelationData(columns, Collections.unmodifiableList(sorted)))
    }
}

internal class DerivedTable(
    columns: List<Column>,
    budget: Budget,
    private val tuples: MutableList<Row> = ArrayList(),
) : Table(columns, tuples, budget) {
    private val seen = HashSet<Row>()

    fun derive(row: Row) {
        if (!seen.add(row)) return
        budget.admit()
        tuples.add(row)
    }

    fun advance() {
        previous = visible
        visible = tuples.size
    }
}

private fun compareRows(first: Row, second: Row): Int {
    for (i in first.indices) {
        val result = compareValuesAtColumn(first[i], second[i])
        if (result != 0) return result
    }
    return 0
}

internal fun compareValuesAtColumn(first: Any, second: Any): Int =
    if (first is Long) first.compareTo(second as Long) else (first as String).compareTo(second as String)
