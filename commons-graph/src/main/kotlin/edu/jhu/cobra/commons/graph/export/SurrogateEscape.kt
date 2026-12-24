package edu.jhu.cobra.commons.graph.export

import edu.jhu.cobra.commons.value.hasSurrogatePairAt

// Design: docs/design-export-records.md#surrogate-escape

/**
 * Escapes each unpaired surrogate unit of this JSON text as `\uXXXX` with four lowercase hexadecimal digits, which a
 * JSON reader reads back as the same unit, so that a UTF-8 writer accepts the text. The two units of a surrogate
 * pair stay raw, and the writer encodes the pair as the UTF-8 of its character.
 *
 * The text must be JSON: an unpaired surrogate unit occurs in JSON text only inside a string, where the escape is
 * valid. A text without an unpaired unit is returned as it is. The scan reads each unit once.
 *
 * @return the text with every unpaired surrogate unit escaped
 */
public fun String.escapeUnpairedSurrogates(): String {
    var hit = indexOfUnpairedSurrogate(0)
    if (hit < 0) return this
    val escaped = StringBuilder(length + ESCAPE_GROWTH)
    var runStart = 0
    while (hit >= 0) {
        escaped.append(this, runStart, hit).append("\\u").append(Integer.toHexString(this[hit].code))
        runStart = hit + 1
        hit = indexOfUnpairedSurrogate(runStart)
    }
    return escaped.append(this, runStart, length).toString()
}

// The index of the first surrogate unit at or after [from] that is not half of a pair, or -1.
private fun String.indexOfUnpairedSurrogate(from: Int): Int {
    var index = from
    while (index < length) {
        if (hasSurrogatePairAt(index)) {
            index += 2
        } else if (this[index].isSurrogate()) {
            return index
        } else {
            index++
        }
    }
    return -1
}

// The escape `\uXXXX` takes six characters in place of the one unit.
private const val ESCAPE_GROWTH = 5
