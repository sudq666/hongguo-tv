package app.iduanju

import android.content.Context
import android.content.SharedPreferences
import app.iduanju.core.hongguo.HGNet
import app.iduanju.core.hongguo.HGPlayerDevice
import app.iduanju.core.hongguo.HongguoClient
import app.iduanju.core.huangguo.HuangguoClient as HuangguoCoreClient
import app.iduanju.huangguo.CoverDecryptInterceptor
import app.iduanju.huangguo.PrefsMap
import app.iduanju.huangguo.WebViewCookieJar
import app.iduanju.data.ContentFilterStore
import app.iduanju.data.HongguoWebAccount
import app.iduanju.data.LibraryStore
import app.iduanju.data.SettingsStore
import app.iduanju.plugin.PluginAccountManager
import app.iduanju.plugin.PluginImageFetcher
import app.iduanju.plugin.PluginStore
import app.iduanju.update.AppUpdater

/**
 * 短剧模块门面（新单仓架构）：不再是独立 Application，由宿主在开发者模式解锁后调用 [init] 初始化。
 * 保留短剧 / 视频播放所需的 store 与客户端；manga / novel / music / rss / tg 已整体剔除。
 */
class IdjApp private constructor(val app: Context) {
    lateinit var settings: SettingsStore
        private set
    lateinit var contentFilter: ContentFilterStore
        private set
    lateinit var hongguo: HongguoClient
        private set
    lateinit var hgWebAccount: HongguoWebAccount
        private set
    lateinit var library: LibraryStore
        private set
    lateinit var plugins: PluginStore
        private set
    lateinit var pluginAccounts: PluginAccountManager
        private set
    lateinit var huangguo: HuangguoCoreClient
        private set
    lateinit var updater: AppUpdater
        private set

    /** 兼容旧代码以 `IdjApp.instance` 直接访问 Context 成员的写法。 */
    val cacheDir get() = app.cacheDir
    val filesDir get() = app.filesDir
    fun getSharedPreferences(name: String, mode: Int): SharedPreferences = app.getSharedPreferences(name, mode)

    companion object {
        lateinit var instance: IdjApp
            private set

        /** 宿主 Application / 容器初始化时调用一次；幂等。 */
        fun init(context: Context) {
            if (::instance.isInitialized) return
            instance = IdjApp(context.applicationContext)
            instance.bootstrap()
        }
    }

    private fun bootstrap() {
        settings = SettingsStore(app)
        contentFilter = ContentFilterStore(app).also { it.apply() }
        HGPlayerDevice.storageDir = app.filesDir
        HGNet.playerUsesSystemProxy = settings.playerUsesSystemProxy
        hongguo = HongguoClient(app.filesDir)
        hgWebAccount = HongguoWebAccount(app)
        library = LibraryStore(app)
        plugins = PluginStore(app)
        runCatching { plugins.seedBundledSubscription() }
        // 本地插件补丁包（assets/plugin-overrides）：仅覆盖已装且版本更低的同 id 插件，放到后台跑，失败忽略。
        runCatching {
            Thread {
                runCatching { plugins.applyBundledOverrides() }
            }.apply { isDaemon = true }.start()
        }
        pluginAccounts = PluginAccountManager(app)
        huangguo = HuangguoCoreClient(
            app.filesDir,
            PrefsMap(app),
            WebViewCookieJar,
        )
        updater = AppUpdater(app)
        initImageLoader()
    }

    /**
     * Coil 单例 ImageLoader：黄果 CDN 封面为 AES / XOR 混淆图片，必须经 [CoverDecryptInterceptor] 解密；
     * 同时注册插件图片 fetcher（idjimg://）。裁剪并入单仓时这里不能漏，否则黄果线路封面全部解码失败、显示空白。
     */
    private fun initImageLoader() {
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(app)
                .okHttpClient {
                    okhttp3.OkHttpClient.Builder()
                        .addInterceptor(CoverDecryptInterceptor)
                        .build()
                }
                .diskCache {
                    coil.disk.DiskCache.Builder()
                        .directory(cacheDir.resolve("image_cache"))
                        .maxSizeBytes(128L * 1024 * 1024)
                        .build()
                }
                .components {
                    add(PluginImageFetcher.Factory())
                }
                .crossfade(false)
                .build(),
        )
    }
}
