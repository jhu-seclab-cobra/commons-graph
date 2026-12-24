package edu.jhu.cobra.commons.graph

// Design: docs/design-qualified-keys.md#qualifiedtags

/**
 * The tags whose key text ends in a qualifier: [separator] followed by exactly [width] characters. A tag that [accepts]
 * rejects holds no qualifier and is its own base.
 *
 * The caller owns the separator, the width, the test that tells which tags carry a qualifier and the key type; this
 * class owns joining, splitting and the offset check.
 *
 * @param separator The character before the qualifier.
 * @param width The qualifier length in characters.
 * @param accepts Whether a tag carries a qualifier; called once per [baseOf] and once per [qualifierOf].
 */
public class QualifiedTags(
    private val separator: Char,
    private val width: Int,
    private val accepts: (String) -> Boolean,
) {
    init {
        require(width >= 0) { "Qualifier width must not be negative: $width" }
    }

    /**
     * The key text [base] followed by [separator] and [qualifier].
     *
     * @throws IllegalArgumentException when [qualifier] does not have [width] characters.
     */
    public fun qualify(
        base: String,
        qualifier: String,
    ): String {
        require(qualifier.length == width) { "Qualifier must have $width characters: $qualifier" }
        return base + separator + qualifier
    }

    /**
     * The key text of [tag] without its qualifier; [tag] itself when [accepts] rejects it.
     *
     * @throws IllegalStateException when [accepts] accepts [tag] and it has no nonempty base followed by [separator]
     *   at offset `length - width - 1`.
     */
    public fun baseOf(tag: String): String = if (accepts(tag)) tag.substring(0, separatorOffset(tag)) else tag

    /**
     * The qualifier of [tag], or null when [accepts] rejects it.
     *
     * @throws IllegalStateException when [accepts] accepts [tag] and it has no nonempty base followed by [separator]
     *   at offset `length - width - 1`.
     */
    public fun qualifierOf(tag: String): String? = if (accepts(tag)) tag.substring(separatorOffset(tag) + 1) else null

    /**
     * The key of [tag] with its base key replaced by [rename] of it, and for a tag that carries a qualifier, that
     * renamed key joined to the same qualifier by [qualify].
     *
     * @param keyOf The key of a base key text.
     * @param rename The new base key; it sees the base only, never the qualifier.
     * @param qualify Joins the renamed key and the qualifier, and may reject either.
     * @throws IllegalStateException as [baseOf].
     */
    public inline fun <K> renamed(
        tag: String,
        keyOf: (String) -> K,
        rename: (K) -> K,
        qualify: (K, String) -> K,
    ): K {
        val renamed = rename(keyOf(baseOf(tag)))
        val qualifier = qualifierOf(tag) ?: return renamed
        return qualify(renamed, qualifier)
    }

    private fun separatorOffset(tag: String): Int {
        val offset = tag.length - width - 1
        check(offset > 0 && tag[offset] == separator) { "Tag has no '$separator' before its qualifier: $tag" }
        return offset
    }
}
