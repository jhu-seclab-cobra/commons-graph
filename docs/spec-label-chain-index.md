# Label chain index

Declarations: [label chain index design](design-label-chain-index.md). The index reads the parents of an `IPoset` and requires no Graph or Storage instance.

## Finding the value of the nearest label

### Problem

Given a key and a label, return the value recorded for the key under the first label of the chain that starts at the label and follows one named parent, or report that no label of the chain has one.

### Steps

1. Read the labels recorded for the key. If there are none, return null.
2. Take the label as the current label.
3. Read the value under the current label. If it exists, return it.
4. Read the parent of the current label under the parent key. If there is none, return null.
5. Make that parent the current label and go to step 3.

### Invariants

- The value returned is the one under the first label of the chain that has one; a value under a farther label never replaces it.
- A walk reads no parent of the label whose value it returns, and reads none when the key has no value.
- `getOrPut` and `clear` change only the values; they never write the poset.

### Termination

Each step moves to a parent, and the chain is finite, so the walk ends at a value or at a label with no parent under the key. A chain that returns to a visited label does not end; the poset is acyclic, so a chain of one named parent is finite.

### Complexity

For L labels visited, make L value probes and at most L parent reads, skipping the parent of a match. Charge each poset read separately. `getOrPut` takes expected O(1) time outside `create`. Space O(V) for the V recorded values, and O(1) extra for a walk. For the chain `c → b → a` with a value under `a` only, `nearest(key, c)` reads the parents of `c` and `b` and returns the value of `a`; with a value under `b` too it returns the value of `b` after one parent read.

### Limits

The value found under an ancestor is the object recorded there, not a copy: a caller that changes it changes what every label below reads. The index does not merge the values of several labels of the chain.
