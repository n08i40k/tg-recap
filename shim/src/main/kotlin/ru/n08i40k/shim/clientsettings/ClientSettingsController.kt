package ru.n08i40k.shim.clientsettings

import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import ru.n08i40k.shim.hooks.HookExceptionHandler
import ru.n08i40k.shim.hooks.Unhooks
import ru.n08i40k.shim.hooks.hooks
import ru.n08i40k.shim.utils.Icons
import java.util.Collections
import java.util.WeakHashMap

internal class ClientSettingsController(
    private val pluginId: String,
    private val exceptionHandler: HookExceptionHandler,
    private val onError: (message: String, error: Throwable) -> Unit,
) {
    private companion object {
        const val ID_BASE = 0x4000_0000
        const val ID_MASK = 0x0FFF_FFFF
    }

    private val definitions = LinkedHashMap<Int, ClientSettingsItem>()
    private val adapters: MutableSet<UniversalAdapter> = Collections.newSetFromMap(WeakHashMap())
    private val icons = Icons()

    private var unhooks: Unhooks? = null

    private fun idOf(key: String): Int =
        ID_BASE or ("$pluginId:$key".hashCode() and ID_MASK)

    fun install(items: List<ClientSettingsItem>) {
        definitions.clear()
        items.associateByTo(definitions) { idOf(it.key) }

        if (unhooks == null && definitions.isNotEmpty())
            unhooks = installHooks()

        updateOpenScreens()
    }

    fun uninstall() {
        unhooks?.unhook()
        unhooks = null

        definitions.clear()
        updateOpenScreens()
        adapters.clear()
    }

    private fun updateOpenScreens() =
        adapters.toList().forEach { it.update(false) }

    private fun installHooks(): Unhooks = hooks(exceptionHandler) {
        after(ClientSettingsCompat.fillItems!!) { param ->
            (param.args[1] as UniversalAdapter?)?.let(adapters::add)

            @Suppress("UNCHECKED_CAST")
            addCells(param.args[0] as ArrayList<UItem>)
        }

        // экран, открытый до загрузки плагина, сам список не пересобирает
        after(ClientSettingsCompat.onResume!!) { param ->
            ClientSettingsCompat.adapterOf(param.thisObject)
                ?.takeIf { it !in adapters }
                ?.update(false)
        }

        before(ClientSettingsCompat.onClick!!) { param ->
            val item = definitions[(param.args[0] as UItem).id]
                ?: return@before

            param.result = null
            click(item, param.thisObject as BaseFragment)
        }
    }

    // разделитель отрывает кнопки от настроек клиента, которые идут первыми
    private fun addCells(items: ArrayList<UItem>) {
        val index = items.indexOfFirst(ClientSettingsCompat::isCell)

        if (index < 0 || definitions.isEmpty())
            return

        val cells = definitions.map { (id, item) ->
            ClientSettingsCompat.createCell(id, icons.find(item.icon), item)
        }

        items.addAll(index, cells + UItem.asShadow(null))
    }

    private fun click(item: ClientSettingsItem, fragment: BaseFragment) =
        try {
            item.clickListener.onClick(
                mapOf("account" to UserConfig.selectedAccount, "fragment" to fragment)
            )
        } catch (e: Throwable) {
            onError("Failed to handle click of settings item '${item.key}'", e)
        }
}
