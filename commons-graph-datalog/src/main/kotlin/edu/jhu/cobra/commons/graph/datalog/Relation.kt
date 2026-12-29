package edu.jhu.cobra.commons.graph.datalog

/** The two column domains of a Relation. */
public enum class ColumnType {
    /** Any JVM [String]. */
    SYMBOL,

    /** A signed 64-bit [Long]. */
    NUMBER,
}

/**
 * One position in a Relation.
 *
 * @property name The column identifier, unique within its Relation.
 * @property type The required type of every value at this position.
 */
public data class Column(public val name: String, public val type: ColumnType)

internal fun isIdentifier(text: String): Boolean =
    text.isNotEmpty() && text != "_" && !text.first().isDigit() && text.all { it == '_' || it.isLetterOrDigit() }

/**
 * A named set of tuples with ordered, uniquely named columns.
 * Equality compares the name, columns and set of tuples by value, independently of tuple order.
 *
 * @property name The relation identifier.
 * @property columns The ordered schema.
 * @property tuples Distinct tuples in order of first occurrence.
 */
public class Relation internal constructor(
    public val name: String,
    data: RelationData,
) {
    public val columns: List<Column> = data.columns
    internal val tupleColumns = data.tuples
    public val tuples: List<List<Any>> = tupleColumns.asTuples()

    /**
     * Takes a snapshot of [columns] and [tuples], keeping the first occurrence of each distinct tuple.
     *
     * @throws IllegalArgumentException for invalid identifiers, repeated column names, a wrong width or type.
     */
    public constructor(name: String, columns: List<Column>, tuples: List<List<Any>>) :
        this(name, snapshot(name, columns, tuples))

    /** Compares the name, ordered schema and set of tuples by value. */
    override fun equals(other: Any?): Boolean =
        other is Relation && name == other.name && columns == other.columns &&
            tuples.size == other.tuples.size &&
            (tuples == other.tuples || tuples.toHashSet().containsAll(other.tuples))

    /** Combines schema and name with an order-independent sum of tuple hashes. */
    override fun hashCode(): Int = 31 * (31 * name.hashCode() + columns.hashCode()) + tuples.sumOf { it.hashCode() }
}

internal class RelationData(
    val columns: List<Column>,
    val tuples: TupleColumns,
)

private fun snapshot(name: String, columns: List<Column>, tuples: List<List<Any>>): RelationData {
    require(isIdentifier(name)) { "Invalid relation name $name" }
    val schema = java.util.List.copyOf(columns)
    val names = HashSet<String>()
    for (column in schema) {
        require(isIdentifier(column.name) && names.add(column.name)) { "Invalid or repeated column ${column.name}" }
    }
    val seen = TupleSet()
    val tupleColumns = TupleColumns(schema, tuples.size)
    val values = Values(schema.size)
    val slots = IntArray(schema.size) { it }
    for (tuple in tuples) {
        require(tuple.size == schema.size) { "Wrong tuple width in $name" }
        for (i in schema.indices) {
            val value = tuple[i]
            val valid = when (schema[i].type) {
                ColumnType.SYMBOL -> value is String
                ColumnType.NUMBER -> value is Long
            }
            require(valid) { "Wrong type for $name.${schema[i].name}" }
            values.set(i, value)
        }
        tupleColumns.append(values, slots, seen)
    }
    return RelationData(schema, tupleColumns)
}

/** Supplies named input Relations for one evaluation. */
public fun interface RelationSource {
    /** Returns the Relation named [name], or null if the name is unknown. */
    public fun lookupRelation(name: String): Relation?

    /** Factories for sources whose inputs are already available. */
    public companion object {
        /**
         * Returns a source over [relations] indexed by name.
         *
         * @throws IllegalArgumentException if two Relations have the same name, even when equal.
         */
        @JvmStatic
        public fun of(relations: List<Relation>): RelationSource {
            val byName = HashMap<String, Relation>()
            for (relation in relations) {
                require(byName.put(relation.name, relation) == null) { "Repeated relation ${relation.name}" }
            }
            return RelationSource(byName::get)
        }
    }
}
