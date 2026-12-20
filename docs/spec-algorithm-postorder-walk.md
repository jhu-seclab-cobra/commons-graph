# Postorder walk

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[postorder walk design](design-algorithm-postorder-walk.md). The function walks items whose children a caller function
supplies; it requires no Graph or Storage instance.

## Iterative postorder

### Problem

From a root item, give every reachable item once, each after all the items it entered, in the order the children are
supplied. A caller that needs reverse postorder reverses the result. Start rule: the root is entered first and yielded
last.

### Steps

1. Mark the key of the root, enter the root: take the iterator of its children and push the item and the iterator.
2. While the stack is not empty, look at the iterator on top.
3. When it has a next child, take the child. Skip it when its key is marked. Otherwise mark the key and enter the
   child as in step 1.
4. When it has no next child, pop the item and its iterator and yield the item.
5. When the stack is empty, stop.

### Invariants

- The stack holds the entered items that are not finished, from the root to the item being worked on, each with the
  iterator of its children.
- A key is marked when its item is first met, so an item is entered at most once and yielded at most once; the
  children of an item are asked for once, when it is entered.
- An item is yielded after every child it entered was yielded, and the children entered by one item are yielded in
  the order they were supplied.

### Termination

Each key is marked once, each marked item is entered once and its finite children are taken once, so a finite
structure ends.

### Complexity

Time O(I + C) for I entered items and C children taken, plus one `children` call per entered item; space O(D) for the
stack, D being the longest chain of unfinished items, and O(I) for the keys. For `0 → [1, 2]`, `1 → [3]`, `2 → [3]`
the walk from `0` yields `3`, `1`, `2`, `0`; the second `3` is skipped when `2` takes it.
