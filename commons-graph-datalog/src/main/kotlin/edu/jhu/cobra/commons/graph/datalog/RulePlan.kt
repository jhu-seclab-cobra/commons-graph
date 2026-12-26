package edu.jhu.cobra.commons.graph.datalog

// Each recursive occurrence has its ordinary scan and a scan that can lead its positive atoms.
private class Occurrence(
    val table: DerivedTable,
    val start: Int,
    val position: Int,
    val ordinary: Scan,
    val delta: Scan,
)

internal class RulePlan(
    rule: Rule,
    tables: Map<String, Table>,
    private val output: DerivedTable,
    members: Map<String, DerivedTable>,
) {
    private val groups = HashMap<GroupKey, AggregateGroup>()
    private val occurrences = ArrayList<Occurrence>()
    private val steps: Array<Step>
    private val previousScan: IntArray
    private val values: Values
    private val head: IntArray
    private val pinned: BooleanArray

    val isRecursive: Boolean get() = occurrences.isNotEmpty()

    init {
        val binding = Binding(rule.head.line, output.budget)
        val bound = HashSet<Term>()
        val run = ArrayList<Atom>()
        for (item in rule.body) {
            output.budget.step()
            if (item is Atom) {
                run.add(item)
                continue
            }
            compileAtoms(run, members, tables, binding, bound)
            run.clear()
            binding.steps.add(compile(item, tables, binding, bound, rule.head.line))
        }
        compileAtoms(run, members, tables, binding, bound)
        head = IntArray(rule.head.terms.size) { binding.requireSlot(rule.head.terms[it], bound) }
        steps = binding.steps.toTypedArray()
        occurrences.singleOrNull()?.let { steps[it.start] = it.delta }
        // Only scans can offer another row. A delta rotation permutes scans within the same positions.
        var last = -1
        previousScan = IntArray(steps.size + 1) { depth ->
            output.budget.step()
            if (depth > 0 && steps[depth - 1] is Scan) last = depth - 1
            last
        }
        values = binding.initialValues()
        pinned = BooleanArray(values.numbers.size)
    }

    // Keep recursive positions in source order. Moving them ahead of fixed inputs lets the latter use indexes.
    private fun compileAtoms(
        atoms: List<Atom>,
        members: Map<String, DerivedTable>,
        tables: Map<String, Table>,
        binding: Binding,
        bound: MutableSet<Term>,
    ) {
        if (atoms.isEmpty()) return
        val start = binding.steps.size
        val recursive = atoms.filter { it.name in members }
        val leaders = recursive.map { atom ->
            output.budget.step()
            Scan(members.getValue(atom.name), atom, binding, atom.localBindings(bound, output.budget), Range.DELTA)
        }
        for ((index, atom) in recursive.withIndex()) {
            val input = members.getValue(atom.name)
            val ordinary = Scan(input, atom, binding, bound, Range.VISIBLE)
            occurrences.add(Occurrence(input, start, binding.steps.size, ordinary, leaders[index]))
            binding.steps.add(ordinary)
        }
        for (atom in atoms) {
            output.budget.step()
            if (atom.name in members) continue
            binding.steps.add(Scan(tables.getValue(atom.name), atom, binding, bound, Range.VISIBLE))
        }
    }

    private fun compile(
        item: Literal,
        tables: Map<String, Table>,
        binding: Binding,
        bound: MutableSet<Term>,
        line: Int,
    ): Step = when (item) {
        is Atom -> error("Expected a non-atom")
        is Negation -> Absence(Scan(tables.getValue(item.atom.name), item.atom, binding, bound, Range.VISIBLE))
        is Comparison -> comparisonStep(item, binding, bound)
        is Aggregate -> {
            val key = GroupKey.from(item.atom, bound, output.budget)
            val group = groups.getOrPut(key) {
                AggregateGroup(item.atom.copy(terms = key.terms), tables.getValue(item.atom.name), binding, bound)
            }
            group.add(item, binding, bound, line)
        }
    }

    fun applyDeltas() {
        for (index in occurrences.indices) {
            val selected = occurrences[index]
            if (selected.table.previous == selected.table.visible) continue
            if (occurrences.size > 1) select(selected)
            apply()
        }
    }

    // Rotate only within the positive atoms. Earlier scans must test slots written by the leading delta.
    private fun select(selected: Occurrence) {
        pinned.fill(false)
        selected.delta.pinWrites(pinned)
        for (occurrence in occurrences) {
            output.budget.step()
            if (occurrence === selected) {
                steps[selected.start] = selected.delta
                continue
            }
            val earlier = occurrence.position < selected.position
            val shifted = earlier && occurrence.start == selected.start
            occurrence.ordinary.range = if (earlier) Range.PREVIOUS else Range.VISIBLE
            occurrence.ordinary.pinned = if (shifted) pinned else null
            steps[if (shifted) occurrence.position + 1 else occurrence.position] = occurrence.ordinary
        }
    }

    fun apply() {
        output.budget.checkTime()
        var depth = 0
        while (depth >= 0) {
            if (depth == steps.size) {
                output.derive(values, head)
            } else if (steps[depth].first(values)) {
                depth++
                continue
            }
            depth = previousScan[depth]
            while (depth >= 0 && !(steps[depth] as Scan).next(values)) depth = previousScan[depth]
            if (depth >= 0) depth++
        }
    }
}
