# Object walk

Terms: [graph algorithms](glossary/glossary-algorithm.md). Input and output types:
[object walk design](design-algorithm-object-walk.md). The function operates on objects linked through a caller
function; it requires no Graph or Storage instance.

## Identifier collection

### Problem

From a list of seed objects, collect the identifiers carried by every reachable object. Each object counts once by
reference identity, so a cycle or a shared object adds its identifiers once. The result keeps the order in which a
left-first Depth-first search meets the identifiers; an identifier met again keeps its first position. The caller
functions give the successors and identifiers of an object, so the walk has no dependency on the object's type.

### Steps

1. Keep an identity-based visited set, a stack of frames and an empty insertion-ordered identifier set. A frame is
   the iterator over the successors of one visited object that are not yet taken.
2. For each seed in order, visit it as in step 3, then repeat step 4 until the frame stack is empty.
3. To visit an object, stop when it is in the visited set. Otherwise add it to the visited set, add its identifiers
   to the identifier set in the order given, and push a frame for its successors.
4. Look at the top frame. If it has a next successor, visit that successor as in step 3; otherwise remove the frame.
5. After the last seed, return the identifier set.

### Invariants

- Each object is in the visited set at most once and has its successors and identifiers read at most once.
- A frame resumes at its next unread successor after the walk below the previous successor ends.
- The identifier set holds the identifiers of the visited objects in visit order.

### Termination

Each visit adds one object to the visited set or stops; a finite structure has finitely many distinct objects,
and each frame is removed once its finite successor iterator ends. The frame stack replaces recursion, so the
depth of the structure does not bound the walk by the JVM call stack.

### Complexity

Expected O(V + E + I) time and O(V + I) auxiliary space for V distinct visited objects, E successor occurrences
and I identifier occurrences, with constant-time identity hashing and identifier hashing. The frame stack holds at
most V frames. An empty seed list returns an empty set without calling either function; for a seed that reaches
itself, the walk visits it once. For `a → b → a` with identifiers `a: [x]`, `b: [y, x]`, the result is `x`, `y`.
