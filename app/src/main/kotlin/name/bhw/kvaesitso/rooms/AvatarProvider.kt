package name.bhw.kvaesitso.rooms

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.FileNotFoundException

/** Serves room avatars as SVG. */
class AvatarProvider : ContentProvider() {

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("Read-only")
        val store = RoomStore.get(context!!)
        val id = uri.pathSegments.firstOrNull()
        val room = store.rooms()?.find { it.id == id } ?: throw FileNotFoundException(uri.toString())
        return ParcelFileDescriptor.open(store.avatar(room), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun onCreate() = true
    override fun getType(uri: Uri) = "image/svg+xml"
    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        /** The address changes with the image, so the launcher's image cache stays right. */
        fun uri(room: Room): Uri = Uri.Builder()
            .scheme("content")
            .authority("name.bhw.kvaesitso.rooms.avatars")
            .appendPath(room.id)
            .appendQueryParameter("svg", room.avatar ?: room.name)
            .build()
    }
}
