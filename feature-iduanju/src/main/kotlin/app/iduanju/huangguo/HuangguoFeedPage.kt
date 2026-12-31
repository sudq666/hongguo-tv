package app.iduanju.huangguo

import android.content.Context
import app.iduanju.core.huangguo.CoverCrypto
import okhttp3.Interceptor
import okhttp3.ResponseBody.Companion.toResponseBody

/** SharedPreferences-backed map for HuangguoClient's mirror memory (stv.huangguo.*). */
class PrefsMap(ctx: Context) : AbstractMutableMap<String, String>() {
    private val sp = ctx.getSharedPreferences("idj", Context.MODE_PRIVATE)
    override val entries: MutableSet<MutableMap.MutableEntry<String, String>>
        get() = sp.all.filter { it.key.startsWith("stv.huangguo.") && it.value is String }.map { java.util.AbstractMap.SimpleEntry(it.key, it.value as String) as MutableMap.MutableEntry<String, String> }.toMutableSet()
    override fun get(key: String): String? = sp.getString(key, null)
    override fun put(key: String, value: String): String? { val o = get(key); sp.edit().putString(key, value).apply(); return o }
    override fun remove(key: String): String? { val o = get(key); sp.edit().remove(key).apply(); return o }
}

/** Coil/OkHttp interceptor: decodes 黄果 obfuscated covers (iOS CoverStore + CoverCrypto). */
object CoverDecryptInterceptor : Interceptor {
    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val orig = chain.request()
        val req = orig.newBuilder().apply {
            if (orig.header("User-Agent").isNullOrEmpty()) header("User-Agent", BROWSER_UA)
            if (orig.header("Accept").isNullOrEmpty()) header("Accept", app.iduanju.data.CoverImageFormat.accept())
        }.build()
        val r = chain.proceed(req)
        val kind = CoverCrypto.kind(req.url.toString())
        if (kind == CoverCrypto.Kind.plain || !r.isSuccessful) return r
        val body = r.body ?: return r
        val bytes = runCatching { CoverCrypto.decrypt(body.bytes(), kind) }.getOrElse { return r.newBuilder().code(502).body(ByteArray(0).toResponseBody()).build() }
        return r.newBuilder().body(bytes.toResponseBody(body.contentType())).removeHeader("Content-Length").build()
    }
}
