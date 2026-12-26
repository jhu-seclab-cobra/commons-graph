package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.serializer.DftByteArraySerializerImpl
import edu.jhu.cobra.commons.value.serializer.IValSerializer
import org.mapdb.DataInput2
import org.mapdb.DataOutput2
import org.mapdb.Serializer
import java.io.Serializable

// Design: docs/design-storage-backends.md#mapdb-records

internal class MapDbIDSerializer :
    Serializer<Int>,
    Serializable {
    public companion object {
        private const val serialVersionUID: Long = 1L
    }

    private val delegator = Serializer.BYTE_ARRAY
    private val core: IValSerializer<ByteArray> = DftByteArraySerializerImpl

    override fun isTrusted(): Boolean = delegator.isTrusted

    override fun serialize(
        out: DataOutput2,
        value: Int,
    ) {
        delegator.serialize(out, core.serialize(value = IntVal(value.toLong())))
    }

    override fun deserialize(
        input: DataInput2,
        available: Int,
    ): Int {
        val deserialized = core.deserialize(delegator.deserialize(input, available))
        return when (deserialized) {
            is IntVal -> deserialized.core.toInt()
            else -> throw IllegalArgumentException("Cannot deserialize ${deserialized::class} to Int")
        }
    }
}
