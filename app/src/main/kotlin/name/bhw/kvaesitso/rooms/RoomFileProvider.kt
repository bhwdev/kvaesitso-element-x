package name.bhw.kvaesitso.rooms

import de.mm20.launcher2.plugin.config.QueryPluginConfig
import de.mm20.launcher2.plugin.config.StorageStrategy
import de.mm20.launcher2.sdk.PluginState
import de.mm20.launcher2.sdk.base.GetParams
import de.mm20.launcher2.sdk.base.SearchParams
import de.mm20.launcher2.sdk.files.File
import de.mm20.launcher2.sdk.files.FileProvider

/** Rooms as "files", the plugin result type that launches on a single tap. */
class RoomFileProvider : FileProvider(QueryPluginConfig(StorageStrategy.StoreReference)) {
    private val rooms by lazy { RoomSearch(context!!) }

    override suspend fun getPluginState(): PluginState = rooms.state()

    override suspend fun search(query: String, params: SearchParams): List<File> {
        val launcher = callingPackage
        return rooms.search(query).map { it.toFile(launcher) }
    }

    override suspend fun get(id: String, params: GetParams): File? {
        val launcher = callingPackage
        return rooms.get(id)?.toFile(launcher)
    }

    private fun Room.toFile(launcher: String?) = File(
        id = id,
        uri = link(),
        displayName = name,
        mimeType = "application/vnd.matrix.room",
        size = 0,
        path = alias ?: id,
        // Not a folder, but this hides the meaningless "0 B" in the details.
        isDirectory = true,
        thumbnailUri = rooms.avatarUri(this, launcher),
    )
}
