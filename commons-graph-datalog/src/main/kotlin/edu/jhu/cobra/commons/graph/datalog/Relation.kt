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
 * A named set of rows with ordered, uniquely named columns.
 * Equality compares the name, columns and set of rows by value, independently of row order.
 *
 * @property name The relation identifier.
 * @property columns The ordered schema.
 * @property rows The first occurrence of each distinct row in encounter order.
 */
public class Relation internal constructor(
    public val name: String,
    data: RelationData,
) {
    public val columns: List<Column> = data.columns
    internal val tuples = data.tuples
    public val rows: List<List<Any>> = data.rows

    /**
     * Takes a snapshot of [columns] and [rows], retaining each equal row once.
     *
     * @throws IllegalArgumentException for invalid identifiers, repeated column names, a wrong width or type.
     */
    public constructor(name: String, columns: List<Column>, rows: List<List<Any>>) :
        this(name, snapshot(name, columns, rows))

    /** Compares the name, ordered schema and unordered row set by value. */
    override fun equals(other: Any?): Boolean =
        other is Relation && name == other.name && columns == other.columns &&
            rows.size == other.rows.size && (rows == other.rows || rows.toHashSet().containsAll(other.rows))

    /** Combines schema and name with an order-independent sum of row hashes. */
    override fun hashCode(): Int = 31 * (31 * name.hashCode() + columns.hashCode()) + rows.sumOf { it.hashCode() }
}

internal class RelationData(
    val columns: List<Column>,
    val tuples: TupleColumns,
    val rows: List<Row> = tuples.asRows(),
)

private fun snapshot(name: String, columns: List<Column>, rows: List<List<Any>>): RelationData {
    require(isIdentifier(name)) { "Invalid relation name $name" }
    val schema = java.util.List.copyOf(columns)
    val names = HashSet<String>()
    for (column in schema) {
        require(isIdentifier(column.name) && names.add(column.name)) { "Invalid or repeated column ${column.name}" }
    }
    val seen = RowSet()
    val tuples = TupleColumns(schema, rows.size)
    val values = Values(schema.size)
    val slots = IntArray(schema.size) { it }
    for (row in rows) {
        require(row.size == schema.size) { "Wrong row width in $name" }
        for (i in schema.indices) {
            val value = row[i]
            val valid = when (schema[i].type) {
                ColumnType.SYMBOL -> value is String
                ColumnType.NUMBER -> value is Long
            }
            require(valid) { "Wrong type for $name.${schema[i].name}" }
            values.set(i, value)
        }
        tuples.append(values, slots, seen)
    }
    return RelationData(schema, tuples)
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
