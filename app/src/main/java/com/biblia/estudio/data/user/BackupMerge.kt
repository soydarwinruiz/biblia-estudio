package com.biblia.estudio.data.user

/** Fusiona copias de dispositivos distintos sin confundir identificadores locales.
 * Ante una clave lógica única duplicada prevalece el dato local.
 * Notas, estudios y diario diferentes se conservan como entradas independientes.
 */
internal fun mergeBackups(local: Backup, incoming: Backup): Backup {
    fun <T, K> union(a: List<T>, b: List<T>, key: (T) -> K) = (a + b).distinctBy(key)
    fun <T, K> auto(a: List<T>, b: List<T>, id: (T) -> Long, key: (T) -> K, copy: (T, Long) -> T): List<T> {
        val out = a.toMutableList()
        val seen = a.map(key).toMutableSet()
        var next = (a.maxOfOrNull(id) ?: 0L) + 1
        for (item in b) if (seen.add(key(item))) out.add(copy(item, next++))
        return out
    }
    val topicKey: (UserTopic) -> Triple<String, String, Int> = { Triple(it.name, it.description, it.color) }
    val topics = auto(local.topics, incoming.topics, { it.id }, topicKey) { t, id -> t.copy(id = id) }
    val topicIds = incoming.topics.associate { t -> t.id to topics.first { topicKey(it) == topicKey(t) }.id }
    val tags = auto(local.tags, incoming.tags, { it.id }, { it.name }) { t, id -> t.copy(id = id) }
    val tagIds = incoming.tags.associate { t -> t.id to tags.first { it.name == t.name }.id }
    val topicVerses = incoming.topicVerses.mapNotNull { v -> topicIds[v.topicId]?.let { v.copy(topicId = it) } }
    val tagVerses = incoming.tagVerses.mapNotNull { v -> tagIds[v.tagId]?.let { v.copy(tagId = it) } }
    return local.copy(
        created = System.currentTimeMillis(),
        highlights = auto(local.highlights, incoming.highlights, { it.id }, { Triple(it.book, it.chapter, it.verse) }) { v, id -> v.copy(id = id) },
        notes = auto(local.notes, incoming.notes, { it.id }, { it.copy(id = 0, updated = 0) }) { v, id -> v.copy(id = id) },
        bookmarks = auto(local.bookmarks, incoming.bookmarks, { it.id }, { Triple(it.book, it.chapter, it.verse) }) { v, id -> v.copy(id = id) },
        topics = topics,
        topicVerses = auto(local.topicVerses, topicVerses, { it.id }, { listOf(it.topicId, it.book.toLong(), it.chapter.toLong(), it.verse.toLong()) }) { v, id -> v.copy(id = id) },
        tags = tags,
        tagVerses = auto(local.tagVerses, tagVerses, { it.id }, { listOf(it.tagId, it.book.toLong(), it.chapter.toLong(), it.verse.toLong()) }) { v, id -> v.copy(id = id) },
        chaptersRead = union(local.chaptersRead, incoming.chaptersRead) { it.book to it.chapter },
        enrollments = union(local.enrollments, incoming.enrollments) { it.planId },
        planDays = union(local.planDays, incoming.planDays) { it.planId to it.day },
        activity = (local.activity + incoming.activity).groupBy { it.epochDay }.values.map { it.maxByOrNull { day -> day.points }!! },
        quizDays = union(local.quizDays, incoming.quizDays) { it.epochDay },
        devotional = union(local.devotional, incoming.devotional) { it.epochDay to it.type },
        studies = auto(local.studies, incoming.studies, { it.id }, { it.copy(id = 0, updated = 0) }) { v, id -> v.copy(id = id) },
        reflections = union(local.reflections, incoming.reflections) { it.lessonId },
        memory = auto(local.memory, incoming.memory, { it.id }, { Triple(it.book, it.chapter, it.verse) }) { v, id -> v.copy(id = id) },
        wordHighlights = auto(local.wordHighlights, incoming.wordHighlights, { it.id }, { listOf(it.version, it.book, it.chapter, it.verse, it.wordStart, it.wordEnd) }) { v, id -> v.copy(id = id) },
        journal = auto(local.journal, incoming.journal, { it.id }, { it.copy(id = 0, updated = 0) }) { v, id -> v.copy(id = id) },
        awards = union(local.awards, incoming.awards) { it.key },
        quizSeen = union(local.quizSeen, incoming.quizSeen) { it.id }
    )
}
