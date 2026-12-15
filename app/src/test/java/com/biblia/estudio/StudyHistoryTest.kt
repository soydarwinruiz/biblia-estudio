package com.biblia.estudio

import com.biblia.estudio.data.user.*
import org.junit.Assert.*
import org.junit.Test

class StudyHistoryTest {
    @Test fun restoreDoesNotEmbedRecursiveHistory() {
        val first = Study(id=7, title="Primera", book=43, chapter=3, verse=16, chapterEnd=3, verseEnd=16, created=1, updated=2)
        val second = first.copy(title="Segunda", historyJson=StudyHistory.record(first), updated=3)
        val history = StudyHistory.read(StudyHistory.record(second))
        assertEquals(listOf("Primera","Segunda"), history.map { it.snapshot.title })
        assertTrue(history.all { it.snapshot.historyJson.isBlank() })
        val restored = StudyHistory.restore(second, history.first())
        assertEquals(7L, restored.id); assertEquals("Primera", restored.title)
        assertEquals(second.historyJson, restored.historyJson)
    }
}
