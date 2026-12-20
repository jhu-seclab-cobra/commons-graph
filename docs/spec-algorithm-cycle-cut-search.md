# Cycle-cut search

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[cycle-cut search design](design-algorithm-cycle-cut-search.md). The class searches keys that a caller expands; it
requires no Graph or Storage instance.

## Memoized recursive search with cuts

### Problem

A caller computes a result for a key from the results of its children, and the children may lead back to a key whose
expansion is still open (a cycle). A child that is still open has no result yet, so the caller gets a fixed cut value
for it. A result computed from a cut value depends on the open key, so it is valid only while that key stays open: it
must not be reused by a later search. A result that read no cut above its own key is complete and can be reused.
Start rule: the search starts at one key with an empty stack; stored results of earlier visits stay.

### Steps

1. Take the depth of the key as the number of keys on the stack and push the key with that depth. Set the lowlink of
   the key to its depth.
2. Run the caller's expansion. Each read of a child inside it takes one of three cases:
   a. The child is on the stack: lower the lowlink of the key to the depth of the child if it is lower, and answer the
      cut value.
   b. The child has a stored result: answer it and change nothing.
   c. Otherwise visit the child with steps 1 to 4, answer its result and lower the lowlink of the key to the lowlink
      of the child if it is lower.
3. When the expansion returns, store the result under the key if its lowlink is not below its depth.
4. Pop the key and return the result. When the expansion throws, pop the key, store nothing and let the exception
   leave.

### Invariants

- The depth of a key on the stack is its position among the keys on the stack, so a key above another has the lower
  depth.
- A stored result read no cut at a depth below its key, so no open expansion above its key can change it.
- A key is expanded once per visit; it is expanded again by a later visit exactly when its result was not stored.
- The stack is empty again after each top-level call, also after an exception.

### Termination

A key on the stack is never visited again, so the stack depth is at most the number of keys, and each visit pushes and
pops one key. A finite graph ends.

### Complexity

For V visited keys and E reads: time O(V + E) plus the expansions when every result is stored; a key whose result is
not stored is expanded once per read that reaches it while it is not on the stack, so the bound is the number of
paths without a repeated key to it. Space O(V) for the stored results and the stack. For `a → b`, `b → a` the visit of
`a` expands `a` and `b`, stores only `a` (the lowlink of `b` is 0, below its depth 1), and a later visit of `b`
expands `b` once more.
