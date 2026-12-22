# Tree fold

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types: [tree fold design](design-algorithm-tree-fold.md). The algorithm takes its frames from the caller; it requires no Graph or Storage instance.

## Problem

Input: a root frame and a function that turns a member into a frame. Output: the result of the root frame.

A frame hands out its members one at a time. Each member is opened as a frame of its own, and the frame of a member finishes before the frame that handed it out receives its result. Start rule: the root is opened by the caller. The order is that of a depth-first walk that opens a frame on entry and delivers its result to the parent when the frame finishes, so frames open in pre-order and results reach their parents in post-order. No call recurses over the nesting depth.

## Steps

1. Push the root frame on a stack.
2. Take the frame at the top. When it has a member, take the member, open it into a frame, push the frame and repeat step 2.
3. Otherwise remove the frame and finish it.
4. When a frame is left on the stack, give it the result by `accept` and go to step 2. Otherwise return the result.

## Invariants

- The stack holds the frames of the path from the root to the frame being worked on, one frame per open value.
- A frame is pushed after the member that opened it was taken, so a parent never takes its next member before the frame of the previous member has finished and delivered its result.
- For F frames, `foldTree` calls `open` and `accept` F − 1 times each and `finish` F times.
- The result returned is the result of the root, the last frame finished.

## Termination

Each member is taken once and opened into one frame, a finite tree has finitely many members, and each frame is finished once.

## Complexity

F is the number of frames. Time O(F) plus the work of the frame methods; space O(D) for the stack, D being the nesting depth, with no call stack growth. For the tree `r(a(b), c)` the calls are `open a`, `open b`, `finish b`, `accept a`, `finish a`, `accept r`, `open c`, `finish c`, `accept r`, `finish r`.
