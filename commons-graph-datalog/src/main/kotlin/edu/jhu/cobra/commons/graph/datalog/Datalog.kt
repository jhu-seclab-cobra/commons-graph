package edu.jhu.cobra.commons.graph.datalog

/**
 * Returns undeclared input names in order of first use, followed by unused input outputs in request order.
 * Reads no input data.
 *
 * @param program Datalog text.
 * @param outputRelations Nonempty list of distinct requested names.
 * @throws DatalogProgramException for malformed text.
 * @throws IllegalArgumentException for an empty or repeated request.
 */
public fun getInputRelationNames(program: String, outputRelations: List<String>): List<String> =
    parse(program, outputRelations).getInputs(outputRelations).keys.toList()

/**
 * Computes the requested Relations on the calling thread, with distinct rows in lexicographic order.
 *
 * @param program Datalog text with declarations for derived Relations.
 * @param outputRelations Nonempty list of distinct names in result order.
 * @param inputRelations Source queried once for each input name.
 * @param limits Bounds on derived rows and elapsed time.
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
): List<Relation> {
    val budget = Budget(limits)
    return parse(program, outputRelations).plan(outputRelations, inputRelations, budget).evaluate()
}

internal fun Program.plan(outputs: List<String>, source: RelationSource, budget: Budget): Evaluation {
    val tables = HashMap<String, Table>()
    for ((name, line) in getInputs(outputs)) {
        val relation = source.lookupRelation(name)
        budget.checkTime()
        if (relation == null) throw DatalogProgramException("unknown relation $name", line)
        tables[name] = Table(relation.columns, relation.tuples, budget)
    }
    for ((name, columns) in declarations) tables[name] = DerivedTable(columns, budget)
    return Evaluation(getStrata(tables, outputs), outputs.map { it to tables.getValue(it) }, budget)
}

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

internal fun parse(text: String, outputs: List<String>): Program {
    require(outputs.isNotEmpty() && outputs.distinct().size == outputs.size) { "Expected distinct output names" }
    return Parser(text).parse()
}
