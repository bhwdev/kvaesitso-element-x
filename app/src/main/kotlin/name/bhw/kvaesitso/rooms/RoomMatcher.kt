package name.bhw.kvaesitso.rooms

import java.text.Normalizer

private val marks = Regex("\\p{M}+")
private val whitespace = Regex("\\s+")

internal fun normalize(text: String) =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase()

/**
 * The rooms whose name or alias contains every word of [query], in any order and ignoring case and
 * accents. Names starting with the query come first, then matches at word starts, then the rest;
 * recently active rooms win ties.
 */
internal fun List<Room>.matching(query: String, limit: Int = 20): List<Room> {
    val phrase = normalize(query).trim()
    if (phrase.isEmpty()) return emptyList()
    val words = phrase.split(whitespace)
    return mapNotNull { room ->
        val name = normalize(room.name)
        val text = if (room.alias == null) name else name + " " + normalize(room.alias)
        val rank = when {
            name.startsWith(phrase) -> 0
            words.all { text.hasWordStarting(it) } -> 1
            words.all { it in text } -> 2
            else -> return@mapNotNull null
        }
        rank to room
    }
        .sortedWith(compareBy<Pair<Int, Room>> { it.first }.thenByDescending { it.second.activity })
        .take(limit)
        .map { it.second }
}

private fun String.hasWordStarting(word: String): Boolean {
    var at = indexOf(word)
    while (at >= 0) {
        if (at == 0 || !this[at - 1].isLetterOrDigit()) return true
        at = indexOf(word, at + 1)
    }
    return false
}
