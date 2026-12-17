[design-graph](design-graph.md) owns these open questions.

# Open Gaps

- **Owner marks hold one set per node row.** `NodeOwners` stores each node row's
  owners as one `SetVal` holding one `StrVal` per graph; no row shares it with
  another, `NodeOwners.mark` copies the set to add a graph, and
  `NodeOwners.holds` allocates a `StrVal` per check. Edge rows carry no owner
  set. Open question: whether storages that many graphs share need a compact
  owner representation.
- **Canonical identity in the standalone build.** The [Node identity rule](model.md#node)
  uses the [canonical Node ID](design-graph.md#design-overview). The
  [`Label` identity rule](design-label.md#label) uses the same text conversion.
  The standalone build selects commons-value 0.2.0 in `gradle/libs.versions.toml`.
  Its `StrVal` preserves the input, so `"é"` and `"\uDCC3\uDCA9"` remain distinct
  in `AbcMultipleGraph.addNode` and `Label`. A composite build substituting
  a `StrVal` that canonicalizes these bytes satisfies both identity rules.
