package com.biblia.estudio.domain

/** Construye expresiones FTS4 sin pasar puntuación arbitraria al motor. */
object SearchQuery {
    private val token = Regex("[\\p{L}\\p{N}]+")
    private val operators = setOf("AND", "OR", "NOT")
    fun build(input: String, exact: Boolean = false, boolean: Boolean = false): String {
        val words = token.findAll(input.take(1000)).map { it.value }.take(50).toList()
        if (words.isEmpty()) return ""
        if (exact) return "\"" + words.joinToString(" ") + "\""
        if (!boolean) return words.joinToString(" ") { it.lowercase(java.util.Locale.ROOT) + "*" }
        val parts = mutableListOf<String>()
        var expectWord = true
        for (word in words) {
            if (word in operators && !expectWord) {
                parts.add(word); expectWord = true
            } else if (word !in operators) {
                if (!expectWord) parts.add("AND")
                parts.add(word.lowercase(java.util.Locale.ROOT) + "*")
                expectWord = false
            }
        }
        if (expectWord && parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
        return parts.joinToString(" ")
    }
}
