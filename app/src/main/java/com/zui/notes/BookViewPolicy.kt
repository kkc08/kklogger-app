package com.zui.notes

/** Legacy or temporarily missing hierarchy nodes must never make notes disappear. */
internal fun validLibraryId(id: String): Boolean = id.matches(Regex("[A-Za-z0-9_.:-]{1,100}"))

internal fun noteIsUnfiled(libraryId: String?, visibleContainerIds: Set<String>): Boolean =
    libraryId == null || libraryId !in visibleContainerIds

internal data class BookNode(val id: String, val name: String, val type: String, val parentId: String?)
internal data class BookSection(val node: BookNode, val depth: Int, val orphan: Boolean)

/** Show malformed or not-yet-synced nodes separately rather than losing their notes. */
internal fun orderedBookSections(nodes: List<BookNode>): List<BookSection> {
    val unique = nodes.distinctBy { it.id }
    val children = unique.groupBy { it.parentId }
    val included = mutableSetOf<String>()
    val result = mutableListOf<BookSection>()
    fun add(node: BookNode, depth: Int) {
        if (included.add(node.id)) result.add(BookSection(node, depth, false))
    }
    unique.filter { it.type == "BOOK" && it.parentId == null }.forEach { book ->
        add(book, 0)
        children[book.id].orEmpty().filter { it.type == "CHAPTER" }.forEach { chapter ->
            add(chapter, 1)
            children[chapter.id].orEmpty().filter { it.type == "SUBTOPIC" }.forEach { topic -> add(topic, 2) }
        }
    }
    unique.filter { it.id !in included }.forEach { result.add(BookSection(it, 0, true)) }
    return result
}

internal fun bookNodePath(node: BookNode, nodes: List<BookNode>): String {
    val byId = nodes.associateBy { it.id }
    val seen = mutableSetOf<String>()
    val names = mutableListOf<String>()
    var current: BookNode? = node
    while (current != null && seen.add(current.id)) {
        names.add(current.name)
        current = current.parentId?.let(byId::get)
    }
    return names.asReversed().joinToString(" / ")
}
