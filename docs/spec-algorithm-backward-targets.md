# Backward targets

Declarations: [backward targets design](design-algorithm-backward-targets.md).

## Mark the targets that a later jump returns to

### Problem

Given the jumps and the targets of one body, each with a start, and a key that pairs a jump with a target, tell for each target whether some jump of its key starts after it.

### Steps

1. For each jump, in order, raise the entry of its key in a hash map to the start of the jump when that start is larger than the entry or the entry is absent.
2. For each target, in the order of the targets, look up the entry of its key. The answer is true when the entry exists and is greater than the start of the target, and false otherwise.

### Invariants

- The comparison is strict: a jump that starts where its target starts does not mark it.
- A target whose key no jump has is not marked.
- The answers follow the order of the targets; the order of the jumps does not change them.
- Neither jumps nor targets are compared with each other; only keys are compared, by `equals` and `hashCode`.

### Termination

Each loop visits each element of a finite collection once.

### Complexity

Expected O(j + t) time for j jumps and t targets with constant-time hashing, and O(k) space for k distinct jump keys.
