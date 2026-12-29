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
    private val sourceOrder: List<Step>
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
        sourceOrder = binding.steps
        steps = sourceOrder.toTypedArray()
        // Only scans can supply another tuple. A delta rotation permutes scans within the same positions.
        var last = -1
        previousScan = IntArray(steps.size + 1) { depth ->
            output.budget.step()
            if (depth > 0 && steps[depth - 1] is Scan) last = depth - 1
            last
        }
        values = binding.initialValues()
        pinned = BooleanArray(values.numbers.size)
        occurrences.singleOrNull()?.let(::select)
    }

    // A leading delta sees the bindings at the start of this run. Ordinary scans see their source prefix.
    private fun compileAtoms(
        atoms: List<Atom>,
        members: Map<String, DerivedTable>,
        tables: Map<String, Table>,
        binding: Binding,
        bound: MutableSet<Term>,
    ) {
        if (atoms.isEmpty()) return
        val start = binding.steps.size
        val lastDelta = HashMap<Term, Int>()
        val leaders = atoms.mapIndexed { position, atom ->
            output.budget.step()
            val input = members[atom.name] ?: return@mapIndexed null
            for (term in atom.terms) {
                output.budget.step()
                if (term is Variable) lastDelta[term] = position
            }
            Scan(input, atom, binding, atom.localBindings(bound, output.budget), Range.DELTA)
        }
        for ((position, atom) in atoms.withIndex()) {
            output.budget.step()
            val ordinary = Scan(tables.getValue(atom.name), atom, binding, bound, Range.VISIBLE) { term ->
                (lastDelta[term] ?: -1) > position
            }
            binding.steps.add(ordinary)
            val delta = leaders[position] ?: continue
            occurrences.add(Occurrence(members.getValue(atom.name), start, start + position, ordinary, delta))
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

    // Earlier recursive ranges follow source order even when their scans move behind the delta.
    private fun select(selected: Occurrence) {
        pinned.fill(false)
        selected.delta.pinWrites(pinned)
        for (occurrence in occurrences) {
            output.budget.step()
            occurrence.ordinary.range = if (occurrence.position < selected.position) Range.PREVIOUS else Range.VISIBLE
        }
        for (position in sourceOrder.indices) {
            output.budget.step()
            val scan = sourceOrder[position] as? Scan ?: continue
            val shifted = position in selected.start..<selected.position
            scan.selectKey(if (shifted) pinned else null)
            if (position != selected.position) steps[if (shifted) position + 1 else position] = scan
        }
        steps[selected.start] = selected.delta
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
