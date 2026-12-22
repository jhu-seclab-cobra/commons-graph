# Inheritance order

Declaration: [inheritance order design](design-inheritance-order.md). The function reads the [Label hierarchy](glossary/glossary-labels.md#label-hierarchy) of an `IPoset` and requires no Graph or Storage instance.

## Listing the inherited labels

### Problem

Given a label, list the labels a read under it inherits from, nearest first, with each label once, the label itself first and `Label.INFIMUM` last. A Label's position is its rank in the returned list. Two direct parents can have different ranks.

### Steps

1. Take the ancestors of the label in the order `getAncestors` gives and drop `Label.INFIMUM`.
2. Form the sequence of the label, those ancestors and `Label.INFIMUM`.
3. Drop each label that occurred earlier in the sequence and return the rest as a list.

### Invariants

- The first element is the label and, unless the label is `Label.INFIMUM`, the last is `Label.INFIMUM`; for `Label.INFIMUM` the list is `[Label.INFIMUM]`.
- The ancestors keep the order of `getAncestors`, so a label reached by two parent paths has the position of its first occurrence.
- `Label.INFIMUM` occurs once, whatever the named parents hold, so it never ranks before an ordinary ancestor.

### Termination

`getAncestors` yields each ancestor once, so the sequence is finite.

### Complexity

O(A) time and space for A the ancestors of the label, besides the one `getAncestors` call.
