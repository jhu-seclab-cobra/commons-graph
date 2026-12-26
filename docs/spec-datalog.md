# Datalog Evaluation Algorithm

The [language and call contract](design-datalog.md) specify the accepted text, diagnostics and limits.

## Stratified evaluation

### Problem

Given a [Datalog program](glossary/glossary-graph.md#datalog-program), supplied
[Relations](glossary/glossary-graph.md#relation) and ordered output names, return the distinct rows of each output
in lexicographic order. Within each component compute the least set of rows closed under its rules, with all
dependencies outside the component fixed. A failed check ends the call without returning a partial answer.

### Steps

1. Snapshot the output names. Parse the text, collect declarations and resolve inputs in first-use order, including
   inputs used only in unrequested rules. Check every rule from left to right against the schemas. An aggregate
   looks up outer bindings and records new variables locally. Only its target may become a new outer binding.
2. Draw an arc from each head to each declared body name. Use Tarjan's algorithm to enumerate strongly connected
   components in dependency order. Reject an internal arc through negation or aggregation, even outside the outputs'
   dependencies. Mark the components reachable from the requested names.
3. For each marked component compile one sequence of steps per rule. Record the positions of positive atoms in this
   component. Share the steps and variable slots across those positions. For aggregate grouping, replace a
   repeated local variable by a reference to the input name and its first column, and a single use by a wildcard.
   Apply rules with no recursive position once, including facts. These rows form the initial delta of each table.
   Initially the old sets are empty.
4. Freeze the union of old rows and delta rows as the visible rows. For each recursive rule in turn, select each
   recursive position with a nonempty delta. Read its delta, only old rows at earlier recursive positions and all
   visible rows at later positions. Read completed tables in full. Move only the selected position to the start of
   its contiguous sequence of positive atoms. Keep every other literal in relative order. A scan shifted behind
   the delta uses a shared variable bound by the delta as a lookup key and checks all remaining constraints.
5. Enumerate matches by depth-first backtracking. Check constants and repeated variables, bind new variables and
   reject a negated atom on its first match. Apply comparisons and aggregates at their steps. Evaluate the head
   for each complete match. Discard a duplicate, check the global tuple limit, then grow storage and append a new row.
   A single nonrecursive rule can omit the duplicate check if the head determines every positive input row.
6. Make visible rows old and take all rows appended in step 5 as the next delta. Repeat from step 4 while any delta
   is nonempty. Finish this component before starting any dependent component.
7. For each requested table check adjacent rows in order. Reuse an ordered table or sort by successive columns,
   comparing numbers by value and text by UTF-16 code units. Check time and interruption before returning.

An empty body has one match. A zero-column Relation contains at most the empty tuple. A component with no seeds
stays empty. An empty candidate range still counts as a probe for time and interruption checks.

### Invariants

- At round entry each visible set is the disjoint union of its old and delta sets. No step reads this round's writes.
- Every new combination of recursive rows has a unique first delta position in rule order. Step 4 visits it once,
  even when the join visits that position first. Combinations of only old rows have already been processed.
- Every appended row follows from a rule and visible inputs. At exhaustion no rule can add another row.
- The tuple count equals the sum of distinct admitted rows across all derived tables, including intermediate tables.

### Termination

Each round has finitely many positions and finite visible sets. Every nonfinal round admits at least one distinct
row. Without value creation the finite domains bound the number of rows. With value creation the tuple limit bounds
successful admissions. Time and interruption checks are cooperative and require callbacks to return.

### Complexity

Let L count source units, schema entries and requested names, and let b count the terms, operations and literals of
one rule. With expected constant-time map operations on bounded keys, parsing, binding, graph construction, Tarjan's
search, reachability and compilation take O(L) time and space. A rule retains O(b) plan entries, including its
recursive positions. Each group key references existing names and stores at most one term per column. Planning
space stays linear in the rule text even for unbounded identifier lengths. Each map access may inspect all keys on
collision. Charge text hashing, comparison and construction additionally by the number of code units examined.

Each round visits the component's tables and recursive positions once, plus the work of each selected application.
Allow O(b) to prepare an application. A depth-first join uses O(b) temporary space and visits at most the product
of the input sizes for each positive prefix. Charge each probe as below, each candidate by its atom width and each
scalar step by its operands. For a head of width w, linear probing for duplicates takes expected amortized O(w + 1)
time, worst case O((w + 1) n) per probe with n rows. Geometric growth copies O((w + 1) n) cells overall.
Reinsertion under collisions can take O((w + 1) n²) overall. Columns and duplicate buckets retain O((w + 1) n)
space plus text. The order check costs O((w + 1) n). An unordered output uses a stable comparison sort with
O((w + 1) n log(n + 1)) time, O(n) row positions and O((w + 1) n) cells for the sorted columns.
The public rows and later evaluations read those same columns.

## Indexed joins and grouped aggregates

### Problem

Find the rows satisfying a binding and compute all aggregates sharing the same atom constraints on a completed input.

### Steps

1. Share an index by table and bound column positions. Reject any numeric key outside its column range before
   building the index. For a fixed numeric rectangle no larger than the row count, use mixed-radix addressing.
   A dense address stores the first two row numbers together. Otherwise use a trie over the 32-bit hash of
   the bound columns. Store the full key once per distinct key present and compare keys on hash collisions.
   Append newly visible rows to their key's chain in row order so index selection preserves error order.
   Allocate successor links in fixed-size pages for growing tables. Omit only rows excluded by every registered lookup.
2. Look up the complete key. An absent key returns immediately without visiting a row or inserting an entry.
   For aggregates on completed inputs use the dense address or the first matching row as the group number.
   With no bound columns use one group for the entire input.
3. On first use of a group, allocate its page in a sparse directory. Scan the candidates once, applying local
   equalities before updating the count and all reductions. Save zero for a group with no accepted rows.
4. At each aggregate literal, read its result and bind or compare its target. Empty count and sum are zero.
   Empty extrema reject the binding. A later aggregate in a rejected binding raises no error.

### Invariants

- Equal bound keys select the same group. Hash collisions never establish equality. Completed inputs cannot grow.
- Each distinct matching row contributes once. The exact sum is independent of row order. At its literal, report
  arithmetic error on the rule's line exactly when the mathematical sum lies outside the signed 64-bit range.
  An intermediate sum outside that range is valid. A signed low word and a carry count represent the sum
  exactly. If all values in a column fit in 32 signed bits, every prefix fits in 64 signed bits because
  the number of rows is at most 2³¹ − 1. In that case the sum needs only the low word.
- A page holds at most 256 addresses. Only requested pages have directory entries.

### Termination

Each index extension consumes a finite prefix. Each chain ends after at most the number of visible rows.

### Complexity

For fixed arity, each index over n rows uses O(n) space regardless of the number of lookups. Extending it
by d rows reads only those rows and takes expected O(d) time. Each trie path has at most eight four-bit steps.
A range miss takes O(1). Charge each insertion or lookup O(1 + h) for h other keys with the same hash,
at most n. A probe then visits only the c matching candidates. For k shared aggregates the first scan costs
O(1 + c k). Repeated requests need no further row scan. A directory of p requested pages uses O(p) entries
and O(256 p (k + 1)) result cells. Map lookup takes expected O(1) time and at most linear time in the number of
entries on collision. A cached reduction takes O(1) time after lookup. All indexes and pages belong to one call.
