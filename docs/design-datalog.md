# Datalog evaluation

## Design Overview

The `commons-graph-datalog` module provides synchronous queries in `edu.jhu.cobra.commons.graph.datalog`. Its [Datalog program and Relation](glossary/glossary-graph.md#datalog) use the caller's data. A call owns its plans, indexes and derived tuples. It creates no worker thread or file.

- Public data types are `ColumnType`, `Column`, `Relation` and `DatalogLimits`. The caller implements `RelationSource` or constructs one with `of`.
- Internal `Tokenizer` and `Parser` produce a `Program`. Rules use `Atom`, `Negation`, `Comparison` and `Aggregate` literals. A rule head names one declared Relation.
- The planner uses the core library's `tarjanScc` to order strongly connected components by dependency. It checks every rule and schedules only components reachable from the requested outputs. Each internal `Stratum` holds one component.
- Each rule has one internal `RulePlan` shared by its recursive positions. The [evaluation algorithm](spec-datalog.md) defines the visible tuples, join order, group directory and cost bounds.
- Internal `Table` and `DerivedTable` use `TupleColumns` with primitive numeric arrays and text references. A `TupleSet` rejects duplicates. A table can omit it when a single nonrecursive rule produces a distinct head tuple for each combination of positive input tuples. A `TupleIndex` serves all lookups with the same bound columns of one table.
- Within a rule, aggregates with the same input, bound terms and equality constraints share one traversal. A local variable used once and a wildcard impose the same constraint. Each result is applied at its own literal, including after a comparison that can reject the group.
- Production uses the core library and Kotlin standard library. The separate `measure` source set compares results and timings with an independent traversal and Formulog. Put query code under `src/main`, behavioral tests under `src/test` and comparison workloads under `src/measure`, beside the code for the same operation.

Compare the three grouped queries and the closure query on the chain of one million edges with Formulog in the same session. For each implementation, run three fresh JVMs, discard five warm-up rounds per JVM and take the median of the remaining 30 samples per query. Each median must be below Formulog's and at most 1.1 times the corresponding previously accepted median. Include loading the facts and grouping the Formulog results in Kotlin in its elapsed time.

## Class / Type Specifications

### Columns and tuples

`ColumnType.SYMBOL` accepts any `String`, including empty text, tabs, line breaks and supplementary characters. `ColumnType.NUMBER` accepts only `Long`. A public `Column(name: String, type: ColumnType)` describes one position.

`Relation(name: String, columns: List<Column>, tuples: List<List<Any>>)` takes a snapshot. The name and column names must be identifiers. Column names must be distinct. Every tuple must have exactly one value of the declared type per position. A violation throws `IllegalArgumentException`. The public `tuples` list contains each distinct [tuple](glossary/glossary-graph.md#tuple) once, in order of first occurrence. Equality and hashing use the name, ordered columns and set of tuples by value, independent of tuple order.

### Source and bounds

`RelationSource.lookupRelation(name: String): Relation?` returns the named input or null for an unknown name. `RelationSource.of(relations: List<Relation>): RelationSource` indexes supplied Relations by name and throws `IllegalArgumentException` for a repeated name, including two equal Relations.

`DatalogLimits(maxDerivedTuples: Long = 1_000_000, maxSeconds: Int = 60)` holds per-call settings. Construction rejects either value below one or a tuple limit above 536,870,912 with `IllegalArgumentException`. The largest power-of-two bucket array has 2³⁰ entries and the duplicate set uses at most half. This representation bound does not guarantee available heap.

## Function Specifications

### `getInputRelationNames(program: String, outputRelations: List<String>): List<String>`

Validates the output list and parses the Datalog program without calling a source. It returns undeclared body names in first-use order, then output names neither declared nor used, in request order. Each name appears once. An invalid output list raises `IllegalArgumentException`. Malformed text raises `DatalogProgramException` with a line.

### `evaluateDatalog(program: String, outputRelations: List<String>, inputRelations: RelationSource, limits: DatalogLimits = DatalogLimits()): List<Relation>`

The clock starts at entry. The first failing check ends the call without a partial result.

1. Take one snapshot of the requested names for validation, input lookup and planning. Reject an empty list or a repeated name.
2. Parse the complete text. Reject malformed syntax, repeated declarations or column names and undeclared rule heads.
3. Ask the source once per name in the order given by `getInputRelationNames`. A caller exception propagates unchanged. Check time after each answer. For null report `unknown relation NAME` at the line of first use, or with no line for an output-only name. No further name is asked after failure.
4. Check arity, column and expression types and variable bindings using the supplied schemas, even in unused rules. Reject a dependency cycle through negation or aggregation.
5. Evaluate requested outputs and their dependencies. Count each distinct derived tuple once per Relation across all evaluated components, including facts. Supplied tuples do not count toward the limit. Evaluation may reach the limit and fails on the next distinct derived tuple.
6. Return one Relation per requested name in request order, including supplied outputs. Sort distinct tuples lexicographically in column order by numeric value or `String.compareTo`. Check time after sorting.

Time and interruption checks run after source answers, between rule applications, at least every 1,024 planning or join steps and before return. Each column visited during planning counts as a step, including each wildcard. Empty probes count as steps. The clock includes parsing, source calls and sorting. Checks are cooperative. A source that blocks can delay the failure until it returns. Arithmetic and text construction can create values indefinitely, so both bounds always apply.

### Accepted text

```text
program     = { declaration | rule }
declaration = ".decl" name "(" [ column { "," column } ] ")"
column      = name ":" ( "number" | "symbol" )
rule        = head [ ":-" literal { "," literal } ] "."
head        = name "(" [ expr { "," expr } ] ")"
atom        = name "(" [ field { "," field } ] ")"
field       = variable | integer | string | "_"
literal     = atom | "!" atom | expr comparison expr | variable "=" aggregate ":" "{" atom "}"
comparison  = "=" | "!=" | "<" | "<=" | ">" | ">="
aggregate   = "count" | ( "sum" | "min" | "max" ) ( variable | integer )
expr        = product { ( "+" | "-" ) product }
product     = unary { ( "*" | "/" | "%" ) unary }
unary       = "-" unary | integer | variable | string | "(" expr ")" | functor
functor     = "cat(" expr "," expr ")" | "strlen(" expr ")" | "substr(" expr "," expr "," expr ")"
            | "to_number(" expr ")"
```

Names and variables start with a letter or underscore and continue with letters, digits or underscores. A lone `_` matches any field independently. Integers use decimal digits with an optional minus. Double-quoted strings allow literal line breaks and the escapes `\n`, `\r`, `\t`, `\\` and `\"`. Whitespace separates tokens and `//` starts a comment through the end of the line. Declarations may follow uses. Directives other than `.decl`, components, records and user-defined functors are outside the grammar.

CR, LF and CRLF each end one line, including in comments. String literals preserve the original line breaks. Functor and aggregate names remain valid identifiers. A call alone is an atom. A call in an expression is a functor. The colon following an aggregate and its optional operand distinguishes aggregation from assignment.

Positive atoms bind variables. Comparisons require like types. An equality with one unbound variable binds it to the other expression. A negated atom tests absence using constants, previously bound variables and wildcards. Aggregate variables absent from the outer bindings are local to its atom. An aggregate operand variable must occur in its atom. Each matching tuple contributes once. A target already bound must equal the result. Head expressions must be bound.

### Compatibility with Soufflé

- The module uses signed 64-bit numbers. Soufflé defaults to 32 bits and needs a 64-bit build for this range.
- The module reports `DatalogProgramException` on overflow, division or remainder by zero and `to_number` of anything except an optional sign followed by decimal digits representing an integer in range. Integer division truncates toward zero. Remainder has the dividend's sign.
- When no tuple matches, `count` and `sum` return zero. Empty `min` and `max` produce no binding, so the rule derives no tuple for that group.
- `sum` is independent of tuple order. It reports an arithmetic error at the rule's line exactly when the mathematical sum over the group's distinct tuples falls outside the signed 64-bit range. Intermediate values may exceed that range.
- `cat` joins two texts. `strlen` and `substr` count Unicode code points. Soufflé counts bytes. A supplementary character counts once and a letter plus one combining mark counts twice. The zero-based start and length must be nonnegative. A zero-length slice at the end returns empty text. A start beyond the end or a slice extending past the end fails.
- `cat` checks the required backing array length before allocation. The module uses the JDK's soft array bound of 2³¹ − 9 bytes. On HotSpot, Latin-1 text takes one byte per code unit only when the VM option `CompactStrings` is enabled. With that option disabled or with either operand outside Latin-1, every UTF-16 code unit takes two bytes. Excess length raises `DatalogProgramException` at the rule's line.

## Exception / Error Types

- `IllegalArgumentException` reports invalid construction or output arguments.
- `DatalogProgramException(message: String, line: Int?)` extends `IllegalArgumentException`. Syntax errors identify the offending line, semantic and evaluation errors the rule's line. Lines start at one. Only an unknown output-only name lacks a line. An unbound variable appears in the message exactly as written in the rule.
- `DatalogLimitExceededException(limit: String, derivedTuples: Long, elapsedSeconds: Long)` extends `RuntimeException`. It reports `maxDerivedTuples` or `maxSeconds`, the number admitted and elapsed whole seconds.
- `InterruptedException` reports interruption of the calling thread.

## Caller Examples

```kotlin
val input = Relation("items", listOf(Column("x", ColumnType.NUMBER)), tuples = listOf(listOf(2L)))
val program = ".decl twice(x: number) twice(X * 2) :- items(X)."
val outputs = listOf("twice")
val names = getInputRelationNames(program, outputs)
val source = RelationSource.of(listOf(input).filter { it.name in names })
val result = evaluateDatalog(program, outputs, source)
check(result.single().tuples == listOf(listOf(4L)))
```

## Open Gaps

Should evaluation have a separate byte limit for retained text? The tuple limit bounds the number of derived tuples that can retain text. Repeated `cat` can exhaust the heap even when every individual string fits.
