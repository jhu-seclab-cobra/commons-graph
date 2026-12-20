# Terminal answers

## Problem

Collect distinct answers in first encounter order during a backward
[depth-first search](glossary/glossary-algorithm.md#depth-first-search) from a list of seeds.
A state with no predecessor list gives one answer, which may be null.
A state with a list gives no answer, even when the list is empty.
The [function contract](design-algorithm-terminal-answers.md) defines how the caller makes that choice.

## Steps

1. Push the seeds in order onto an empty stack. Start with no visited states and no answers.
2. While the stack has a state, pop the last state. Skip it if already visited. Otherwise mark it visited.
3. Read the state once. If it has no predecessor list, append its answer unless already present.
4. If it has a predecessor list, push its predecessors in order. Resume at step 2.
5. Return the answers in insertion order.

Empty seeds and a cycle with no terminal state both give no answers.
With seeds `[a, b]`, a list `[c, d]` at `b`, an empty list at `c` and answers at `a` and `d`,
the answer of `d` precedes the answer of `a` if they differ.

## Invariants

- Each state is read at its first pop, even when several copies are waiting on the stack.
- The last predecessor pushed is the next state popped.
- The answers contain exactly the first occurrence of each answer from the terminal states read so far.

## Termination

Only the first pop of each reachable state can push predecessors.
With finite seeds, reachable states and lists, the number of pushes is finite and each pop removes one item.

## Complexity

For S seeds and P predecessor occurrences read, there are S + P pops and visited set tests.
For V distinct states there are V reads. With constant expected hash operations, time is O(S + P) plus
the reads. Space is O(V + H) for the sets and the stack, where H is the maximum stack size.
