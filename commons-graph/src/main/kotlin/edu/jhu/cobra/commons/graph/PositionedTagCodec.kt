package edu.jhu.cobra.commons.graph

// Design: docs/design-positioned-tag-codec.md#positionedtagcodec

private const val DECIMAL_BASE = 10

/**
 * Formats [text] as its decimal character length, a colon and [text], so a reader can slice [text] without inspecting
 * colons inside it.
 */
public fun writeLengthPrefixed(text: String): String = "${text.length}:$text"

/**
 * Reads a length-prefixed component from [text] starting at [offset]: a decimal non-negative length, a colon, then that
 * many characters, which stay opaque even when they contain a colon. Returns the component and the offset immediately
 * after it, or null when [offset] is out of bounds, the colon or length is missing, the length is not a non-negative
 * decimal integer that fits an `Int`, is below [minimumLength], or exceeds the remaining text after the colon.
 */
public fun readLengthPrefixed(
    text: String,
    offset: Int = 0,
    minimumLength: Int = 0,
): Pair<String, Int>? {
    if (offset < 0 || offset >= text.length) return null
    val colon = text.indexOf(':', offset)
    val length = if (colon > offset) parseDecimalLength(text, offset, colon) else null
    val start = colon + 1
    return if (length != null && length >= minimumLength && length <= text.length - start) {
        text.substring(start, start + length) to start + length
    } else {
        null
    }
}

/**
 * Codec for the endpoint text of a positioned edge tag: empty text for no endpoint, [singlePrefix] followed by one
 * [NodeID], or [pairPrefix] followed by a length-prefixed first [NodeID] (`<decimal length>:<first>`) and a nonempty
 * second [NodeID].
 *
 * The caller owns the prefixes and the decision which endpoint forms exist; the codec owns length framing and
 * splitting.
 *
 * @param singlePrefix Nonempty prefix of a single-endpoint form.
 * @param pairPrefix Nonempty prefix of a two-endpoint form, prefix-free with [singlePrefix].
 */
public class PositionedTagCodec(
    private val singlePrefix: String,
    private val pairPrefix: String,
) {
    init {
        require(singlePrefix.isNotEmpty() && pairPrefix.isNotEmpty()) {
            "Endpoint prefixes must not be empty"
        }
        require(!singlePrefix.startsWith(pairPrefix) && !pairPrefix.startsWith(singlePrefix)) {
            "Endpoint prefixes must be prefix-free: '$singlePrefix' and '$pairPrefix'"
        }
    }

    /** Encoded text of the no-endpoint form. */
    public val empty: String = ""

    /** Encodes one endpoint [node] with [singlePrefix]. */
    public fun encodeSingle(node: NodeID): String = "$singlePrefix$node"

    /** Encodes two endpoints, length-framing [first] before [second] under [pairPrefix]. */
    public fun encodePair(
        first: NodeID,
        second: NodeID,
    ): String = "$pairPrefix${first.length}:$first$second"

    /**
     * Decodes [text] into its endpoint node IDs: `[]` for empty text, `[id]` after [singlePrefix], and
     * `[first, second]` after [pairPrefix] where `first` has length at least 1 and `second` is the nonempty remainder.
     *
     * @param text The encoded endpoint text.
     * @param errorPrefix Leading text of the exception message (`"$errorPrefix: $text"`).
     * @return The endpoint node IDs in order.
     * @throws IllegalStateException When [text] has an unknown form, an empty single ID, a malformed or too-short
     *   length prefix, or an empty second ID.
     */
    public fun decode(
        text: String,
        errorPrefix: String = "Malformed endpoint text",
    ): List<NodeID> =
        when {
            text.isEmpty() -> emptyList()
            text.startsWith(singlePrefix) -> decodeSingle(text, errorPrefix)
            text.startsWith(pairPrefix) -> decodePair(text, errorPrefix)
            else -> error("$errorPrefix: $text")
        }

    private fun decodeSingle(
        text: String,
        errorPrefix: String,
    ): List<NodeID> {
        check(text.length > singlePrefix.length) { "$errorPrefix: $text" }
        return listOf(text.substring(singlePrefix.length))
    }

    private fun decodePair(
        text: String,
        errorPrefix: String,
    ): List<NodeID> {
        val offset = pairPrefix.length
        val colon = text.indexOf(':', offset)
        val length = if (colon > offset) parseDecimalLength(text, offset, colon) else null
        val start = colon + 1
        check(length != null && length >= 1 && length < text.length - start) { "$errorPrefix: $text" }
        val split = start + length
        return listOf(text.substring(start, split), text.substring(split))
    }
}

private fun parseDecimalLength(
    text: String,
    start: Int,
    end: Int,
): Int? {
    if (start >= end) return null
    var value = 0
    for (index in start until end) {
        val digit = text[index] - '0'
        if (digit !in 0..9) return null
        if (value > (Int.MAX_VALUE - digit) / DECIMAL_BASE) return null
        value = value * DECIMAL_BASE + digit
    }
    return value
}
