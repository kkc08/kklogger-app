package com.zui.notes

import org.junit.Assert.*
import org.junit.Test

class BookViewPolicyTest {
    @Test fun organizesBooksChaptersAndTopicsAndKeepsOrphansVisible() {
        val nodes = listOf(
            BookNode("book", "Biology", "BOOK", null),
            BookNode("chapter", "Cells", "CHAPTER", "book"),
            BookNode("topic", "Membranes", "SUBTOPIC", "chapter"),
            BookNode("orphan", "Other", "CHAPTER", "missing"),
        )
        val sections = orderedBookSections(nodes)
        assertEquals(listOf("book", "chapter", "topic", "orphan"), sections.map { it.node.id })
        assertEquals(listOf(0, 1, 2, 0), sections.map { it.depth })
        assertTrue(sections.last().orphan)
        assertEquals("Biology / Cells / Membranes", bookNodePath(nodes[2], nodes))
        assertEquals("Other", bookNodePath(nodes[3], nodes))
    }

    @Test fun unfiledOrMissingSectionNotesRemainVisible() {
        assertTrue(noteIsUnfiled(null, setOf("book")))
        assertTrue(noteIsUnfiled("missing", setOf("book")))
        assertFalse(noteIsUnfiled("book", setOf("book")))
    }

    @Test fun malformedIdsAndCyclesDoNotBreakTheView() {
        assertTrue(validLibraryId("book-123"))
        assertFalse(validLibraryId("../unsafe"))
        assertFalse(validLibraryId(""))
        val nodes = listOf(BookNode("a", "A", "CHAPTER", "b"), BookNode("b", "B", "CHAPTER", "a"))
        assertEquals(2, orderedBookSections(nodes).size)
        assertEquals("B / A", bookNodePath(nodes[0], nodes))
    }

    @Test fun buildsNestedTagsAndCountsEachNoteOncePerBranch() {
        val tree = buildTagBookTree(listOf(
            TaggedNote("a", " Biology / Cells / Membranes, biology/cells, Chemistry "),
            TaggedNote("b", "BIOLOGY / cells / membranes, Biology/Cells/Membranes"),
            TaggedNote("c", "biology"),
            TaggedNote("d", "  , , / "),
        ))
        assertEquals(listOf("Biology", "Chemistry"), tree.roots.map { it.name })
        val biology = tree.roots[0]
        assertEquals(3, biology.noteCount)
        assertEquals(listOf("c"), biology.directNoteIds)
        val cells = biology.children.single()
        assertEquals(2, cells.noteCount)
        assertEquals(listOf("a"), cells.directNoteIds)
        assertEquals(listOf("a", "b"), cells.children.single().directNoteIds)
        assertEquals(listOf("Biology", "Cells", "Membranes"), cells.children.single().path)
        assertEquals(listOf("a"), tree.roots[1].directNoteIds)
        assertEquals(listOf("d"), tree.untaggedNoteIds)
    }

    @Test fun parsesTrimmedIndependentPathsAndKeepsDeepPaths() {
        assertEquals(listOf(listOf("Science", "Plants", "Leaves", "Veins"), listOf("Other")),
            parseTagPaths(" #Science / Plants / Leaves / Veins, Other, science/plants/leaves/veins "))
        assertTrue(parseTagPaths(" , / ").isEmpty())
    }

    @Test fun categoryOrderIsAlphabeticalRegardlessOfInputOrder() {
        val tree = buildTagBookTree(listOf(TaggedNote("1", "Zebra / two, apple / Z, apple / A")))
        assertEquals(listOf("apple", "Zebra"), tree.roots.map { it.name })
        assertEquals(listOf("A", "Z"), tree.roots.first().children.map { it.name })
    }
}
