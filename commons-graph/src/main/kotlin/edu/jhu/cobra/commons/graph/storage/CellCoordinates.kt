package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-cell-address.md#cellcoordinates

/**
 * Property names made of a [prefix] and length-prefixed text components, the stored form of a cell address.
 *
 * A component is its decimal length, a colon and that many characters, which stay opaque even where they contain a
 * colon. The canonical name of components is the prefix followed by each component in order. [decode] accepts a name
 * only when the whole name is consumed and the canonical name of the components it read equals the name;
 * [decodeWithIdentifier] reads one component and takes the rest of the name as an identifier.
 *
 * @param prefix The leading text of every name of the family; the caller checks that a name starts with it.
 */
public class CellCoordinates(
    private val prefix: String,
) {
    /** The canonical name of [components]. */
    public fun encode(vararg components: String): String =
        buildString {
            append(prefix)
            for (component in components) append(component.length).append(':').append(component)
        }

    /**
     * The [count] components of [name], each read once and the name encoded once.
     *
     * @throws IllegalArgumentException with the message "Invalid cell coordinate length" when a component has no
     *   colon, a length that is not a decimal integer, or a length beyond the end of the name; with [framing] when
     *   text remains after the last component or the name differs from the canonical name of the components.
     */
    public fun decode(
        name: String,
        count: Int,
        framing: String,
    ): List<String> {
        var offset = prefix.length
        val components =
            List(count) {
                val component = readLengthPrefixed(name, offset)
                require(component != null) { "Invalid cell coordinate length" }
                offset = component.second
                component.first
            }
        require(offset == name.length && encode(*components.toTypedArray()) == name) { framing }
        return components
    }

    /**
     * The component of [name] and the identifier after it. The name is not compared with its canonical name, as the
     * identifier is the rest of the name.
     *
     * @throws IllegalStateException with [malformed] when the component is unreadable or the identifier is empty.
     */
    public fun decodeWithIdentifier(
        name: String,
        malformed: String,
    ): Pair<String, String> {
        val component = readLengthPrefixed(name, prefix.length)
        check(component != null && component.second < name.length) { malformed }
        return component.first to name.substring(component.second)
    }
}

// The component at offset and the offset after it, or null when the length is missing, not a decimal integer, or past
// the end of the text; the span is checked before it is sliced.
private fun readLengthPrefixed(
    text: String,
    offset: Int,
): Pair<String, Int>? {
    val colon = text.indexOf(':', offset)
    val length = if (colon > offset) text.substring(offset, colon).toIntOrNull() else null
    val start = colon + 1
    return if (length != null && length >= 0 && length <= text.length - start) {
        text.substring(start, start + length) to start + length
    } else {
        null
    }
}
