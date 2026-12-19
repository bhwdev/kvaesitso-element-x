package name.bhw.kvaesitso.rooms

import java.util.Base64

/*
 * https://github.com/MM2-0/Kvaesitso/issues/2122
 * Avatars are SVG because Kvaesitso (1.42.1) crashes on any other plugin thumbnail: it lets Coil
 * decode them to hardware bitmaps, then draws those on a software canvas. An SVG is itself drawn
 * on a software canvas. Should it ever fail to load, the launcher shows its placeholder icon.
 */

private const val SIZE = RoomStore.AVATAR_SIZE

private fun svg(content: String) =
    "<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" " +
        "viewBox=\"0 0 $SIZE $SIZE\" width=\"$SIZE\" height=\"$SIZE\">$content</svg>"

/** The bitmap file [image] as an SVG, on white in case it is transparent. */
internal fun pictureSvg(image: ByteArray): String = svg(
    "<rect width=\"$SIZE\" height=\"$SIZE\" fill=\"#ffffff\"/>" +
        "<image width=\"$SIZE\" height=\"$SIZE\" preserveAspectRatio=\"xMidYMid slice\" " +
        "xlink:href=\"data:image/png;base64,${Base64.getEncoder().encodeToString(image)}\"/>"
)

/** The first letter of [name] on a colour that depends on [id]. */
internal fun initialSvg(id: String, name: String): String {
    val start = name.indices.firstOrNull { Character.isLetterOrDigit(name.codePointAt(it)) } ?: 0
    val letter = String(Character.toChars(name.codePointAt(start))).uppercase()
        .replace("&", "&amp;").replace("<", "&lt;")
    val color = COLORS[Math.floorMod(id.hashCode(), COLORS.size)]
    return svg(
        "<rect width=\"$SIZE\" height=\"$SIZE\" fill=\"$color\"/>" +
            "<text x=\"${SIZE / 2}\" y=\"${SIZE * 0.68}\" font-size=\"${SIZE / 2}\" " +
            "font-family=\"sans-serif\" text-anchor=\"middle\" fill=\"#ffffff\">$letter</text>"
    )
}

private val COLORS = listOf(
    "#8a4b4b", "#8a6a3a", "#5f7a3a", "#3a7a5a", "#3a7480", "#465f94", "#6a4f94", "#8a4b78",
)
