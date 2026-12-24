package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-observed-images.md#design-overview

/**
 * The node image of storage row [id]: [found] when it gives one, otherwise [read] after the buffer that allocated the
 * row is reported, so the identity is observed before the caller reads the fixed image.
 *
 * @param id The storage row of the node.
 * @param found Looks the image up without a storage read; null when there is none.
 * @param read Reads the image from the storage; runs at most once.
 */
public inline fun <I : Any> ObservedReads.lookupNode(
    id: Int,
    found: () -> I?,
    read: () -> I,
): I {
    found()?.let { return it }
    identity(id)
    return read()
}

/**
 * The contents of edge [id] as an image of the edge: the structure is read first, and a tag [acceptTag] refuses gives
 * no image and no further read. Both endpoints are observed before either is resolved, then the contents are read once
 * into a mutable map without the keys [reserved].
 *
 * @param E The type that names an endpoint in the image.
 * @param I The type of the image.
 * @param id The storage row of the edge.
 * @param acceptTag Whether the caller owns edges of the tag.
 * @param reserved The property keys left out of the contents.
 * @param resolveSource Names the source endpoint from its storage row.
 * @param resolveTarget Names the target endpoint from its storage row.
 * @param image Builds the image from the endpoints, the tag and the contents; the caller owns the map.
 * @return The image, or null when [acceptTag] refuses the tag.
 */
public inline fun <E, I : Any> ObservedReads.captureEdge(
    id: Int,
    acceptTag: (String) -> Boolean,
    reserved: Set<String>,
    resolveSource: (Int) -> E,
    resolveTarget: (Int) -> E,
    image: (source: E, target: E, tag: String, contents: MutableMap<String, PropertyValue>) -> I,
): I? {
    val (src, dst, tag) = edgeStructure(id)
    if (!acceptTag(tag)) return null
    identity(src)
    identity(dst)
    val source = resolveSource(src)
    val target = resolveTarget(dst)
    return image(source, target, tag, edgeContents(id).withoutKeys(reserved))
}

/** A mutable copy of these contents without the keys [reserved]. */
public fun ContentMap.withoutKeys(reserved: Set<String>): MutableMap<String, PropertyValue> = filterKeys { it !in reserved }.toMutableMap()
