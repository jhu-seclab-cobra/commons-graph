[design-graph](design-graph.md) owns these open questions.

# Open Gaps

- **Owner set size.** Each node row keeps a separate mutable `SetVal`.
  Adding a graph to G existing owners still copies G members once so earlier
  reads keep their values. Whether rows shared by many graphs need a more
  compact representation remains open.
- **Canonical identity in the standalone build.** The [Node identity rule](model.md#node)
  uses the [canonical Node ID](design-graph.md#design-overview). The
  [`Label` identity rule](design-label.md#label) uses the same text conversion.
  The standalone build selects commons-value 0.2.0 in `gradle/libs.versions.toml`.
  Its `StrVal` preserves the input, so `"é"` and `"\uDCC3\uDCA9"` remain distinct
  in `AbcMultipleGraph.addNode` and `Label`. A composite build substituting
  a `StrVal` that canonicalizes these bytes satisfies both identity rules.
