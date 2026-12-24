package edu.jhu.cobra.commons.graph.algorithm

// Design: docs/design-closures.md#foreachmemberleafroots-iterablev-keyof-v---k-members-v---listv-leaf-v---unit

/**
 * Hands each leaf under [roots] to [leaf], walking the members of each vertex depth first with a stack.
 *
 * The walk pushes every root in order, then pops the newest vertex. A vertex whose key is already visited is
 * skipped; otherwise its key is marked and [members] is called once. A vertex with no members is a leaf and goes to
 * [leaf]; a vertex with members pushes each of them in the order [members] gives, so the last one pushed is walked
 * next. A caller that wants the members walked in the order it lists them lists them reversed.
 *
 * The walk marks visited vertices by [keyOf] and nothing else: a vertex is expanded once, so a cycle of members ends
 * and a vertex reached by two paths is expanded at its first pop. A leaf is handed over each time a new vertex is a
 * leaf, so two vertices that stand for one value both reach [leaf]; the caller decides which of them it keeps, and
 * keeps its own set of identities when that differs from the key.
 *
 * [members] may step to a different vertex instead of listing members, by returning that vertex alone; the walk does
 * not tell a member from a step.
 *
 * @param roots The vertices the walk starts from, pushed in order.
 * @param keyOf The key of a vertex; two vertices with equal keys are one vertex.
 * @param members The vertices a vertex leads to, in the order they are pushed; empty for a leaf.
 * @param leaf Receives each leaf vertex once per distinct key, in walk order.
 */
public inline fun <V, K> forEachMemberLeaf(
    roots: Iterable<V>,
    keyOf: (V) -> K,
    members: (V) -> List<V>,
    leaf: (V) -> Unit,
) {
    val visited = HashSet<K>()
    val stack = ArrayDeque<V>()
    for (root in roots) stack.addLast(root)
    while (stack.isNotEmpty()) {
        val vertex = stack.removeLast()
        if (!visited.add(keyOf(vertex))) continue
        val next = members(vertex)
        if (next.isEmpty()) leaf(vertex) else for (member in next) stack.addLast(member)
    }
}
