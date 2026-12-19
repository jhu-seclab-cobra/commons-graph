/*
 * Tests of the iterative tree fold.
 *
 * - `frames open in pre-order and finish in post-order` -- one open, one accept and one finish per frame
 * - `a null result is delivered to the parent and the last finish is returned` -- a skipped member
 * - `a nesting far beyond the call stack folds` -- depth 200000, no recursion
 */
package edu.jhu.cobra.commons.graph.algorithm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class TreeFoldTest {
    private class Tree(
        val name: String,
        val children: List<Tree> = emptyList(),
    )

    // A frame over the children of a tree; the result of a frame is its name, null for a tree named "skip".
    private class NamedFrame(
        private val tree: Tree,
        private val log: MutableList<String>,
    ) : TreeFrame<Tree, String?> {
        private val members = tree.children.iterator()

        override fun hasNext(): Boolean = members.hasNext()

        override fun next(): Tree = members.next()

        override fun accept(result: String?) {
            log += "accept ${tree.name} <- $result"
        }

        override fun finish(): String? {
            log += "finish ${tree.name}"
            return tree.name.takeIf { it != "skip" }
        }
    }

    private fun fold(
        root: Tree,
        log: MutableList<String>,
    ): String? =
        foldTree(NamedFrame(root, log) as TreeFrame<Tree, String?>) {
            log += "open ${it.name}"
            NamedFrame(it, log)
        }

    private val tree = Tree("r", listOf(Tree("a", listOf(Tree("b"))), Tree("c")))

    @Test
    fun `frames open in pre-order and finish in post-order`() {
        val log = mutableListOf<String>()

        val result = fold(tree, log)

        assertEquals("r", result)
        assertEquals(
            listOf(
                "open a",
                "open b",
                "finish b",
                "accept a <- b",
                "finish a",
                "accept r <- a",
                "open c",
                "finish c",
                "accept r <- c",
                "finish r",
            ),
            log,
        )
    }

    @Test
    fun `a null result is delivered to the parent and the last finish is returned`() {
        val log = mutableListOf<String>()

        val result = fold(Tree("skip", listOf(Tree("skip"))), log)

        assertNull(result)
        assertEquals(listOf("open skip", "finish skip", "accept skip <- null", "finish skip"), log)
    }

    // A frame that hands out depth - 1 as its only member and adds one to the result of that member.
    private class DepthFrame(
        private val depth: Int,
    ) : TreeFrame<Int, Int> {
        private var open = depth > 0
        private var below = 0

        override fun hasNext(): Boolean = open

        override fun next(): Int {
            open = false
            return depth - 1
        }

        override fun accept(result: Int) {
            below = result + 1
        }

        override fun finish(): Int = below
    }

    @Test
    fun `a nesting far beyond the call stack folds`() {
        val depth = 200_000

        val result = foldTree<Int, Int>(DepthFrame(depth)) { DepthFrame(it) }

        assertEquals(depth, result)
    }
}
