package ru.n08i40k.recap.util

import ru.n08i40k.recap.LogReceiver
import ru.n08i40k.recap.Plugin
import ru.n08i40k.recap.event.eject.EjectNotifier
import ru.n08i40k.recap.extension.format
import ru.n08i40k.recap.ui.CrashDialog
import java.util.concurrent.ThreadLocalRandom

object Logger : EjectNotifier.Delegate {
    init {
        EjectNotifier.subscribe(this, priority = 1000)
    }

    private val ID = ThreadLocalRandom.current()
        .nextInt()
        .toHexString(HexFormat {
            upperCase = true

            number {
                minLength = 4
            }
        })
        .take(4)

    @Volatile
    private var receiver: LogReceiver? = null

    @Volatile
    private var suppressFatal = false

    fun info(message: String) {
        try {
            receiver?.onReceiveValue("DEX:$ID $message")
        } catch (_: Throwable) {
            Plugin.eject()
        }
    }

    fun setReceiver(receiver: LogReceiver) {
        this.receiver = receiver
    }

    fun fatal(message: String, exception: Throwable) {
        val e = exception as? Exception ?: Exception(exception)
        val formattedException = e.format()

        try {
            receiver?.onReceiveValue("DEX:$ID $message")
            receiver?.onReceiveValue("DEX:$ID $formattedException")
        } catch (_: Throwable) {
            Plugin.eject()
        }

        if (!suppressFatal) {
            CrashDialog.show(message, exception)
            Plugin.eject()
        }
    }

    inline fun tryOrFatal(action: String, block: () -> Unit): Unit? =
        try {
            block()
        } catch (e: Throwable) {
            fatal("Failed to $action", e)
            null
        }

    override fun onEject() {
        suppressFatal = true

        // as logger last who will be notified about eject
        info("Ejected!")

        receiver = null
    }
}
