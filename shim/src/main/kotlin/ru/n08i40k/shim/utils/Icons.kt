package ru.n08i40k.shim.utils

import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.R

internal class Icons {
    private val cache = HashMap<String, Int>()

    fun find(name: String?): Int {
        if (name == null)
            return R.drawable.msg_plugins

        return cache.getOrPut(name) {
            val appContext = ApplicationLoader.applicationContext

            appContext.resources
                .getIdentifier(name, "drawable", appContext.packageName)
                .takeIf { it != 0 }
                ?: R.drawable.msg_plugins
        }
    }
}
