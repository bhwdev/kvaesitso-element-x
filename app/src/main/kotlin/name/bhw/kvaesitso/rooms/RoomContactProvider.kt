package name.bhw.kvaesitso.rooms

import de.mm20.launcher2.plugin.config.QueryPluginConfig
import de.mm20.launcher2.plugin.config.StorageStrategy
import de.mm20.launcher2.sdk.PluginState
import de.mm20.launcher2.sdk.base.GetParams
import de.mm20.launcher2.sdk.base.SearchParams
import de.mm20.launcher2.sdk.contacts.Contact
import de.mm20.launcher2.sdk.contacts.ContactProvider

/** Rooms as contacts: listed above files, but a tap opens a card rather than the room. */
class RoomContactProvider : ContactProvider(QueryPluginConfig(StorageStrategy.StoreReference)) {
    private val rooms by lazy { RoomSearch(context!!) }

    override suspend fun getPluginState(): PluginState = rooms.state()

    override suspend fun search(query: String, params: SearchParams): List<Contact> {
        val launcher = callingPackage
        return rooms.search(query).map { it.toContact(launcher) }
    }

    override suspend fun get(id: String, params: GetParams): Contact? {
        val launcher = callingPackage
        return rooms.get(id)?.toContact(launcher)
    }

    private fun Room.toContact(launcher: String?) = Contact(
        id = id,
        uri = link(),
        name = name,
        photoUri = rooms.avatarUri(this, launcher),
    )
}
