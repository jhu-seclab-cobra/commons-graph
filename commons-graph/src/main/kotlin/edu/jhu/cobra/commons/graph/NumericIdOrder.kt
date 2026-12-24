package edu.jhu.cobra.commons.graph

// Design: docs/design-numeric-id-order.md#numericidorderseparator-char--_-comparatorstring

/**
 * An order of ID texts that compares, in turn, the text before the first [separator] (the prefix), the text after the
 * last [separator] read as a [Long] (a text that is not a [Long] counts as [Long.MAX_VALUE]) and the whole text.
 * A text with no [separator] is its own prefix and its own number text.
 *
 * With the separator `_`, `AST_9` comes before `AST_10`, and `AST_10` before `AST_x`. The number is parsed at each
 * comparison; the cost is one prefix split and one parse for each side.
 *
 * @param separator The character that ends the prefix and starts the number text.
 */
public fun numericIdOrder(separator: Char = '_'): Comparator<String> =
    compareBy(
        { it.substringBefore(separator) },
        { it.substringAfterLast(separator).toLongOrNull() ?: Long.MAX_VALUE },
        { it },
    )
