package edu.jhu.cobra.commons.graph.datalog

internal abstract class DatalogTest {
    protected val empty = RelationSource.of(emptyList())

    protected fun program(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("$name.dl")).bufferedReader(Charsets.UTF_8).use { it.readText() }

    protected fun rows(text: String, source: RelationSource = empty): List<List<Any>> =
        evaluateDatalog(text, listOf("result"), source).single().rows
}
