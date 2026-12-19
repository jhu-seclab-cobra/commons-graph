# Layer precedence

Declarations: [layer precedence design](design-layer-precedence.md). The functions work on [labels](glossary/glossary-labels.md#label) and require no Graph or Storage instance.

## Finding the keys a region covers

### Problem

A traversal keeps regions open, each under a header and a label with the members it covers. For a read under a label, find whether a key has all its members inside one region that the read can see. Start rule: no region is open.

### Steps

1. When no region is open, return no test.
2. Visit the open regions. A region under the read label is visible. A region under another label is visible when that label is an ancestor of the read label; the first such region reads the ancestors of the read label once, and the later ones reuse them.
3. When no region is visible, return no test.
4. Return the test: for a key, read its members; the key is covered when it has a member and one visible region holds every member.

### Invariants

- The ancestors of the read label are read at most once per query, and not when every open region is under the read label.
- A key with no member is never covered.
- The test keeps the regions visible when it was built; a later `open` or `close` does not change it.

### Termination

One pass over the open regions; the test makes one pass over the visible regions and the members of its key.

### Complexity

Time O(R + A) for R open regions and A ancestors of the read label, then O(V × M) per key for V visible regions and M members; space O(V) for the test.
