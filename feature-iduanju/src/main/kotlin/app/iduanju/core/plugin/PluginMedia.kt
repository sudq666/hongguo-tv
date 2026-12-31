package app.iduanju.core.plugin

import app.iduanju.core.util.Base64Codec
import org.json.JSONObject

/**
 * PluginMedia refs: plugin images are `idjimg://<plugin>/<b64url({"u","h","t"})>` so each fetch is checked against that
 * plugin's media allow-list, carries only allowed headers, and applies declared transforms (stripes / aes) natively.
 */
object PluginMedia {
    const val scheme = "idjimg://"
    data class Ref(val plugin: String, val url: String, val headers: Map<String, String>, val transform: JSONObject?)
    fun ref(plugin: String, url: String, headers: Map<String, String> = emptyMap(), transform: JSONObject? = null): String {
        if (url.isEmpty()) return ""
        val o = JSONObject().put("u", url)
        headers.filterKeys { it.lowercase() in PluginOut.allowedHeaders }.takeIf { it.isNotEmpty() }?.let { o.put("h", JSONObject(it)) }
        if (transform != null && transform.length() > 0) o.put("t", transform)
        return scheme + plugin + "/" + Base64Codec.encodeUrlNoPadding(o.toString().toByteArray())
    }
    fun parse(ref: String): Ref? {
        if (!ref.startsWith(scheme)) return null
        val rest = ref.removePrefix(scheme); val i = rest.lastIndexOf('/'); if (i <= 0) return null
        val o = runCatching { JSONObject(String(Base64Codec.decodeUrl(rest.substring(i + 1)))) }.getOrNull() ?: return null
        val u = o.optString("u").ifEmpty { return null }
        val h = o.optJSONObject("h")?.let { x -> x.keys().asSequence().associateWith { x.optString(it) } } ?: emptyMap()
        return Ref(rest.substring(0, i), u, h, o.optJSONObject("t"))
    }
    /** JMComic stripe plan (hect0x7/JMComic-Crawler-Python decode_and_save): (srcY, dstY, height) per band. */
    fun stripes(h: Int, num: Int): List<Triple<Int, Int, Int>> {
        if (num <= 1 || h < num) return emptyList()
        val over = h % num
        return (0 until num).map { i ->
            var move = h / num; val ySrc = h - move * (i + 1) - over; var yDst = move * i
            if (i == 0) move += over else yDst += over
            Triple(ySrc, yDst, move)
        }
    }

    /** AES transform (stripes needs a bitmap and is done by the app). */
    fun aes(t: JSONObject, data: ByteArray): ByteArray {
        val enc = t.optString("keyEncoding", "utf8")
        val key = PluginHost.dec(t.optString("key"), enc); val iv = t.optString("iv").takeIf { it.isNotEmpty() }?.let { PluginHost.dec(it, enc) }
        val input = if (t.optString("encoding") == "base64") PluginHost.dec(String(data), "base64") else data
        return PluginHost.aes(false, t.optString("mode", "cbc"), key, iv, input, t.optString("padding", "pkcs7") != "none")
    }
    /** XOR transform for obfuscated covers (e.g. first N bytes XOR with repeating key, optional data URL unwrap). */
    fun xor(t: JSONObject, data: ByteArray): ByteArray {
        val enc = t.optString("keyEncoding", "utf8")
        val key = PluginHost.dec(t.optString("key"), enc)
        if (key.isEmpty()) return data
        val cap = if (t.has("maxBytes")) t.optInt("maxBytes", data.size) else data.size
        val n = minOf(maxOf(0, cap), data.size)
        val out = data.copyOf().also { b -> for (i in 0 until n) b[i] = (b[i].toInt() xor key[i % key.size].toInt()).toByte() }
        val head = String(out, 0, minOf(64, out.size), Charsets.UTF_8)
        if (t.optBoolean("dataUrl", false) || head.startsWith("data:image/", ignoreCase = true)) {
            val idx = head.indexOf(";base64,", ignoreCase = true)
            if (idx >= 0) {
                val offset = head.substring(0, idx + 8).toByteArray(Charsets.UTF_8).size
                val b64 = String(out, offset, out.size - offset, Charsets.UTF_8).replace(Regex("\\s+"), "")
                return PluginHost.dec(b64, "base64")
            }
        }
        return out
    }
}
