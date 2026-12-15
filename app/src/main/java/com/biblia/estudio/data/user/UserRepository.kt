package com.biblia.estudio.data.user

import androidx.room.withTransaction
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

object Points {
    const val CHAPTER = 10
    const val DEVOTIONAL = 5
    const val QUIZ_CORRECT = 10
    const val QUIZ_PERFECT_BONUS = 20
    const val PLAN_DAY = 20
    const val STUDY = 15
    const val MEMORY = 5
}

fun today(): Long = LocalDate.now().toEpochDay()

@Serializable
data class Backup(
    val app: String = "BibliaEstudio", val version: Int = 3, val created: Long = System.currentTimeMillis(),
    val highlights: List<Highlight>, val notes: List<VerseNote>, val bookmarks: List<Bookmark>,
    val topics: List<UserTopic>, val topicVerses: List<TopicVerse>, val tags: List<Tag>, val tagVerses: List<TagVerse>,
    val chaptersRead: List<ChapterRead>, val enrollments: List<PlanEnrollment>, val planDays: List<PlanDayDone>,
    val activity: List<ActivityDay>, val quizDays: List<QuizDay>, val devotional: List<DevotionalDone>, val studies: List<Study>,
    val reflections: List<LessonReflection> = emptyList(), val memory: List<MemoryVerse> = emptyList(),
    val wordHighlights: List<WordHighlight> = emptyList(),
    val journal: List<JournalEntry> = emptyList(),
    val awards: List<PointAward> = emptyList(),
    val quizSeen: List<QuizSeen> = emptyList()
)

class UserRepository(private val db: UserDatabase) {
    val dao = db.dao()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** La decisión de añadir o quitar se toma de Room, no del Flow de la pantalla. */
    suspend fun toggleBookmark(book: Int, chapter: Int, verse: Int): Bookmark? = db.withTransaction {
        val previous = dao.bookmarkAt(book, chapter, verse)
        if (previous == null) dao.addBookmark(Bookmark(book = book, chapter = chapter, verse = verse))
        else dao.deleteBookmark(book, chapter, verse)
        previous
    }

    suspend fun addPoints(points: Int, day: Long = today()) {
        val cur = dao.activityDay(day)
        dao.upsertActivity(ActivityDay(day, (cur?.points ?: 0) + points))
    }

    suspend fun setHighlight(book: Int, chapter: Int, verse: Int, color: Int?) {
        if (color == null) dao.deleteHighlight(book, chapter, verse)
        else {
            val id = dao.highlightId(book, chapter, verse) ?: 0
            dao.upsertHighlight(Highlight(id = id, book = book, chapter = chapter, verse = verse, color = color))
        }
    }

    /** Una sola vez tras actualizar a la 1.7: lo ya marcado cuenta como premiado. */
    suspend fun seedAwardsIfNeeded() {
        if (dao.awardCount() > 0) return
        val enr = dao.dumpEnrollments().associate { it.planId to it.startDay }
        val keys = dao.dumpChaptersRead().map { "ch:${it.book}:${it.chapter}" } +
            dao.dumpPlanDays().mapNotNull { d -> enr[d.planId]?.let { "plan:${d.planId}:$it:${d.day}" } }
        if (keys.isNotEmpty()) dao.insAwards(keys.map { PointAward(it) })
    }

    /** Otorga puntos solo la primera vez para esa clave. Devuelve true si los dio. */
    private suspend fun award(key: String, points: Int): Boolean {
        if (dao.insertAward(PointAward(key)) == -1L) return false
        addPoints(points); return true
    }

    /** Marca o desmarca un capítulo. Devuelve true si se ganaron puntos (solo la primera vez que se lee). */
    suspend fun markChapterRead(book: Int, chapter: Int, read: Boolean): Boolean {
        if (!read) { dao.unmarkRead(book, chapter); return false }
        if (dao.markRead(ChapterRead(book, chapter)) == -1L) return false
        return award("ch:$book:$chapter", Points.CHAPTER)
    }

    /** Marca un elemento devocional de hoy. Devuelve true si se acaba de completar (y sumó puntos). */
    suspend fun markDevotional(type: String): Boolean {
        if (dao.insertDevotional(DevotionalDone(today(), type)) == -1L) return false
        addPoints(Points.DEVOTIONAL); return true
    }

    suspend fun saveQuiz(correct: Int, total: Int): Boolean {
        val inserted = dao.insertQuizDay(QuizDay(today(), correct, total)) != -1L
        if (inserted) addPoints(correct * Points.QUIZ_CORRECT + if (correct == total) Points.QUIZ_PERFECT_BONUS else 0)
        return inserted
    }

    suspend fun practicePoints(correct: Int) = addPoints(correct * 2)

    /** Marca un día del plan. El premio permanece estable al pausar y reprogramar. */
    suspend fun markPlanDay(planId: Int, day: Int, done: Boolean): Boolean {
        if (!done) { dao.unmarkPlanDay(planId, day); return false }
        if (dao.markPlanDay(PlanDayDone(planId, day)) == -1L) return false
        if (dao.awardCountMatching("plan:$planId:%:$day") > 0) return false
        return award("plan:$planId:fixed:$day", Points.PLAN_DAY)
    }

    /** Pausar conserva todos los días; reanudar ajusta el calendario al primer día pendiente. */
    suspend fun enroll(planId: Int) = db.withTransaction {
        val previous = dao.enrollment(planId)
        if (previous == null) dao.upsertEnrollment(PlanEnrollment(planId, today(), true))
        else if (!previous.active) {
            val done = dao.dumpPlanDays().filter { it.planId == planId }.map { it.day }.toSet()
            val firstPending = generateSequence(1) { it + 1 }.first { it !in done }
            dao.upsertEnrollment(previous.copy(active = true, startDay = today() - firstPending + 1))
        }
    }
    suspend fun pausePlan(planId: Int) = db.withTransaction {
        dao.enrollment(planId)?.let { dao.upsertEnrollment(it.copy(active = false)) }
    }
    /** Solo se invoca tras confirmación explícita de reinicio. */
    suspend fun leavePlan(planId: Int) = db.withTransaction {
        dao.deleteEnrollment(planId); dao.clearPlanDays(planId)
    }

    suspend fun saveStudy(s: Study): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        if (s.id == 0L) {
            addPoints(Points.STUDY); dao.insertStudy(s.copy(created = now, updated = now))
        } else {
            val previous = dao.study(s.id)
            val history = if (previous != null && StudyHistory.changed(previous, s)) StudyHistory.record(previous)
                else previous?.historyJson ?: s.historyJson
            dao.upsertStudy(s.copy(updated = now, historyJson = history)); s.id
        }
    }

    /** Agrega una conexión al estudio sin sustituir las referencias ya escritas. */
    suspend fun appendStudyConnection(id: Long, line: String): Boolean = db.withTransaction {
        val study = dao.study(id) ?: return@withTransaction false
        if (study.crossReferences.lineSequence().any { it.trim() == line.trim() }) return@withTransaction true
        saveStudy(study.copy(crossReferences = listOf(study.crossReferences.trimEnd(), line.trim()).filter { it.isNotBlank() }.joinToString("\n")))
        true
    }

    suspend fun createTopic(name: String, description: String, color: Int): Long =
        dao.insertTopic(UserTopic(name = name.trim(), description = description.trim(), color = color))

    /** Añade versículos a un tema al final de la lista (en el orden en que el usuario los agrega). */
    suspend fun addToTopic(topicId: Long, book: Int, chapter: Int, verse: Int, verseEnd: Int) {
        val pos = dao.maxTopicPosition(topicId) + 1
        dao.addTopicVerse(TopicVerse(topicId = topicId, book = book, chapter = chapter, verse = verse, verseEnd = verseEnd, position = pos))
    }

    /** Guarda el orden elegido arrastrando: ids en el nuevo orden. */
    suspend fun reorderTopic(ids: List<Long>) = db.withTransaction { ids.forEachIndexed { i, id -> dao.setTopicVersePosition(id, i + 1) } }

    /** Reordena un tema según el orden bíblico (Génesis → Apocalipsis). */
    suspend fun sortTopicByBook(topicId: Long) =
        reorderTopic(dao.topicVersesNow(topicId).sortedWith(compareBy({ it.book }, { it.chapter }, { it.verse })).map { it.id })

    suspend fun deleteTopic(id: Long) = db.withTransaction { dao.deleteTopicVerses(id); dao.deleteTopic(id) }

    suspend fun createTag(name: String): Long {
        val n = name.trim().removePrefix("#")
        return dao.tagId(n) ?: dao.insertTag(Tag(name = n))
    }

    suspend fun deleteTag(id: Long) = db.withTransaction { dao.deleteTagVerses(id); dao.deleteTag(id) }

    /** Borra una etiqueta y devuelve cómo restaurarla (para «Deshacer»). */
    suspend fun deleteTagWithUndo(id: Long): (suspend () -> Unit) {
        val tag = dao.tagNow(id); val verses = dao.tagVersesNow(id)
        deleteTag(id)
        return { if (tag != null) db.withTransaction { dao.insTags(listOf(tag)); dao.insTagVerses(verses) } }
    }

    suspend fun addMemory(book: Int, chapter: Int, verse: Int, verseEnd: Int) =
        dao.addMemory(MemoryVerse(book = book, chapter = chapter, verse = verse, verseEnd = verseEnd, nextReview = today()))

    /** Registra un repaso con el algoritmo SM-2 (calidad 0..3: otra vez, difícil, bien, fácil). */
    suspend fun reviewMemory(m: MemoryVerse, grade: Int) {
        val next = Sm2.review(m, grade, today())
        dao.upsertMemory(next)
        if (grade >= Sm2.HARD) addPoints(Points.MEMORY)
    }

    /** Compatibilidad: «lo sabía» = bien, «no lo sabía» = otra vez. */
    suspend fun reviewMemory(m: MemoryVerse, knew: Boolean) = reviewMemory(m, if (knew) Sm2.GOOD else Sm2.AGAIN)

    /** Reemplaza los resaltados de palabras de un versículo. ranges = pares (inicio, fin) de índices de palabra con su color. */
    suspend fun setWordHighlights(version: String, book: Int, chapter: Int, verse: Int, ranges: List<Triple<Int, Int, Int>>) = db.withTransaction {
        dao.clearWordHighlights(version, book, chapter, verse)
        ranges.forEach { (s, e, col) -> dao.insertWordHighlight(WordHighlight(version = version, book = book, chapter = chapter, verse = verse, wordStart = s, wordEnd = e, color = col)) }
    }

    suspend fun exportJson(): String = db.withTransaction { json.encodeToString(Backup.serializer(), Backup(
        highlights = dao.dumpHighlights(), notes = dao.dumpNotes(), bookmarks = dao.dumpBookmarks(),
        topics = dao.dumpTopics(), topicVerses = dao.dumpTopicVerses(), tags = dao.dumpTags(), tagVerses = dao.dumpTagVerses(),
        chaptersRead = dao.dumpChaptersRead(), enrollments = dao.dumpEnrollments(), planDays = dao.dumpPlanDays(),
        activity = dao.dumpActivity(), quizDays = dao.dumpQuizDays(), devotional = dao.dumpDevotional(), studies = dao.dumpStudies(),
        reflections = dao.dumpReflections(), memory = dao.dumpMemory(), wordHighlights = dao.dumpWordHighlights(),
        journal = dao.dumpJournal(), awards = dao.dumpAwards(), quizSeen = dao.dumpQuizSeen()
    )) }

    fun parseBackup(text: String): Backup = json.decodeFromString(Backup.serializer(), text).also {
        require(it.app == "BibliaEstudio" && it.version in 1..3) { "Formato de respaldo no compatible" }
        val topics = it.topics.map { topic -> topic.id }.toHashSet()
        val tags = it.tags.map { tag -> tag.id }.toHashSet()
        require(it.topicVerses.all { verse -> verse.topicId in topics }) { "Hay temas sin referencia válida" }
        require(it.tagVerses.all { verse -> verse.tagId in tags }) { "Hay etiquetas sin referencia válida" }
    }

    /** Transacción única: copia previa, fusión opcional y restauración atómica. */
    suspend fun importJson(text: String, merge: Boolean = false, before: (suspend (String) -> Unit)? = null): Int {
        val incoming = parseBackup(text)
        return db.withTransaction {
            val previous = if (merge || before != null) exportJson() else null
            if (previous != null) before?.invoke(previous)
            val b = if (merge) mergeBackups(parseBackup(requireNotNull(previous)), incoming) else incoming
            db.clearAllTables()
            dao.insHighlights(b.highlights); dao.insNotes(b.notes); dao.insBookmarks(b.bookmarks)
            dao.insTopics(b.topics); dao.insTopicVerses(b.topicVerses); dao.insTags(b.tags); dao.insTagVerses(b.tagVerses)
            dao.insChaptersRead(b.chaptersRead); dao.insEnrollments(b.enrollments); dao.insPlanDays(b.planDays)
            dao.insActivity(b.activity); dao.insQuizDays(b.quizDays); dao.insDevotional(b.devotional); dao.insStudies(b.studies)
            dao.insReflections(b.reflections); dao.insMemory(b.memory); dao.insWordHighlights(b.wordHighlights); dao.insJournal(b.journal); dao.insAwards(b.awards); dao.insQuizSeen(b.quizSeen)
            b.highlights.size + b.notes.size + b.topicVerses.size + b.studies.size
        }
    }
}
