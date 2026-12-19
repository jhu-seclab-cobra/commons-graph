# Reverse propagation with blockers

Terms: [Node and Edge](glossary/glossary-graph.md). Function contract: [reverse propagation design](design-algorithm-reverse-propagation.md). The algorithm takes its nodes, parents and declarations from caller functions; it requires no Graph or Storage instance.

## Problem

Input: a set of roots, a function giving the parents of a node (a parent edge runs from a node to each of its parents), a function giving the declarations of a node, and a function giving the key of a declaration. Output: each pair of a root and a declaration such that the declaration is held by a node reachable from the root over parent edges, and no node on the path after the holder, up to and including the root, holds a declaration with an equal key.

A node holding a declaration with the key of another declaration blocks that declaration: the declaration reaches neither that node nor any node reached only through it. The holder of the declaration is not blocked by its own key. A declaration reaches a root through any one unblocked path; a pair is returned once per declaration and root. The reverse edge of a parent edge runs from the parent to the node that has it as a parent.

## Steps

1. Collect. Start a stack with the roots in order. Pop a node; skip it when it was read before. Read its declarations once and record them with the set of their keys, built once. Read its parents once; for each parent edge, append the popped node to the reverse edge list of that parent and push the parent.
2. Prepare the marks: an empty map from node to generation tag and an empty stack.
3. Process the read nodes in the order step 1 read them, and the declarations of each node in their order. For one declaration, create a new generation tag, mark its holder with the tag and push the holder.
4. Pop a node. If it is a root, return the pair of that root and the declaration.
5. For each reverse edge of the node in the order step 1 appended them, the node at its end is the child. If the child holds a declaration with the key of the declaration, skip the edge. If the child already carries the tag of this declaration, skip the edge. Otherwise mark the child with the tag and push it.
6. Repeat from step 4 until the stack is empty, then continue with the next declaration of step 3.

## Invariants

- Each node is read once in step 1, so the parents and declarations of a node are read once per search, and the key set of a node is built once.
- A node carries the tag of the declaration being propagated only after it was pushed for that declaration, so each node is pushed at most once per declaration.
- A node not carrying the current tag is unmarked for the current declaration, whatever tag an earlier declaration left; no mark is cleared between declarations.
- A node holding a declaration with the key of the current declaration, other than the holder itself, is never pushed for it.
- The stack is empty when step 3 takes the next declaration.

## Termination

Step 1 pushes a node only after reading a parent edge, and reads each node once, so it ends after E parent edges. In steps 4 to 6 each node is marked at most once per declaration and only a newly marked node is pushed, so a declaration pops at most V nodes. A cycle of parent edges ends because its second visit finds the mark.

## Complexity

V is the number of nodes reachable from the roots, E the number of parent edges read, D the total number of declarations and R the number of roots. Hash operations are expected constant time.

- Step 1 takes O(V + E + D) time. It holds O(V + E + D) state: the nodes with their declarations and key sets, and the reverse edge lists.
- One declaration pops at most V nodes and examines each reverse edge at most once, so it examines at most E edges. All declarations examine at most D times E edges and take O(D × (V + E)) time.
- The marks hold at most V entries and the stack at most V nodes. Each declaration allocates one tag; a tag stays reachable only from the nodes it marked last, so at most V tags are alive.
- The output holds at most D times R pairs.

In `r → m → x` with `m` and `x` both declaring `f`, only the declaration of `m` reaches `r`. In `r → a, b; a, b → x` the declaration of `x` reaches `r` once.
