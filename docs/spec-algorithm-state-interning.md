# State Interning

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[state interning design](design-algorithm-state-interning.md). The function operates on states whose transitions a
caller function emits; it requires no Graph or Storage instance.

## Indexed state graph

### Problem

From ordered root states, number every reachable state and record every transition between them. A state is
reachable when a root or an expanded state emits it. Two states with equal keys are one state. Numbering rule: the
order of first discovery, the roots first. Transition rule: the order of emission, with repeats kept.

### Steps

1. For each root in order, take its key. If the key has no index, give it the next index and keep the root as the
   state of that index, with an empty transition list.
2. Let the current index be 0. While it is below the number of states, expand the state of the current index, then
   add 1.
3. Expanding a state calls the caller's expansion, which emits transitions. For each emission with a payload and a
   target state, take the key of the target and number it as in step 1 if the key is new.
4. Append a transition to the list of the state being expanded: its rank is the length of that list before the
   append, its payload is the emitted payload and its target is the index of the target key.
5. When the current index reaches the number of states, return the states and the transition lists.

### Invariants

- A key has one index, assigned at its first appearance as a root or as a target; indices are `0 until n` with no gap.
- A state is expanded once, when the current index reaches it, so each transition list is appended to only while its
  own state is expanded.
- The states are expanded in index order, which is the order of first discovery; the ranks in a list are `0, 1, ...`
  without gap and give the emission order.
- Each emission becomes one transition, so a repeated emission is a repeated transition.

### Termination

Each key is numbered once and a finite structure has finitely many keys; each state is expanded once and each
expansion emits finitely many transitions.

### Complexity

Time O(V + T) for V states and T transitions plus the cost of V expansions and V + T key calls; space O(V + T) for
the lists and the index. One expansion per new state, one key call per root and per emission, no copy of a
transition list. For `a → [c, b]`, `b → [c]` from root `a`, the states are `a, c, b`, the transitions of `a` go to
indices 1 and 2 with ranks 0 and 1, and the transition of `b` goes to index 1; expansion runs three times and the key
four times.
