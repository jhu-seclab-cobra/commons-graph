# Cell Address Algorithm

Types and operations: [Cell address design](design-cell-address.md). A name is read from left to right once; the
canonical name of the components read is built once.

## Read Length-Prefixed Components

### Problem

Given a name `N` and a prefix `P` such that `N` starts with `P` (the caller checks this), read the components that follow
`P`, or fail.

### Precondition

`N` starts with `P`.

### Steps

1. Let `o = |P|`.
2. To read one component at `o`: let `c` be the index of the first `:` at or after `o`. Fail unless `c > o` and the text
   between `o` and `c` is a decimal integer `k` with `0 <= k <= |N| - c - 1`.
3. The component is the `k` characters after `c`; `o` becomes `c + 1 + k`.
4. `decode(N, n, framing)` reads `n` components. It then fails with `framing` unless `o = |N|` and the canonical name of
   the components equals `N`.
5. `decodeWithIdentifier(N, malformed)` reads one component and fails with `malformed` unless `o < |N|`; the identifier is
   `N` from `o` to its end.

### Invariants

- The span `k` is checked against the rest of `N` before the component is sliced, so a length beyond the end never
  reads outside `N`.
- A component is opaque: a colon inside it is text.
- A name that `decode` accepts is the canonical name of its components, so one cell has one name.

### Termination

Each read advances `o` by at least 2 or fails; `|N|` is finite.

### Complexity

O(|N|) for `decode` with n components: one scan per component, and one encoding of the components. O(|N|) for
`decodeWithIdentifier`, with no encoding.

### Edge cases

- A length of `+3` or `03` is read as 3, then rejected by the canonical-name check of `decode`.
- A zero length gives an empty component.
- `decodeWithIdentifier` accepts any identifier text, including one that starts with digits and a colon.
