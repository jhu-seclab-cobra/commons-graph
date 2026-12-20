# Replaying inputs over a set of states

## Problem

Given a starting set, a list of inputs and a step that returns finitely many states for a state and an input,
return the states reached after the last input. The order of calls matters because the step may have side effects.

## Steps

1. Take the starting set as the current set.
2. For each input in list order, create an empty ordered set.
   1. Visit each current state once in iteration order and apply the step to that state and the input.
   2. Insert every returned state in iteration order before visiting the next current state.
      Keep the first position of each equal state.
   3. Replace the current set with the ordered set after all current states have been visited.
3. Return the current set.

With no inputs the result is the starting set. Once the current set is empty, it stays empty and no step runs.

## Invariants

After each input the current set contains exactly the states reached by the inputs so far, in order of first
appearance for that input. Only the new set determines which states the next input visits.
A state reached again on a later input can therefore be visited again.

## Termination

Each iteration consumes one of finitely many inputs. Each current set is finite because the starting set is
finite and each step terminates with a finite result.

## Complexity

For n inputs, c current states summed over the inputs and r returned states counting repeats, the algorithm
makes c step calls and builds n sets. Expected time apart from the step is O(1 + n + c + r) with constant-time
iteration per element, hashing and equality. The current and next sets occupy O(1 + m) space for maximum set
size m, excluding storage owned by the step.
