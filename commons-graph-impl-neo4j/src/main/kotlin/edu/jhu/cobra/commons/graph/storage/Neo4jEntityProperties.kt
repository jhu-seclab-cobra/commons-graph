package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.graph.InvalidPropNameException
import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.serializer.DftByteArraySerializerImpl
import org.neo4j.graphdb.Entity

// Design: docs/design-storage-backends.md#neo4j-graph-schema

// Names owned by the storage schema (Neo4jSchema.kt); user properties never collide with them.
private val RESERVED_PROPS = setOf(META_ID, SID, TAG)

private fun Entity.setProp(
    name: String,
    value: IValue,
) = setProperty(name, DftByteArraySerializerImpl.serialize(value))

private inline fun <reified T : IValue> Entity.getProp(byName: String): T? =
    (getProperty(byName, null) as? ByteArray)?.let(DftByteArraySerializerImpl::deserialize) as? T

internal val Entity.keys: Collection<String>
    get() =
        this.propertyKeys.filter { it !in RESERVED_PROPS }.distinct()

internal operator fun Entity.set(
    byName: String,
    newVal: IValue,
): Unit = if (byName in RESERVED_PROPS) throw InvalidPropNameException(byName, null) else this.setProp(byName, newVal)

internal operator fun Entity.get(byName: String): IValue? =
    if (byName in RESERVED_PROPS) throw InvalidPropNameException(byName, null) else getProp(byName)

/** Snapshots all non-reserved properties of this entity as a name-to-value map. */
internal fun Entity.propertyEntries(): Map<String, IValue> =
    keys.associateWith { name ->
        requireNotNull(this[name]) { "Property '$name' has corrupted data" }
    }
