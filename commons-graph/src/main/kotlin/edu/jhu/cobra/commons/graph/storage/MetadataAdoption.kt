package edu.jhu.cobra.commons.graph.storage

import edu.jhu.cobra.commons.value.IValue

// Design: docs/design-metadata-adoption.md#function-specifications

/**
 * Adopts [expected] at a missing metadata [key]. A present value must match after one [decode] call.
 * Calls [encode] only for a write, on absence or on a match with [writeOnMatch] enabled.
 * The caller excludes concurrent changes to this entry.
 *
 * @throws IllegalStateException on mismatch, with [refusal] applied to the decoded setting
 *   or to the stored value when decoding returns null.
 */
public fun <T : Any> IStorage.adoptMeta(
    key: String,
    expected: T,
    encode: (T) -> IValue,
    decode: (IValue) -> T?,
    writeOnMatch: Boolean,
    refusal: (found: Any) -> String,
): Unit {
    val stored = getMeta(key)
    if (stored != null) {
        val found = decode(stored)
        check(found == expected) { refusal(found ?: stored) }
        if (!writeOnMatch) return
    }
    setMeta(key, encode(expected))
}
