package name.bhw.kvaesitso.rooms

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import de.mm20.launcher2.sdk.PluginState

/** What the two plugin providers share. */
internal class RoomSearch(private val context: Context) {
    private val store = RoomStore.get(context)

    fun state(): PluginState {
        val session = store.session
            ?: return PluginState.SetupRequired(
                Intent(context, SettingsActivity::class.java),
                "Sign in to your Matrix account",
            )
        return PluginState.Ready("${store.rooms()?.size ?: 0} rooms of ${session.userId}")
    }

    fun search(query: String): List<Room> {
        if (store.session == null) return emptyList()
        // The search goes to the local list, never to the server, so it does not depend on the
        // launcher's "online results" switch.
        val rooms = store.rooms()
        if (rooms == null || store.isStale) RefreshService.schedule(context)
        return rooms.orEmpty().matching(query)
    }

    /**
     * The room with this ID, or null if it has been left. The launcher forgets a pinned room it
     * cannot restore, so this must not depend on the network or on being signed in, only on the
     * stored list, which is deleted by signing out alone.
     */
    fun get(id: String): Room? = store.rooms()?.find { it.id == id }

    /** The avatar's address, readable by [launcher] only. */
    fun avatarUri(room: Room, launcher: String?): Uri {
        val uri = AvatarProvider.uri(room)
        try {
            if (launcher != null) {
                context.grantUriPermission(launcher, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (e: SecurityException) {
            Log.w("ElementXRooms", "Cannot share the avatar with $launcher", e)
        }
        return uri
    }
}

/** Element X opens matrix: links to joined rooms (MSC2312). */
internal fun Room.link(): Uri = Uri.parse("matrix:roomid/" + Uri.encode(id.removePrefix("!"), ":"))
