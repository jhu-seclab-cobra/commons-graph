package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IValue
import edu.jhu.cobra.commons.value.NullVal
import edu.jhu.cobra.commons.value.serializer.DftByteArraySerializerImpl
import edu.jhu.cobra.commons.value.serializer.IValSerializer
import org.mapdb.DataInput2
import org.mapdb.DataOutput2
import org.mapdb.Serializer
import java.io.Serializable

// Design: docs/design-storage-backends.md#mapdb-records

/**
 * MapDB [Serializer] for [T] values that delegates the byte encoding to an [IValSerializer].
 *
 * @property core The serializer between [T] values and byte arrays.
 */
public class MapDbValSerializer<T : IValue>(
    private val core: IValSerializer<ByteArray> = DftByteArraySerializerImpl,
) : Serializer<T>,
    Serializable {
    public companion object {
        private const val serialVersionUID: Long = 1L
    }

    private val delegator = Serializer.BYTE_ARRAY

    override fun isTrusted(): Boolean = true

    override fun serialize(
        out: DataOutput2,
        value: T,
    ): Unit = delegator.serialize(out, core.serialize(value = value))

    /** Decodes the stored bytes with [core]; no [NullVal] is substituted for missing data. */
    @Suppress("UNCHECKED_CAST")
    override fun deserialize(
        input: DataInput2,
        available: Int,
    ): T = core.deserialize(delegator.deserialize(input, available)) as T
}
