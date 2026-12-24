/*
 * Checks of the links between source files and design pages. A source file names its section with one line
 * `// Design: docs/<path>.md#<anchor>`, and that section names the file in its `Code:` entry, by the path below the
 * root package.
 *
 * - `source files and design sections name each other` -- the sources of the four modules and the pages
 * - `a file and the section that lists it have no fault` -- an entry on its own line and at the end of a paragraph
 * - `an anchor that no heading has is a fault`
 * - `a page that does not exist is a fault`
 * - `a listed file that does not exist is a fault`
 * - `a section that omits the file naming it is a fault`
 * - `a section that lists a file naming another section is a fault`
 * - `a file without the line is a fault`
 * - `one path in two source roots is a fault` -- an entry would not say which file it means
 * - `a line outside its place is a fault` -- above the imports, without a blank line, below the code
 * - `an anchor is written as the links between pages write it` -- the anchor of each form of heading
 */
package edu.jhu.cobra.commons.graph

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createParentDirectories
import kotlin.io.path.extension
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.readLines
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val ROOT_PACKAGE = "src/main/kotlin/edu/jhu/cobra/commons/graph"

// The modules, relative to the directory of this one, which is the working directory of its tests.
private val MODULES = listOf(
    ".",
    "../commons-graph-impl-jgrapht",
    "../commons-graph-impl-mapdb",
    "../commons-graph-impl-neo4j",
)

// A section of a page: the anchors a link can give it, and the source files its `Code:` entries list.
private class PageSection(
    val anchors: Set<String>,
) {
    val files = mutableListOf<String>()
}

// The anchor GitHub gives [heading], the text after the `#` signs: of a link only its text counts.
private fun anchorOf(heading: String): String =
    heading
        .replace(Regex("""</?a\b[^>]*>"""), "")
        .replace(Regex("""\[([^\]]*)]\([^)]*\)"""), "$1")
        .trim()
        .lowercase()
        .filter { it.isLetterOrDigit() || it in " -_" }
        .replace(' ', '-')

private fun filesUnder(
    root: Path,
    extension: String,
): List<String> =
    Files.walk(root).use { paths ->
        paths.filter { it.extension == extension }.map { root.relativize(it).invariantSeparatorsPathString }.toList()
    }.sorted()

/** The links between the source files under [sources] and the pages under [docs]. */
private class DesignLinks(
    sources: List<Path>,
    docs: Path,
) {
    private val designLine = Regex("""// Design: docs/(\S+\.md)#(\S+)""")
    private val codeEntry = Regex("""(?:^|\s)Code: (`[^`]+\.kt`(?:, `[^`]+\.kt`)*)\.?$""")
    private val headingLine = Regex("""#{1,6}\s+(.*)""")
    private val explicitAnchor = Regex("""<a id="([^"]+)"""")

    private val paths = sources
        .flatMap { root -> filesUnder(root, "kt").map { it to root.resolve(it) } }
        .groupBy({ it.first }, { it.second })
        .toSortedMap()
    private val lines = paths.mapValues { it.value.first().readLines() }
    private val sections = filesUnder(docs, "md").associateWith { sectionsOf(docs.resolve(it).readLines()) }

    /** One sentence for each broken link: repeated paths first, then the source files, then the pages. */
    fun faults(): List<String> =
        paths.filterValues { it.size > 1 }.keys.map { "$it is in more than one source root" } +
            lines.keys.mapNotNull(::faultOfFile) +
            sections.flatMap { (page, found) -> found.flatMap { faultsOfEntry(page, it) } }

    // The sections in page order. The first one stands for the text above the first heading and has no anchor. The
    // anchor of a repeated heading ends in a number, and an `<a id>` on the heading line is one more anchor.
    private fun sectionsOf(page: List<String>): List<PageSection> {
        val found = mutableListOf(PageSection(emptySet()))
        val occurrences = HashMap<String, Int>()
        var inCodeBlock = false
        for (line in page) {
            if (line.trimStart().startsWith("```")) inCodeBlock = !inCodeBlock
            if (inCodeBlock) continue
            val heading = headingLine.matchEntire(line)?.groupValues?.get(1)
            if (heading == null) {
                found.last().files += filesOfEntry(line)
            } else {
                val anchor = anchorOf(heading)
                val earlier = occurrences.getOrDefault(anchor, 0)
                occurrences[anchor] = earlier + 1
                val explicit = explicitAnchor.findAll(line).map { it.groupValues[1] }
                found += PageSection(setOf(if (earlier == 0) anchor else "$anchor-$earlier") + explicit)
            }
        }
        return found
    }

    private fun filesOfEntry(line: String): List<String> =
        codeEntry
            .find(line)
            ?.let { it.groupValues[1].split(", ") }
            .orEmpty()
            .map { it.trim('`') }

    private fun designLines(file: String): List<String> = lines.getValue(file).filter { it.trimStart().startsWith("// Design:") }

    // The section the `Design:` line of [file] names; null when the line is absent or names none.
    private fun sectionOf(file: String): PageSection? {
        val (page, anchor) = designLines(file).firstOrNull()?.let(designLine::matchEntire)?.destructured ?: return null
        return sections[page]?.firstOrNull { anchor in it.anchors }
    }

    private fun faultOfFile(file: String): String? {
        val design = designLines(file)
        val section = sectionOf(file)
        return when {
            design.size != 1 -> "$file has ${design.size} `// Design: docs/<path>.md#<anchor>` lines instead of one"
            section == null -> "$file names no section of a page: ${design.single()}"
            !isInPlace(lines.getValue(file), design.single()) ->
                "$file: a blank line, the `Design:` line and a blank line stand between the imports and the code"
            file !in section.files -> "$file is in no `Code:` entry of the section it names: ${design.single()}"
            else -> null
        }
    }

    private fun isInPlace(
        text: List<String>,
        design: String,
    ): Boolean {
        val at = text.indexOf(design)
        val above = text.take(at).lastOrNull { it.isNotBlank() }.orEmpty()
        val isBelowImports = above.startsWith("import ") || above.startsWith("package ")
        return isBelowImports &&
            text[at - 1].isBlank() &&
            text.getOrNull(at + 1)?.isBlank() == true &&
            text.drop(at).none { it.startsWith("import ") }
    }

    private fun faultsOfEntry(
        page: String,
        section: PageSection,
    ): List<String> =
        section.files.mapNotNull { file ->
            val place = "docs/$page#${section.anchors.firstOrNull().orEmpty()}"
            when {
                file !in lines -> "$place lists `$file`, which does not exist"
                sectionOf(file) !== section -> "$place lists `$file`, which does not name that section"
                else -> null
            }
        }
}

/**
 * Each source file names the design section that describes it, and that section lists the file, so that a reader gets
 * from either one to the other.
 */
internal class DesignLinkTest {
    private val tree = Files.createTempDirectory("design-link")

    private val link = "// Design: docs/design-queue.md#work-queue"

    @AfterTest
    fun removeTree() {
        tree.toFile().deleteRecursively()
    }

    private fun write(
        path: String,
        text: String,
    ) {
        tree.resolve(path).createParentDirectories().writeText(text)
    }

    private fun writeSource(
        path: String,
        design: String,
    ) = write("code/$path", "package sample\n\nimport sample.Other\n\n$design\n\n/** A queue. */\nclass Queue\n")

    private fun writePage(section: String) = write("docs/design-queue.md", "# Queue\n\n## Work queue\n\n$section\n")

    private fun faults(vararg roots: String = arrayOf("code")): List<String> =
        DesignLinks(roots.map(tree::resolve), tree.resolve("docs")).faults()

    @Test
    fun `source files and design sections name each other`() {
        val sources = MODULES.map { Path.of(it, ROOT_PACKAGE) }
        assertEquals(
            emptyList(),
            DesignLinks(sources, Path.of("..", "docs")).faults(),
            "Write `// Design: docs/<path>.md#<anchor>` between the imports and the first declaration of the file, " +
                "and list the file in the line `Code: ` of that section, by its path below edu/jhu/cobra/commons/graph/",
        )
    }

    @Test
    fun `a file and the section that lists it have no fault`() {
        writeSource("queue/Queue.kt", link)
        writeSource("queue/Order.kt", link)
        writePage("Code: `queue/Order.kt`, `queue/Queue.kt`")
        assertEquals(emptyList(), faults())
        writePage("The queue holds the pending work. Code: `queue/Order.kt`, `queue/Queue.kt`.")
        assertEquals(emptyList(), faults())
    }

    @Test
    fun `an anchor that no heading has is a fault`() {
        writeSource("queue/Queue.kt", "// Design: docs/design-queue.md#work-list")
        writePage("The queue holds the pending work.")
        assertEquals(
            listOf("queue/Queue.kt names no section of a page: // Design: docs/design-queue.md#work-list"),
            faults(),
        )
    }

    @Test
    fun `a page that does not exist is a fault`() {
        writeSource("queue/Queue.kt", "// Design: docs/design-list.md#work-queue")
        writePage("The queue holds the pending work.")
        assertEquals(
            listOf("queue/Queue.kt names no section of a page: // Design: docs/design-list.md#work-queue"),
            faults(),
        )
    }

    @Test
    fun `a listed file that does not exist is a fault`() {
        writeSource("queue/Queue.kt", link)
        writePage("Code: `queue/Queue.kt`, `queue/Gone.kt`")
        assertEquals(
            listOf("docs/design-queue.md#work-queue lists `queue/Gone.kt`, which does not exist"),
            faults(),
        )
    }

    @Test
    fun `a section that omits the file naming it is a fault`() {
        writeSource("queue/Queue.kt", link)
        writePage("The queue `queue/Queue.kt` holds the pending work.")
        assertEquals(listOf("queue/Queue.kt is in no `Code:` entry of the section it names: $link"), faults())
    }

    @Test
    fun `a section that lists a file naming another section is a fault`() {
        writeSource("queue/Queue.kt", link)
        writePage("Code: `queue/Queue.kt`\n\n## Order\n\nCode: `queue/Queue.kt`")
        assertEquals(
            listOf("docs/design-queue.md#order lists `queue/Queue.kt`, which does not name that section"),
            faults(),
        )
    }

    @Test
    fun `a file without the line is a fault`() {
        writeSource("queue/Queue.kt", "")
        writePage("The queue holds the pending work.")
        assertEquals(
            listOf("queue/Queue.kt has 0 `// Design: docs/<path>.md#<anchor>` lines instead of one"),
            faults(),
        )
    }

    @Test
    fun `one path in two source roots is a fault`() {
        writeSource("queue/Queue.kt", link)
        write("other/queue/Queue.kt", "package sample\n\n$link\n\nclass Queue\n")
        writePage("Code: `queue/Queue.kt`")
        assertEquals(listOf("queue/Queue.kt is in more than one source root"), faults("code", "other"))
    }

    @Test
    fun `a line outside its place is a fault`() {
        val misplaced = listOf(
            "package sample\n\n$link\n\nimport sample.Other\n\nclass Queue\n",
            "package sample\n\nimport sample.Other\n\n$link\nclass Queue\n",
            "package sample\n\nimport sample.Other\n\nclass Queue\n\n$link\n\n",
        )
        writePage("Code: `queue/Queue.kt`")
        for (text in misplaced) {
            write("code/queue/Queue.kt", text)
            assertEquals(
                listOf("queue/Queue.kt: a blank line, the `Design:` line and a blank line stand between the imports and the code"),
                faults(),
                text,
            )
        }
    }

    @Test
    fun `an anchor is written as the links between pages write it`() {
        assertEquals("phaseinput-data-holder", anchorOf("`PhaseInput` (data holder)"))
        assertEquals("mergevvalue-v-unit", anchorOf("merge<V>(value: V): Unit"))
        assertEquals("loads--stores", anchorOf("Loads / Stores"))
        assertEquals("queue-state--open-gaps", anchorOf("[Queue](design-queue.md) State — Open Gaps"))
        writeSource("queue/Queue.kt", "// Design: docs/design-queue.md#steps-1")
        writeSource("queue/Order.kt", "// Design: docs/design-queue.md#order-of-work")
        writePage(
            "```\n## Steps\n```\n\n## Steps\n\n## Steps\n\nCode: `queue/Queue.kt`\n\n" +
                "## Order(work: Work) <a id=\"order-of-work\"></a>\n\nCode: `queue/Order.kt`",
        )
        assertEquals(emptyList(), faults())
    }
}
