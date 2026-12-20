# Depth-first walk

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[depth-first walk design](design-algorithm-depth-first-walk.md). The functions operate on items whose children a
caller function supplies; they require no Graph or Storage instance.

## Stack walk over supplied children

### Problem

From start items, give each item of a structure in depth-first order, where the caller supplies the children of an
item and decides which children exist (a pruned child is left out). The consumer pulls the items one at a time, and
the children of an item are read only when the consumer asks for the item after it. Start rule: the start items are
pushed in the order given and the last one is popped first. With a key function, an item is given once per key.

### Steps

1. Push the start items in the order given.
2. While the stack is not empty, pop the last item.
3. With a key function, take the key of the item; skip the item when its key is marked, otherwise mark the key.
4. Yield the item to the consumer.
5. When the consumer asks for the next item, read the children of the yielded item and push them in the order given.
6. When the stack is empty, stop.

### Invariants

- The items are yielded in pop order, so the children of an item are yielded last child first, and the subtree of the
  last child is finished before the previous child is popped.
- The children of an item are read at most once, never before the item was yielded and never when the consumer stops
  at the item; a skipped item has its children unread.
- A key is marked when its item is popped, so an item pushed twice is yielded at its first pop and an item that is
  never pushed marks nothing.
- Without a key function there is no seen set and a structure with a cycle does not end.

### Termination

With a key function each key is marked once and each marked key reads its children once, so a finite structure with
finite children ends. Without one, a tree ends.

### Complexity

Time O(I + C) for I items popped and C children pushed, plus the children calls; space O(S) for the stack, S being the
largest number of pushed items waiting, and O(K) for the keys with a key function. For `1 → [2, 3]`, `2 → [4]`,
`3 → [4]` and a key function the walk from `1` yields `1`, `3`, `4`, `2`, and the second `4` is skipped at its pop.
