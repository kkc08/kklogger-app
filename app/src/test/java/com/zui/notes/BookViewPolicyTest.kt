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
}
