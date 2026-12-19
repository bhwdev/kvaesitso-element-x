package name.bhw.kvaesitso.rooms

import android.app.Application
import android.app.job.JobScheduler
import android.content.ContentProvider
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Looper
import coil.ImageLoader
import coil.decode.SvgDecoder
import coil.request.ErrorResult
import coil.request.ImageRequest
import de.mm20.launcher2.sdk.permissions.PluginPermissionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Queries the providers as the launcher does. Needs the homeserver of [MatrixApiTest]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProviderTest {
    private val launcher = "de.mm20.launcher2.release"
    private val context: Application = RuntimeEnvironment.getApplication()
    private val resolver = context.contentResolver

    private inline fun <reified T : ContentProvider> provider(authority: String): String {
        val provider = Robolectric.buildContentProvider(T::class.java).create(authority).get()
        shadowOf(provider).setCallingPackage(launcher)
        return authority
    }

    private fun search(authority: String, query: String): List<Map<String, String?>> =
        resolver.query(Uri.parse("content://$authority/search?query=$query&network=false&lang=en"), null, null, null)!!
            .use { it.rows() }

    private fun get(authority: String, id: String) =
        resolver.query(Uri.parse("content://$authority").buildUpon().appendPath("root").appendPath(id).build(), null, null, null)!!
            .use { it.rows() }

    private fun state(authority: String) =
        resolver.call(Uri.parse("content://$authority"), "getState", null, null)!!

    private fun Cursor.rows() = buildList {
        while (moveToNext()) add(columnNames.associateWith { getString(getColumnIndexOrThrow(it)) })
    }

    /** The colour in a corner of the thumbnail, loaded and drawn as Kvaesitso does it. */
    private fun cornerColor(uri: String?): String {
        val loader = ImageLoader.Builder(context).components { add(SvgDecoder.Factory()) }.build()
        val request = ImageRequest.Builder(context).data(Uri.parse(uri)).size(150).build()
        // Coil returns to the main thread, which is this one, so keep its queue running.
        val loading = CoroutineScope(Dispatchers.IO).async { loader.execute(request) }
        val deadline = System.nanoTime() + 20_000_000_000
        while (!loading.isCompleted) {
            check(System.nanoTime() < deadline) { "The thumbnail does not load" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        val result = runBlocking { loading.await() }
        if (result is ErrorResult) throw result.throwable
        val drawable = result.drawable as BitmapDrawable
        assertEquals(Bitmap.Config.ARGB_8888, drawable.bitmap.config)
        val canvas = Bitmap.createBitmap(150, 150, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, 150, 150)
        drawable.draw(Canvas(canvas))
        return "%08x".format(canvas.getPixel(5, 5))
    }

    @Test
    fun servesTheLauncher() {
        val server = System.getenv("MATRIX_TEST_SERVER").orEmpty()
        assumeTrue(server.isNotEmpty())
        val files = provider<RoomFileProvider>("name.bhw.kvaesitso.rooms.files")
        val contacts = provider<RoomContactProvider>("name.bhw.kvaesitso.rooms.contacts")
        provider<AvatarProvider>("name.bhw.kvaesitso.rooms.avatars")
        val store = RoomStore.get(context)
        val jobs = context.getSystemService(JobScheduler::class.java)

        assertThrows(SecurityException::class.java) { search(files, "parish") }
        PluginPermissionManager(context).grantPermission(launcher)
        assertEquals("SetupRequired", state(files).getString("type"))
        assertEquals(emptyList<Any>(), search(files, "parish"))

        store.signIn(
            MatrixApi(server).login(System.getenv("MATRIX_TEST_USER")!!, System.getenv("MATRIX_TEST_PASSWORD")!!)
        )
        assertEquals(emptyList<Any>(), search(files, "parish"))
        assertEquals("a first search asks for the list", 1, jobs.allPendingJobs.size)
        jobs.cancelAll()
        store.refresh()
        assertEquals("Ready", state(files).getString("type"))

        val file = search(files, "cil%20par").single()
        assertEquals("Parish Council", file["display_name"])
        assertTrue(file["uri"], file["uri"]!!.matches(Regex("matrix:roomid/[\\w-]{43}")))
        val color = Regex("fill=\"#(\\w+)\"").find(initialSvg(file["id"]!!, "Parish Council"))!!.groupValues[1]
        assertEquals("drawn initial", "ff$color", cornerColor(file["thumbnail_uri"]))
        assertEquals("a fresh list is not fetched again", 0, jobs.allPendingJobs.size)

        val contact = search(contacts, "alvarez").single()
        assertEquals("José Álvarez", contact["name"])
        val pictured = search(contacts, "with%20avatar").single()
        assertEquals("downloaded avatar", "ffff0000", cornerColor(pictured["photo_uri"]))

        File(context.filesDir, "rooms.json").setLastModified(1)
        assertEquals(1, search(files, "parish").size)
        assertEquals("a stale list is", 1, jobs.allPendingJobs.size)

        // The server ends the session: search stops, but pinned rooms can still be restored.
        val session = store.session!!
        MatrixApi(session.homeserver, session.token).logout()
        assertThrows(MatrixException::class.java) { store.refresh() }
        assertNull(store.session)
        assertEquals("SetupRequired", state(files).getString("type"))
        assertEquals("Parish Council", get(files, file["id"]!!).single()["display_name"])
        assertEquals(emptyList<Any>(), get(files, "!gone"))

        store.signOut()
        assertEquals(emptyList<Any>(), get(files, file["id"]!!))
        assertNotNull(Robolectric.buildActivity(SettingsActivity::class.java).setup().get())
    }
}
