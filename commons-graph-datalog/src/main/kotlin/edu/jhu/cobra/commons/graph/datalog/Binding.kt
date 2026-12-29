package edu.jhu.cobra.commons.graph.datalog

// A slot has one writer per rule plan. Backtracking overwrites it before a later literal can read it.
internal class Binding(private val line: Int, private val budget: Budget) {
    private val slots = linkedMapOf<Term, Int>()

    private var size = 0
    val steps = ArrayList<Step>()

    fun slot(term: Term): Int {
        budget.step()
        return slots.getOrPut(term) { size++ }
    }

    fun requireSlot(term: Term, bound: Set<Term>): Int {
        if (term is Expression) return compile(term, bound)
        if (term !is Constant && term !in bound) throw DatalogProgramException("Unbound term $term", line)
        return slot(term)
    }

    private fun compile(expression: Expression, bound: Set<Term>): Int {
        val stack = ArrayDeque<Int>()
        for (item in expression.code) {
            budget.step()
            when (item) {
                is Term -> stack.addLast(requireSlot(item, bound))
                is Operator -> {
                    val inputs = IntArray(item.inputs.size)
                    for (i in inputs.indices.reversed()) inputs[i] = stack.removeLast()
                    val target = size++
                    steps.add(Calculation(item, inputs, target, line))
                    stack.addLast(target)
                }
            }
        }
        return stack.single()
    }

    fun initialValues(): Values {
        val values = Values(size)
        for ((term, slot) in slots) {
            budget.step()
            if (term is Constant) values.set(slot, term.value)
        }
        return values
    }
}

internal enum class Range { PREVIOUS, DELTA, VISIBLE }

// Only names mentioned in this atom can constrain a local scan.
internal fun Atom.localBindings(bound: Set<Term>, budget: Budget): MutableSet<Term> = terms.filterTo(HashSet()) {
    budget.step()
    it in bound
}

internal interface Step {
    fun first(values: Values): Boolean
}

internal class Lookup(val index: TupleIndex, val slots: IntArray)

internal class Scan(
    private val table: Table,
    atom: Atom,
    binding: Binding,
    bound: MutableSet<Term>,
    var range: Range,
    canLead: (Term) -> Boolean = { false },
) : Step {
    private var pinned: BooleanArray? = null

    fun pinWrites(slots: BooleanArray) {
        for (slot in writeSlots) {
            table.budget.step()
            slots[slot] = true
        }
    }

    private val checkColumns: Array<Vector>
    private val checkSlots: IntArray
    private val writeColumns: Array<Vector>
    private val writeSlots: IntArray
    private val ordinary: Lookup?
    private val deltaKeys: List<Lookup>
    private var lookup: Lookup?
    private val isExact: Boolean
    private var position = -1
    private var groupKey = -1
    private var end = 0

    init {
        val known = atom.terms.indices.filter {
            table.budget.step()
            atom.terms[it] is Constant || atom.terms[it] in bound
        }
        ordinary = if (known.isEmpty() || range == Range.DELTA) null else {
            Lookup(table.getIndex(known, atom), IntArray(known.size) { binding.slot(atom.terms[known[it]]) })
        }
        lookup = ordinary
        val writes = ArrayList<Int>()
        val checks = ArrayList<Int>()
        for ((column, term) in atom.terms.withIndex()) {
            table.budget.step()
            if (term == Wildcard) continue
            if (term !is Constant && bound.add(term)) writes.add(column) else checks.add(column)
        }
        checkColumns = Array(checks.size) { table.tuples.fields[checks[it]] }
        checkSlots = IntArray(checks.size) { binding.slot(atom.terms[checks[it]]) }
        isExact = ordinary?.index?.isDense == true && checks.size == known.size
        writeColumns = Array(writes.size) { table.tuples.fields[writes[it]] }
        writeSlots = IntArray(writes.size) { binding.slot(atom.terms[writes[it]]) }
        // One alternative per written column keeps plan space linear across all possible rotations.
        deltaKeys = writes.mapIndexedNotNull { i, column ->
            table.budget.step()
            if (!canLead(atom.terms[column])) return@mapIndexedNotNull null
            Lookup(table.getIndex(listOf(column), atom), intArrayOf(writeSlots[i]))
        }
    }

    fun selectKey(slots: BooleanArray?) {
        pinned = slots
        lookup = if (slots == null) ordinary else deltaKeys.firstOrNull {
            table.budget.step()
            slots[it.slots[0]]
        } ?: ordinary
    }

    var matchedPosition: Int = 0
        private set

    val groupCapacity: Int get() = ordinary?.index?.groupCapacity ?: 1

    // Aggregate inputs are complete before this plan runs. Without a key the whole input is one group.
    fun selectGroup(values: Values): Int {
        table.budget.step()
        end = table.visible
        if (end == 0) return -1
        val group = ordinary?.index?.findGroup(values, ordinary.slots) ?: 0
        if (group < 0) return -1
        groupKey = group
        position = ordinary?.index?.firstInGroup(group) ?: 0
        return if (position < 0) -1 else group
    }

    // An exact group has no local equalities to check. Its operands read the columns directly.
    inline fun forEachInGroup(values: Values, consume: (Int) -> Unit) {
        if (!isExact) {
            while (next(values)) consume(matchedPosition)
            return
        }
        val chain = checkNotNull(ordinary).index
        table.visitTuple()
        consume(position)
        var current = chain.secondInGroup(groupKey)
        while (current >= 0) {
            table.visitTuple()
            val tuplePosition = current
            current = chain.next(current)
            consume(tuplePosition)
        }
    }

    override fun first(values: Values): Boolean {
        val key = lookup
        end = if (range == Range.PREVIOUS) table.previous else table.visible
        if (end == 0) {
            table.budget.step()
            return false
        }
        position = when {
            range == Range.DELTA -> table.previous
            key != null -> key.index.first(values, key.slots)
            else -> 0
        }
        if (position < 0) table.budget.step()
        return next(values)
    }

    fun next(values: Values): Boolean {
        while (position >= 0) {
            val current = position
            position = lookup?.index?.next(current) ?: if (current + 1 < end) current + 1 else -1
            if (current >= end) {
                table.budget.step()
                continue
            }
            table.visitTuple()
            matchedPosition = current
            if (match(current, values)) return true
        }
        return false
    }

    // Only dense groups support the shortcut for the first two tuples. Repeated variables still need checking.
    private fun match(tuplePosition: Int, values: Values): Boolean {
        for (i in writeColumns.indices) {
            val slot = writeSlots[i]
            if (pinned?.get(slot) == true && !writeColumns[i].matches(tuplePosition, values, slot)) return false
            writeColumns[i].bind(tuplePosition, values, slot)
        }
        if (isExact && lookup === ordinary) return true
        for (i in checkColumns.indices) if (!checkColumns[i].matches(tuplePosition, values, checkSlots[i])) return false
        return true
    }
}
