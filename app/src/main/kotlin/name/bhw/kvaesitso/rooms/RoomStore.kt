package name.bhw.kvaesitso.rooms

import android.content.Context
import android.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** The signed-in account and an on-disk copy of its room list. */
class RoomStore private constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val file = File(context.filesDir, "rooms.json")
    private val avatars = File(context.cacheDir, "avatars")

    @Volatile
    private var cached: List<Room>? = null

    var session: Session?
        get() {
            return Session(
                homeserver = prefs.getString("homeserver", null) ?: return null,
                userId = prefs.getString("user", null) ?: return null,
                token = prefs.getString("token", null) ?: return null,
            )
        }
        private set(value) {
            val edit = prefs.edit().clear()
            if (value != null) {
                edit.putString("homeserver", value.homeserver)
                edit.putString("user", value.userId)
                edit.putString("token", value.token)
            }
            edit.commit()
        }

    /** When the room list was last fetched, in Unix milliseconds; 0 if never. */
    val updated: Long get() = file.lastModified()

    val isStale: Boolean
        get() = System.currentTimeMillis() - updated !in 0..MAX_AGE

    /** The stored room list, or null if none has been fetched yet. */
    fun rooms(): List<Room>? {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: runCatching { decode(file.readText()) }.getOrNull()?.also { cached = it }
        }
    }

    /** Keeps the old list until [refresh] replaces it; see [RoomSearch.get]. */
    fun signIn(session: Session) {
        this.session = session
    }

    @Synchronized
    fun signOut() {
        session = null
        cached = null
        file.delete()
        avatars.deleteRecursively()
    }

    /** Fetches the room list. Throws and keeps the old list if any part of it fails. */
    @Synchronized
    fun refresh(): List<Room> {
        val session = session ?: throw IllegalStateException("Not signed in")
        val rooms = try {
            MatrixApi(session.homeserver, session.token).joinedRooms()
        } catch (e: MatrixException) {
            // The token is dead; the plugin then asks for a new sign-in. The list stays, so that
            // rooms pinned in the launcher survive.
            if (e.status == 401) this.session = null
            throw e
        }
        val partial = File(file.path + ".new")
        partial.writeText(encode(rooms))
        check(partial.renameTo(file)) { "Cannot replace $file" }
        cached = rooms
        return rooms
    }

    /** The avatar of [room] as an SVG file, downloaded on first use, or its initial if it has none. */
    fun avatar(room: Room): File {
        val session = session
        if (room.avatar != null && session != null) {
            try {
                return cachedAvatar(room.avatar) {
                    pictureSvg(MatrixApi(session.homeserver, session.token).thumbnail(room.avatar, AVATAR_SIZE))
                }
            } catch (e: IOException) {
                Log.w("ElementXRooms", "Cannot download an avatar", e)
            }
        }
        return cachedAvatar("${room.id} ${room.name}") { initialSvg(room.id, room.name) }
    }

    private fun cachedAvatar(key: String, svg: () -> String): File {
        val target = File(avatars, sha256(key) + ".svg")
        if (target.exists()) return target
        val content = svg()
        avatars.mkdirs()
        val partial = File.createTempFile("avatar", null, avatars)
        partial.writeText(content)
        partial.renameTo(target)
        return target
    }

    companion object {
        const val AVATAR_SIZE = 192
        private const val MAX_AGE = 15 * 60 * 1000L

        @Volatile
        private var instance: RoomStore? = null

        fun get(context: Context): RoomStore = instance ?: synchronized(this) {
            instance ?: RoomStore(context.applicationContext ?: context).also { instance = it }
        }

        internal fun encode(rooms: List<Room>): String = buildJsonArray {
            for (room in rooms) addJsonObject {
                put("id", room.id)
                put("name", room.name)
                put("alias", room.alias)
                put("avatar", room.avatar)
                put("activity", room.activity)
            }
        }.toString()

        internal fun decode(text: String): List<Room> =
            (Json.parseToJsonElement(text) as JsonArray).map {
                it as JsonObject
                Room(
                    id = it.string("id")!!,
                    name = it.string("name")!!,
                    alias = it.string("alias"),
                    avatar = it.string("avatar"),
                    activity = (it["activity"] as JsonPrimitive).longOrNull ?: 0,
                )
            }

        private fun sha256(text: String) = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}
