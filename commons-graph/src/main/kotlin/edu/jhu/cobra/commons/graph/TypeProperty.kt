package edu.jhu.cobra.commons.graph

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.strVal

// Design: docs/design-edge-type-property.md#typeproperty

/**
 * One stored enum field shared by reads and scoped writes. [default] must be an enum constant.
 * [validate] checks each receiver. Supply [groupOf] for an Edge type constrained by its tag.
 */
public class TypeProperty<X : IEntity, T : IEntity.Type>(
    private val key: String,
    private val default: T,
    private val malformed: ((IValue) -> T)? = null,
    private val validate: (X) -> Unit = {},
    private val groupOf: ((String) -> String)? = null,
) {
    private val constants: Map<String, T>

    init {
        require(default is Enum<*>) { "A type property requires an enum default" }
        @Suppress("UNCHECKED_CAST")
        constants = EntityTypeTables.constantsByName(default.declaringJavaClass as Class<T>)
    }

    /** Reads [entity]'s field, using the default for absence and [malformed] for an invalid stored value. */
    public fun get(entity: X): T {
        validate(entity)
        val stored = entity[key] ?: return default
        if (stored is StrVal) constants[stored.core]?.let { return it }
        return malformed?.invoke(stored) ?: default
    }

    /** Stores [value] on [entity]. Rejects a foreign enum constant or mismatched Edge type. */
    context(scope: GraphWrite<*>)
    public fun set(entity: X, value: T) {
        scope.checkWrite()
        validate(entity)
        require(constants[value.name] === value) { "Unexpected value $value for $key" }
        if (groupOf != null) {
            require(entity is AbcEdge) { "A tag group requires an Edge" }
            entity.setEdgeType(key, value, default, groupOf)
        } else if ((entity[key] as? StrVal)?.core != value.name) {
            entity[key] = value.name.strVal
        }
    }
}
