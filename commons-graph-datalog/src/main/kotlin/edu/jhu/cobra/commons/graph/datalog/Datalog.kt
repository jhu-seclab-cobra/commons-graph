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
    val parsed = parse(program, outputRelations)
    val tables = HashMap<String, Table>()
    for ((name, line) in parsed.getInputs(outputRelations)) {
        val relation = inputRelations.lookupRelation(name)
        budget.checkTime()
        if (relation == null) throw DatalogProgramException("unknown relation $name", line)
        tables[name] = Table(relation.columns, relation.tuples, budget)
    }
    for ((name, columns) in parsed.declarations) tables[name] = DerivedTable(columns, budget)
    for (stratum in parsed.getStrata(tables)) stratum.evaluate()
    val result = outputRelations.map { tables.getValue(it).toRelation(it) }
    budget.checkTime()
    return result
}

private fun parse(text: String, outputs: List<String>): Program {
    require(outputs.isNotEmpty() && outputs.distinct().size == outputs.size) { "Expected distinct output names" }
    return Parser(text).parse()
}
