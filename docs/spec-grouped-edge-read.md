# Grouped Edge Read

Declaration: [Grouped edge read design](design-grouped-edge-read.md). The function chooses between a caller's indexed [Tag group](glossary/glossary-storage.md#tag-group) read and a filtered full read using reference identity on `IStorage.tagGroup`.

## Read Edges in Groups

### Problem

Given a Storage `S`, an expected grouping function `g`, a set of tag groups `G`, a tag extractor `tagOf`, an indexed read `readIndexed`, a full read `readAll`, and a flag `filterIndexed`, return the edges of `G` in the order of the read chosen.

### Steps

1. Set `indexed = (S.tagGroup === g)`.
2. Let `edges = readIndexed()` when `indexed` is `true`, and `edges = readAll()` when `indexed` is `false`.
3. When `indexed && !filterIndexed`, return `edges` directly.
4. Otherwise return the lazy sequence `edges.filter { g(tagOf(it)) in G }`.

### Invariants

- Exactly one of `readIndexed` or `readAll` is invoked per call.
- Reference identity (`===`) decides whether the storage index matches `g`; a distinct function object with identical logic takes the `readAll` path and filters it.
- Output order is the order of the chosen read sequence.
- On the indexed unfiltered path, `tagOf` is never invoked and no wrapper sequence is allocated.

### Termination

One reference comparison and one read call; lazy filtering visits each element of the finite read sequence at most once.

### Complexity

One adjacency read per call and `O(1)` extra work per edge when filtering, with no per-edge allocation beyond the sequence elements themselves.
