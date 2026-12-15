package com.biblia.estudio

import com.biblia.estudio.data.user.*
import org.junit.Assert.*
import org.junit.Test

class BackupMergeTest {
    private fun empty() = Backup(highlights = emptyList(), notes = emptyList(), bookmarks = emptyList(),
        topics = emptyList(), topicVerses = emptyList(), tags = emptyList(), tagVerses = emptyList(),
        chaptersRead = emptyList(), enrollments = emptyList(), planDays = emptyList(), activity = emptyList(),
        quizDays = emptyList(), devotional = emptyList(), studies = emptyList())

    @Test fun collidingIdsDoNotOverwriteNotesOrLinkWrongTopics() {
        val a = empty().copy(notes = listOf(VerseNote(1, 1, 1, 1, "local")),
            topics = listOf(UserTopic(1, "local")), topicVerses = listOf(TopicVerse(1, 1, 1, 1, 1)))
        val b = empty().copy(notes = listOf(VerseNote(1, 2, 1, 1, "importada")),
            topics = listOf(UserTopic(1, "importado")), topicVerses = listOf(TopicVerse(1, 1, 2, 1, 1)))
        val result = mergeBackups(a, b)
        assertEquals(setOf("local", "importada"), result.notes.map { it.text }.toSet())
        assertEquals(2, result.notes.map { it.id }.distinct().size)
        val imported = result.topics.first { it.name == "importado" }
        assertEquals(2, result.topicVerses.first { it.topicId == imported.id }.book)
        assertEquals(2, mergeBackups(result, b).notes.size)
    }

    @Test fun progressIsUnionAndPointsAreNotDuplicated() {
        val a = empty().copy(planDays = listOf(PlanDayDone(1, 1)), activity = listOf(ActivityDay(1, 20)))
        val b = empty().copy(planDays = listOf(PlanDayDone(1, 2)), activity = listOf(ActivityDay(1, 30)))
        val result = mergeBackups(a, b)
        assertEquals(setOf(1, 2), result.planDays.map { it.day }.toSet())
        assertEquals(30, result.activity.single().points)
    }
}
