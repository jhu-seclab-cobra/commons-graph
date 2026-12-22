# Edge type property

Function: [design](design-edge-type-property.md). It writes the edge type property of an Edge that the typed insertion
of [Typed edges](spec-typed-edges.md) and [Typed edge payloads](spec-typed-edge-payloads.md) sets on a new Edge, for a
caller that assigns the type to an existing Edge.

## Assignment of an edge type

### Problem

Given an Edge, the name of its type property, a new value, the value that means no type and the grouping of tags, keep
the property either absent or holding the name of the group of the tag of the Edge.

### Steps

1. When `value` equals `unset`, remove the property and return.
2. Compute `group = groupOf(tag)`; fail with "Edge type <value name> does not match tag <tag>" when `value.name` is not
   `group`.
3. Read the stored property; when it is a string equal to `value.name`, return.
4. Write `value.name` as a string value.

### Invariants

- A failure in step 2 writes nothing.
- After a call that returns, the property is absent (the value was `unset`) or holds the group name of the tag.
- A call that finds the stored name equal to `value.name` writes nothing.

### Termination

An unset removes the property immediately. Otherwise call `groupOf` once and read the property only after validation. Write at most once.

### Complexity

Constant besides the cost of `groupOf`, which runs once per assigned value other than `unset` and never for `unset`.
