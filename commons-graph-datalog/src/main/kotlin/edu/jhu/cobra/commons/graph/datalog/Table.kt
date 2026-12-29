package edu.jhu.cobra.commons.graph.datalog

internal typealias Tuple = List<Any>

internal open class Table(
    val columns: List<Column>,
    val tuples: TupleColumns,
    val budget: Budget,
) {
    private val indexes = HashMap<List<Int>, TupleIndex>()
    var scannedTuples = 0L
        private set

    fun visitTuple() {
        budget.step()
        scannedTuples++
    }

    var visible = tuples.size
        protected set
    var previous = tuples.size
        protected set

    fun getIndex(keys: List<Int>, atom: Atom): TupleIndex {
        val index = indexes.getOrPut(keys) { TupleIndex(this, keys.toIntArray()) }
        index.register(atom)
        return index
    }

    fun toRelation(name: String): Relation {
        if (isOrdered()) return Relation(name, RelationData(columns, tuples))
        val order = Array(tuples.size) { it }
        order.sortWith(::compareTuples)
        // A later evaluation must read the same order as callers of Relation.tuples.
        val sorted = TupleColumns(columns, tuples.size)
        val values = Values(columns.size)
        val slots = IntArray(columns.size) { it }
        for (position in order) {
            budget.step()
            for (i in columns.indices) tuples.fields[i].bind(position, values, i)
            sorted.append(values, slots, seen = null)
        }
        return Relation(name, RelationData(columns, sorted))
    }

    private fun isOrdered(): Boolean {
        for (position in 1..<tuples.size) if (compareTuples(position - 1, position) > 0) return false
        return true
    }

    private fun compareTuples(first: Int, second: Int): Int {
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
    private var seen: TupleSet? = TupleSet()

    // For one nonrecursive rule, the head can determine every tuple in the positive join.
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
