package edu.jhu.cobra.commons.graph.datalog

internal typealias Row = List<Any>

internal open class Table(
    val columns: List<Column>,
    val tuples: TupleColumns,
    val budget: Budget,
) {
    private val indexes = HashMap<List<Int>, RowIndex>()
    var scanRows = 0L
        private set

    fun visitRow() {
        budget.step()
        scanRows++
    }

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
        val order = Array(tuples.size) { it }
        order.sortWith(::compareRows)
        // A later evaluation must read the same order as callers of Relation.rows.
        val sorted = TupleColumns(columns, tuples.size)
        val values = Values(columns.size)
        val slots = IntArray(columns.size) { it }
        for (row in order) {
            budget.step()
            for (i in columns.indices) tuples.fields[i].bind(row, values, i)
            sorted.append(values, slots, seen = null)
        }
        return Relation(name, RelationData(columns, sorted))
    }

    private fun isOrdered(): Boolean {
        for (row in 1..<tuples.size) if (compareRows(row - 1, row) > 0) return false
        return true
    }

    private fun compareRows(first: Int, second: Int): Int {
        budget.step()
        for (field in tuples.fields) {
            val order = field.compare(first, second)
            if (order != 0) return order
        }
        return 0
    }
}

internal class DerivedTable(columns: List<Column>, budget: Budget) :
    Table(columns, TupleColumns(columns), budget) {
    private var seen: RowSet? = RowSet()

    // For one nonrecursive rule, the head can determine every row in the positive join.
    // Filters and scalar aggregates produce at most one answer for that combination.
    fun planProjection(rule: Rule) {
        val head = HashSet<Term>()
        for (term in rule.head.terms) {
            budget.step()
            head.add(term)
        }
        for (item in rule.body) {
            if (item !is Atom) continue
            for (term in item.terms) {
                budget.step()
                if (term == Wildcard || term is Variable && term !in head) return
            }
        }
        seen = null
    }

    fun derive(values: Values, head: IntArray) {
        tuples.append(values, head, seen, budget)
    }

    fun advance() {
        previous = visible
        visible = tuples.size
    }
}
