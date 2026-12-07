package dev.fieldnote.server

import io.ktor.http.ContentType

/** A file of the web app, read from the classpath. */
internal class WebAsset(val bytes: ByteArray, val contentType: ContentType)

/** Serves the bundled web app with the right content types; WebAssembly must be `application/wasm`. */
internal object WebAssets {
    private val types = mapOf(
        "html" to ContentType.Text.Html,
        "js" to ContentType.Application.JavaScript,
        "mjs" to ContentType.Application.JavaScript,
        "wasm" to ContentType("application", "wasm"),
        "css" to ContentType.Text.CSS,
        "json" to ContentType.Application.Json,
        "map" to ContentType.Application.Json,
        "ttf" to ContentType("font", "ttf"),
        "png" to ContentType.Image.PNG,
        "svg" to ContentType.Image.SVG,
        "ico" to ContentType("image", "x-icon"),
        "xml" to ContentType.Application.Xml,
        "cvr" to ContentType.Application.OctetStream,
    )

    fun contentTypeOf(path: String): ContentType =
        types[path.substringAfterLast('.', "").lowercase()] ?: ContentType.Application.OctetStream

    fun load(root: String, path: String): WebAsset? {
        if (path.split('/').any { it == ".." || it.isEmpty() }) return null
        val resource = WebAssets::class.java.classLoader.getResource("$root/$path") ?: return null
        val bytes = resource.openStream().use { it.readBytes() }
        return WebAsset(bytes, contentTypeOf(path))
    }
}
