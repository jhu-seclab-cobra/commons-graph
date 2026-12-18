/** Counts reads of the existing indexes and held lists during a single operation. */
package edu.jhu.cobra.commons.graph.storage

internal fun countViewReads(entry: HeldWrites, visit: () -> Unit) {
    val original = entry.view
    val counted = object : AbstractList<Segment>() {
        override val size: Int get() = original.size.also { visit() }
        override fun get(index: Int): Segment = original[index].also { visit() }
    }
    HeldWrites::class.java.getDeclaredField("view").apply { isAccessible = true }.set(entry, counted)
}

internal class RelationVisits(stack: BufferStack) {
    private var queries = 0
    private var blocks = 0
    private var records = 0
    private var points = 0
    private var rows = 0
    private var lists = 0
    private var heldRecords = 0

    init {
        for (entry in stack.held?.entries?.values.orEmpty()) {
            val size = entry.view.size
            countViewReads(entry) {
                lists++
                heldRecords += size
            }
        }
        val index = stack.points
        val field = EntityPointIndex::class.java.getDeclaredField("writes").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val writes = field.get(index) as Map<EntityKey, EntityPointWrites>
        field.set(index, object : HashMap<EntityKey, EntityPointWrites>(writes) {
            override fun get(key: EntityKey): EntityPointWrites? = super.get(key).also {
                points++
                rows += it?.suppliedRows?.size ?: 0
            }
        })
        for (name in listOf("relations", "suppliedRelations")) {
            val effects = index.relationEffects
            val buckets = RelationEffects::class.java.getDeclaredField(name).apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            val original = buckets.get(effects) as Map<RelationKey, LinkedHashMap<Segment, RelationBlock>>
            buckets.set(effects, object : HashMap<RelationKey, LinkedHashMap<Segment, RelationBlock>>(original) {
                override fun get(key: RelationKey): LinkedHashMap<Segment, RelationBlock>? =
                    super.get(key).also { selected ->
                        // Index cleanup uses the same map to remove entries after admission.
                        if (Thread.currentThread().stackTrace.none { frame ->
                                frame.className == RelationEffects::class.java.name && frame.methodName == name
                            }) return@also
                        queries++
                        blocks += selected?.size ?: 0
                        records += selected?.values?.sumOf { it.records.size } ?: 0
                    }
            })
        }
    }

    fun relations(): List<Int> = listOf(queries, blocks, records)

    fun counts(): List<Int> = relations() + listOf(points, rows, lists, heldRecords)
}
