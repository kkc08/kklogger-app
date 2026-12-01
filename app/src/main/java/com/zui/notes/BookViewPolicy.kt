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

/** A comma separates independent paths; slashes separate levels within a path. */
internal fun parseTagPaths(tags: String): List<List<String>> = tags.split(',').mapNotNull { raw ->
    raw.split('/').map { it.trim().removePrefix("#").trim() }
        .filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }
}.distinctBy { path -> path.map { it.lowercase(java.util.Locale.ROOT) } }

internal data class TaggedNote(val id: String, val tags: String)
internal data class TagBookNode(
    val name: String,
    val key: String,
    val path: List<String>,
    val directNoteIds: List<String>,
    val noteCount: Int,
    val children: List<TagBookNode>,
)
internal data class TagBookTree(val roots: List<TagBookNode>, val untaggedNoteIds: List<String>)

/** Builds a display-only index. Never changes note tags, library assignments or sync data. */
internal fun buildTagBookTree(notes: List<TaggedNote>): TagBookTree {
    class Branch(val name: String, val key: String, val path: List<String>) {
        val children = linkedMapOf<String, Branch>()
        val direct = linkedSetOf<String>()
        val all = linkedSetOf<String>()
    }
    val roots = linkedMapOf<String, Branch>()
    val untagged = linkedSetOf<String>()
    for (note in notes) {
        val paths = parseTagPaths(note.tags)
        if (paths.isEmpty()) untagged.add(note.id)
        for (path in paths) {
            var siblings = roots
            var current: Branch? = null
            val displayPath = mutableListOf<String>()
            path.forEach { segment ->
                val key = segment.lowercase(java.util.Locale.ROOT)
                val existing = siblings[key]
                val branch = existing ?: Branch(segment, key, displayPath + segment).also { siblings[key] = it }
                displayPath.clear()
                displayPath.addAll(branch.path)
                branch.all.add(note.id)
                current = branch
                siblings = branch.children
            }
            current?.direct?.add(note.id)
        }
    }
    fun freeze(branch: Branch): TagBookNode = TagBookNode(
        branch.name, branch.key, branch.path, branch.direct.toList(), branch.all.size,
        branch.children.values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }).map(::freeze)
    )
    return TagBookTree(roots.values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }).map(::freeze), untagged.toList())
}
