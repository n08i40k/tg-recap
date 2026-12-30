package ru.n08i40k.recap

import android.webkit.ValueCallback
import androidx.annotation.AnyThread
import androidx.annotation.Keep
import de.comahe.i18n4k.config.I18n4kConfigDefault
import de.comahe.i18n4k.createLocale
import de.comahe.i18n4k.i18n4k
import de.comahe.i18n4k.messages.formatter.MessageFormatterDefault
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.jetbrains.annotations.Blocking
import org.telegram.messenger.LocaleController
import ru.n08i40k.recap.debug.DebugCommands
import ru.n08i40k.recap.debug.FileResponseCache
import ru.n08i40k.recap.download.DownloadManager
import ru.n08i40k.recap.event.eject.EjectNotifier
import ru.n08i40k.recap.extension.resolveLanguageCode
import ru.n08i40k.recap.i18n.MessagePluralFormatter
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.menu.DrawerMenu
import ru.n08i40k.recap.menu.SettingsEntry
import ru.n08i40k.recap.recap.RecapRepository
import ru.n08i40k.recap.settings.PluginSettingsScreen
import ru.n08i40k.recap.storage.LoggedOutDataCleaner
import ru.n08i40k.recap.storage.MonthStorage
import ru.n08i40k.recap.storage.RecapDatabase
import ru.n08i40k.recap.ui.build.ProgressBubble
import ru.n08i40k.recap.util.BulletinHelper
import ru.n08i40k.recap.util.Logger
import ru.n08i40k.recap.util.RefCounter
import ru.n08i40k.recap.util.SUPPORTED_CLIENT_VERSIONS
import ru.n08i40k.recap.util.getClientVersionName
import ru.n08i40k.recap.util.isClientVersionSupported
import ru.n08i40k.shim.Shim
import java.util.function.Supplier
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.thread
import kotlin.time.Instant

typealias LogReceiver = ValueCallback<String>

@OptIn(ExperimentalAtomicApi::class)
class Plugin {
    companion object {
        const val ID = "recap"

        private const val HANDLE_KEY = "ru.n08i40k.recap.handle"
        private const val INJECT_LOCK_KEY = "ru.n08i40k.recap.injectLock"

        @Volatile
        private var wasInjected = false

        @Volatile
        private var instance: Plugin? = null

        private var version: String = "unknown"

        internal fun getInstance(): Plugin = instance!!

        fun getVersion(): String = version

        @Keep
        @JvmStatic
        fun getBuildDate(): String =
            Instant.fromEpochMilliseconds(BuildConfig.BUILD_TIME).toString()

        @Keep
        @Synchronized
        @Blocking
        @JvmStatic
        fun inject(version: String, logReceiver: LogReceiver): Boolean {
            if (instance != null)
                return true

            if (wasInjected)
                throw IllegalStateException("Cannot inject plugin from same class-loader twice")

            this.version = version
            wasInjected = true

            Logger.setReceiver(logReceiver)

            val props = System.getProperties()

            val injectLock = synchronized(props) {
                props.getOrPut(INJECT_LOCK_KEY) { Any() }
            }

            // плагин может быть уже загружен другим class-loader'ом
            synchronized(injectLock) {
                @Suppress("UNCHECKED_CAST")
                (props.put(HANDLE_KEY, Supplier { ejectPromise() }) as? Supplier<Thread>)
                    ?.get()
                    ?.join()

                i18n4k = I18n4kConfigDefault().apply {
                    locale = createLocale(LocaleController.getInstance().resolveLanguageCode())
                }
                MessageFormatterDefault.registerMessageValueFormatters(MessagePluralFormatter)

                Logger.tryOrFatal("create and inject plugin") {
                    Plugin()
                        .also { instance = it }
                        .onInject()
                }
            }

            return instance != null
        }

        @Synchronized
        private fun ejectSynchronized() {
            Logger.tryOrFatal("eject plugin") {
                instance?.onEject()
            }

            instance = null
        }

        @AnyThread
        private fun ejectPromise(): Thread =
            thread(
                contextClassLoader = Plugin::class.java.classLoader,
                block = ::ejectSynchronized
            )

        @Keep
        @AnyThread
        @JvmStatic
        fun eject() {
            ejectPromise()
        }
    }

    private val settingsScreen = PluginSettingsScreen()
    private val drawerMenu = DrawerMenu()
    private val settingsEntry = SettingsEntry()

    private val shim = Shim(
        ID,
        onError = { message, error -> Logger.fatal(message, error) },
        settings = { with(settingsScreen) { build() } },
        menu = { with(drawerMenu) { build() } }
    )

    val backgroundScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, exception ->
            Logger.fatal("Background task failed", exception)
        })

    private val database = RecapDatabase.open()
    val monthStorage = MonthStorage(
        database.storedMonthDao(),
        database.storedLoginDao(),
        database.channelSnapshotDao()
    )
    val recapRepository = RecapRepository(monthStorage)
    val downloadManager = DownloadManager(
        backgroundScope,
        monthStorage,
        recapRepository,
        FileResponseCache.takeIf { BuildConfig.DEBUG }
    )
    val progressBubble = ProgressBubble(backgroundScope, downloadManager)

    private fun onInject() {
        if (!isClientVersionSupported()) {
            BulletinHelper.info(
                Strings.status_client_unsupported(getClientVersionName(), SUPPORTED_CLIENT_VERSIONS)
            )
        }

        shim.installHooks { with(settingsEntry) { install() } }

        LoggedOutDataCleaner(monthStorage, backgroundScope).start()
        progressBubble.start()

        if (BuildConfig.DEBUG)
            DebugCommands.register()

        Logger.info("Injected!")
    }

    @Blocking
    private fun onEject() {
        shim.close()
        shim.sync()

        backgroundScope.cancel()
        runBlocking { backgroundScope.coroutineContext.job.join() }

        EjectNotifier.subscribe(priority = 999) {
            runBlocking { RefCounter.wait() }
        }

        EjectNotifier.fire()
        database.close()
    }
}