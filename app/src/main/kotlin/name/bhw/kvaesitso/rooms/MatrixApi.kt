package name.bhw.kvaesitso.rooms

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Session(val homeserver: String, val userId: String, val token: String)

data class Room(
    val id: String,
    val name: String,
    val alias: String?,
    val avatar: String?,
    /** Orders rooms by recent activity; larger is later. */
    val activity: Long,
)

class MatrixException(val status: Int, val code: String?, message: String) : IOException(message)

/** The few client-server calls the plugin needs. All of them block. */
class MatrixApi(homeserver: String, private val token: String? = null) {
    private val base = homeserver.trimEnd('/')

    fun login(userId: String, password: String): Session {
        val reply = post("/_matrix/client/v3/login", buildJsonObject {
            put("type", "m.login.password")
            putJsonObject("identifier") {
                put("type", "m.id.user")
                put("user", userId)
            }
            put("password", password)
            put("initial_device_display_name", "Kvaesitso room search")
        })
        return Session(
            homeserver = base,
            userId = reply.string("user_id") ?: throw IOException("Login reply has no user_id"),
            token = reply.string("access_token") ?: throw IOException("Login reply has no access_token"),
        )
    }

    fun logout() {
        post("/_matrix/client/v3/logout", JsonObject(emptyMap()))
    }

    /**
     * Every joined room, through simplified sliding sync (MSC4186): unlike /sync, it returns
     * names the server has already worked out, including those of unnamed direct chats.
     */
    fun joinedRooms(): List<Room> {
        val found = LinkedHashMap<String, JsonObject>()
        var pos: String? = null
        var start = 0
        do {
            val query = "?timeout=0" + pos?.let { "&pos=" + URLEncoder.encode(it, "UTF-8") }.orEmpty()
            val reply = post(SLIDING_SYNC + query, syncRequest(start))
            pos = reply.string("pos") ?: throw IOException("Sync reply has no pos")
            reply.obj("rooms")?.forEach { (id, room) ->
                if (room is JsonObject) found.putIfAbsent(id, room)
            }
            val count = (reply.obj("lists")?.obj("all")?.get("count") as? JsonPrimitive)?.intOrNull
                ?: throw IOException("Sync reply has no room count")
            start += PAGE
        } while (start < count)
        return found.mapNotNull { (id, room) -> parseRoom(id, room, found.keys) }
    }

    /** A square thumbnail of the mxc:// image [mxc]. */
    fun thumbnail(mxc: String, size: Int): ByteArray {
        val path = mxc.removePrefix("mxc://")
        return open("/_matrix/client/v1/media/thumbnail/$path?width=$size&height=$size&method=crop")
            .read { it.readBytes() }
    }

    private fun get(path: String): JsonObject? = open(path).read { jsonOrNull(it.readBytes().decodeToString()) }

    private fun syncRequest(start: Int) = buildJsonObject {
        put("conn_id", "kvaesitso")
        putJsonObject("lists") {
            putJsonObject("all") {
                putJsonArray("ranges") { addJsonArray { add(start); add(start + PAGE - 1) } }
                put("timeline_limit", 0)
                putJsonArray("required_state") {
                    for (type in listOf("m.room.create", "m.room.canonical_alias", "m.room.tombstone")) {
                        addJsonArray { add(type); add("") }
                    }
                }
                putJsonObject("filters") {
                    put("is_invite", false)
                    putJsonArray("not_room_types") { add("m.space") }
                }
            }
        }
    }

    private fun parseRoom(id: String, room: JsonObject, joined: Set<String>): Room? {
        val state = (room["required_state"] as? JsonArray).orEmpty()
            .filterIsInstance<JsonObject>()
            .associate { it.string("type") to it.obj("content") }
        if (state["m.room.create"]?.string("type") == "m.space") return null
        if (state["m.room.tombstone"]?.string("replacement_room") in joined) return null

        val alias = state["m.room.canonical_alias"]?.string("alias")
        val heroes = (room["heroes"] as? JsonArray).orEmpty()
            .filterIsInstance<JsonObject>()
            .mapNotNull { it.string("displayname") ?: it.string("user_id") }
        val name = room.string("name")?.trim()?.ifEmpty { null }
            ?: alias
            ?: heroes.joinToString(", ").ifEmpty { null }
            ?: return null
        return Room(
            id = id,
            name = name,
            alias = alias,
            avatar = room.string("avatar")?.takeIf { it.startsWith("mxc://") },
            activity = (room["bump_stamp"] as? JsonPrimitive)?.longOrNull ?: 0,
        )
    }

    private fun post(path: String, body: JsonObject): JsonObject {
        val connection = open(path)
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        val bytes = body.toString().toByteArray()
        return connection.read(send = { it.outputStream.use { out -> out.write(bytes) } }) {
            Json.parseToJsonElement(it.readBytes().decodeToString()) as JsonObject
        }
    }

    private fun open(path: String) = (URL(base + path).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        token?.let { setRequestProperty("Authorization", "Bearer $it") }
    }

    private fun <T> HttpURLConnection.read(
        send: (HttpURLConnection) -> Unit = {},
        parse: (InputStream) -> T,
    ): T {
        try {
            send(this)
            if (responseCode != 200) {
                val error = errorStream?.use { it.readBytes().decodeToString() }?.let(::jsonOrNull)
                throw MatrixException(
                    responseCode,
                    error?.string("errcode"),
                    error?.string("error") ?: "HTTP $responseCode",
                )
            }
            return inputStream.use(parse)
        } finally {
            disconnect()
        }
    }

    companion object {
        private const val SLIDING_SYNC = "/_matrix/client/unstable/org.matrix.simplified_msc3575/sync"
        private const val PAGE = 200

        /** The homeserver address behind a Matrix ID's server name, from its .well-known file. */
        fun discover(userId: String): String {
            val server = userId.substringAfter(':', "")
            require(userId.startsWith("@") && server.isNotEmpty()) { "Matrix ID must look like @name:server" }
            val wellKnown = try {
                MatrixApi("https://$server").get("/.well-known/matrix/client")
            } catch (_: IOException) {
                null
            }
            return wellKnown?.obj("m.homeserver")?.string("base_url")?.trimEnd('/') ?: "https://$server"
        }
    }
}

private fun jsonOrNull(text: String): JsonObject? =
    runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()

internal fun JsonObject.obj(key: String) = get(key) as? JsonObject

internal fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
