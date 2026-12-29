package edu.jhu.cobra.commons.graph.datalog

/**
 * Parses a Datalog program without consulting a source.
 *
 * @param program Datalog text.
 * @param outputRelations Nonempty list of distinct requested names.
 * @return Undeclared names in first-use order, then output-only inputs in request order, each once.
 * @throws DatalogProgramException for malformed text.
 * @throws IllegalArgumentException for an empty or repeated request.
 */
public fun getInputRelationNames(program: String, outputRelations: List<String>): List<String> {
    val outputs = outputRelations.toList()
    return parse(program, outputs).getInputs(outputs).keys.toList()
}

/**
 * Computes the requested Relations on the calling thread, with distinct tuples in lexicographic order.
 *
 * @param program Datalog text with declarations for derived Relations.
 * @param outputRelations Nonempty list of distinct names in result order.
 * @param inputRelations Source queried once per name in [getInputRelationNames] order. Its exceptions propagate.
 * @param limits Bounds on derived tuples and elapsed time.
 * @return One Relation per requested name.
 * @throws IllegalArgumentException for an empty or repeated request.
 * @throws DatalogProgramException for invalid rules or unknown inputs.
 * @throws DatalogLimitExceededException if a bound is exceeded.
 * @throws InterruptedException when the calling thread is interrupted.
 */
@Throws(InterruptedException::class)
public fun evaluateDatalog(
    program: String,
    outputRelations: List<String>,
    inputRelations: RelationSource,
    limits: DatalogLimits = DatalogLimits(),
): List<Relation> = evaluateDatalog(program, outputRelations, inputRelations, limits, System::nanoTime)

internal fun evaluateDatalog(
    program: CharSequence,
    outputRelations: List<String>,
    inputRelations: RelationSource,
    limits: DatalogLimits,
    clock: () -> Long,
): List<Relation> {
    val budget = Budget(limits, clock)
    val outputs = outputRelations.toList()
    val parsed = parse(program, outputs)
    val tables = parsed.check(outputs, inputRelations, budget)
    return parsed.plan(outputs, tables, budget).evaluate()
}

internal fun Program.check(outputs: List<String>, source: RelationSource, budget: Budget): Map<String, Table> {
    val tables = HashMap<String, Table>()
    for ((name, line) in getInputs(outputs)) {
        val relation = source.lookupRelation(name)
        budget.checkTime()
        if (relation == null) throw DatalogProgramException("unknown relation $name", line)
        tables[name] = Table(relation.columns, relation.tupleColumns, budget)
    }
    for ((name, columns) in declarations) tables[name] = DerivedTable(columns, budget)
    for (rule in rules) RuleCheck(tables, rule.head.line).check(rule)
    return tables
}

internal fun Program.plan(outputs: List<String>, tables: Map<String, Table>, budget: Budget): Evaluation =
    Evaluation(getStrata(tables, outputs, budget), outputs.map { it to tables.getValue(it) }, budget)

internal class Evaluation(
    private val strata: List<Stratum>,
    private val outputs: List<Pair<String, Table>>,
    private val budget: Budget,
) {
    fun evaluate(): List<Relation> {
        for (stratum in strata) stratum.evaluate()
        val result = outputs.map { (name, table) -> table.toRelation(name) }
        budget.checkTime()
        return result
    }
}

internal fun parse(text: CharSequence, outputs: List<String>): Program {
    require(outputs.isNotEmpty() && outputs.distinct().size == outputs.size) { "Expected distinct output names" }
    return Parser(text).parse()
}
