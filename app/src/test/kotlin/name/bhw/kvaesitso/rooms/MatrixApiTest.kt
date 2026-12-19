package name.bhw.kvaesitso.rooms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** Runs against a homeserver: MATRIX_TEST_SERVER, with MATRIX_TEST_USER and MATRIX_TEST_PASSWORD. */
class MatrixApiTest {
    private val server = System.getenv("MATRIX_TEST_SERVER").orEmpty()
    private val user = System.getenv("MATRIX_TEST_USER").orEmpty()
    private val password = System.getenv("MATRIX_TEST_PASSWORD").orEmpty()

    @Before
    fun needsServer() = assumeTrue(server.isNotEmpty())

    @Test
    fun listsJoinedRooms() {
        val session = MatrixApi(server).login(user, password)
        val api = MatrixApi(session.homeserver, session.token)
        val rooms = api.joinedRooms()
        val names = rooms.map { it.name }

        assertEquals("no duplicates", rooms.size, rooms.distinctBy { it.id }.size)
        assertEquals(230, names.count { it.startsWith("Filler") })
        assertTrue("direct chat", "José Álvarez" in names)
        assertTrue("alias only", "#onlyalias:test.local" in names)
        assertEquals("upgraded room once", 1, names.count { it == "Upgraded" })
        for (absent in listOf("A Space", "Pending Invite", "Left Room")) assertTrue(absent, absent !in names)

        val avatar = rooms.single { it.name == "With Avatar" }.avatar!!
        val png = api.thumbnail(avatar, 192)
        assertEquals("PNG", png.copyOfRange(1, 4).decodeToString())

        // A second run on the same connection must list everything again, not just the changes.
        assertEquals(rooms.toSet(), api.joinedRooms().toSet())

        api.logout()
        val error = assertThrows(MatrixException::class.java) { api.joinedRooms() }
        assertEquals(401, error.status)
    }

    @Test
    fun rejectsWrongPassword() {
        val error = assertThrows(MatrixException::class.java) { MatrixApi(server).login(user, "wrong") }
        assertEquals("M_FORBIDDEN", error.code)
    }
}
