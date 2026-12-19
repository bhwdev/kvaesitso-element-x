package name.bhw.kvaesitso.rooms

import org.junit.Assert.assertEquals
import org.junit.Test

class RoomMatcherTest {
    private fun room(name: String, activity: Long = 0, alias: String? = null) =
        Room("!$name", name, alias, null, activity)

    private fun List<Room>.find(query: String) = matching(query).map { it.name }

    @Test
    fun ignoresCaseAndAccents() {
        val rooms = listOf(room("José Álvarez"), room("Family – Überlingen"))
        assertEquals(listOf("José Álvarez"), rooms.find("jose alv"))
        assertEquals(listOf("Family – Überlingen"), rooms.find("ÜBER"))
    }

    @Test
    fun needsEveryWordInAnyOrder() {
        val rooms = listOf(room("Parish Council"), room("Council of Trent"))
        assertEquals(listOf("Parish Council"), rooms.find("council par"))
        assertEquals(emptyList<String>(), rooms.find("council nicaea"))
    }

    @Test
    fun ranksPrefixThenWordStartThenInsideThenActivity() {
        val rooms = listOf(
            room("Comrades", 9), room("Old Mario", 5), room("Mar", 1), room("Grammar", 8), room("Marian", 2),
        )
        assertEquals(listOf("Marian", "Mar", "Old Mario", "Grammar"), rooms.find("mar"))
    }

    @Test
    fun findsByAlias() =
        assertEquals(listOf("Lobby"), listOf(room("Lobby", alias = "#welcome:x.org")).find("welcome"))

    @Test
    fun blankQueryFindsNothing() = assertEquals(emptyList<String>(), listOf(room("A")).find("  "))

    @Test
    fun roomListSurvivesStorage() {
        val rooms = listOf(Room("!a:b", "Näme \"q\"", "#a:b", "mxc://b/c", 7), room("B"))
        assertEquals(rooms, RoomStore.decode(RoomStore.encode(rooms)))
    }
}
