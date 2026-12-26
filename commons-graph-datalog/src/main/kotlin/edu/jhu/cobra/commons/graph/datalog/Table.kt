package edu.jhu.cobra.commons.graph.datalog

import java.util.Collections

internal typealias Row = List<Any>

internal open class Table(
    val columns: List<Column>,
    val tuples: TupleColumns,
    val budget: Budget,
) {
    private val indexes = HashMap<List<Int>, RowIndex>()
    var visible = tuples.size
        protected set
    var previous = tuples.size
        protected set

    fun getIndex(keys: List<Int>, atom: Atom): RowIndex {
        val index = indexes.getOrPut(keys) { RowIndex(this, keys.toIntArray()) }
        index.register(atom)
        return index
    }

    fun toRelation(name: String): Relation {
        if (isOrdered()) return Relation(name, RelationData(columns, tuples))
        val sorted = ArrayList(tuples.asRows())
        sorted.sortWith { first, second ->
            budget.step()
            compareRows(first, second)
        }
        return Relation(name, RelationData(columns, tuples, Collections.unmodifiableList(sorted)))
    }

    // Preserve an ordered projection as a view of the primitive columns, without materializing row objects.
    private fun isOrdered(): Boolean {
        for (row in 1..<tuples.size) {
            budget.step()
            for (field in tuples.fields) {
                val order = field.compare(row - 1, row)
                if (order > 0) return false
                if (order < 0) break
            }
        }
        return true
    }
}

internal class DerivedTable(columns: List<Column>, budget: Budget) :
    Table(columns, TupleColumns(columns), budget) {
    private var seen: RowSet? = RowSet(budget)

    // For one nonrecursive rule, the head can determine every row in the positive join.
    // Filters and scalar aggregates produce at most one answer for that combination.
    fun planProjection(rule: Rule) {
        val head = rule.head.terms.toSet()
        for (item in rule.body) {
            if (item !is Atom) continue
            if (item.terms.any { it == Wildcard || it is Variable && it !in head }) return
        }
        seen = null
    }

    fun derive(values: Values, head: IntArray) {
        if (tuples.append(values, head, seen)) budget.admit()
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

private fun compareValuesAtColumn(first: Any, second: Any): Int =
    if (first is Long) first.compareTo(second as Long) else (first as String).compareTo(second as String)
