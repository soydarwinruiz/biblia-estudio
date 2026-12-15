package com.biblia.estudio.data.user

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer

@Serializable
data class StudyRevision(val at: Long, val snapshot: Study)

/** Historial local incluido en el respaldo del estudio; no contiene instantáneas recursivas. */
object StudyHistory {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val serializer = ListSerializer(StudyRevision.serializer())
    fun read(text: String): List<StudyRevision> = if (text.isBlank()) emptyList() else
        runCatching { json.decodeFromString(serializer, text) }.getOrDefault(emptyList()).takeLast(8)
    private fun content(s: Study) = s.copy(id = 0, created = 0, updated = 0, historyJson = "", archived = false)
    fun changed(a: Study, b: Study) = content(a) != content(b)
    fun record(previous: Study): String {
        val existing = read(previous.historyJson)
        if (existing.lastOrNull()?.let { !changed(it.snapshot, previous) } == true) return previous.historyJson
        val snapshot = StudyRevision(previous.updated, previous.copy(historyJson = ""))
        var history = (existing + snapshot).takeLast(8)
        var encoded = json.encodeToString(serializer, history)
        while (encoded.length > 1_000_000 && history.isNotEmpty()) {
            history = history.drop(1); encoded = json.encodeToString(serializer, history)
        }
        return encoded
    }
    fun restore(current: Study, revision: StudyRevision): Study = revision.snapshot.copy(
        id = current.id, created = current.created, updated = current.updated,
        archived = current.archived, historyJson = current.historyJson
    )
}
