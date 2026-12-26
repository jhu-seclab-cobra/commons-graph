# Row ownership

Declarations: [row ownership design](design-row-ownership.md).

## Hold a row

### Problem

Decide whether the storage row a node object names is a row of the graph's storage that carries the node's ID, is held by the graph as the caller requires, and has the role the caller tests.

### Steps

1. Compare the Node's [Storage origin](glossary/glossary-storage.md#storage-origin) with that of the Graph's Storage by reference. Return false if the references differ.
2. Stop with false when the storage of the graph has no row `node.storageId`.
3. Stop with false when the text ID on that row is not `node.id`.
4. Look up the node of ID `node.id` in the graph. When it exists, stop with false unless it is at the row. When it does not exist, stop with false when `requireClaim` holds.
5. Return the result of the role test on the row.

### Invariants

- The steps run in this order and `roleMatches` runs only in step 5, so it never reads a missing row, a row of another ID or a row at which the graph holds another node.
- A node of the same ID at another row never holds the claim, whatever `requireClaim` is.
- The function writes nothing.

### Termination

Each of the five steps runs at most once.

### Complexity

One Storage origin comparison takes O(1) time and space. Then perform at most one row probe, ID read, Graph lookup and role test.
