package edu.jhu.cobra.commons.graph.storage

// Design: docs/design-buffer-ownership.md#bufferruno-t

/**
 * One committed buffer of a [BufferRuns] scope that a retirement may still drop.
 *
 * @param O The type of the owner handle.
 * @param T The type of the tag of a run that has no owner.
 * @property buffer The committed buffer.
 * @property owner The nested owner whose writes the buffer holds; null for a run that no nested owner wrote.
 * @property tag What the caller recorded when it kept a run with no owner; null when it recorded none.
 */
public class BufferRun<out O : Any, out T : Any>(
    public val buffer: WriteBuffer,
    public val owner: O?,
    public val tag: T?,
)
