package name.bhw.kvaesitso.rooms

import org.junit.Assert.assertEquals
import org.junit.Test
import javax.xml.parsers.DocumentBuilderFactory

class AvatarSvgTest {
    private fun letter(name: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(initialSvg("!id", name).byteInputStream())
        .getElementsByTagName("text").item(0).textContent

    @Test
    fun drawsTheFirstLetterOfAnyName() {
        assertEquals("P", letter("(parish)"))
        assertEquals("É", letter("élan"))
        assertEquals("&", letter("&"))
        assertEquals("<", letter("<>"))
        assertEquals("🎉", letter("🎉"))
        assertEquals("𝒜", letter("🎉𝒜"))
    }
}
