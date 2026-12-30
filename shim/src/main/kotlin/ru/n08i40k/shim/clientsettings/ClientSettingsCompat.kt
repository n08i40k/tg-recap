package ru.n08i40k.shim.clientsettings

import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.Components.UniversalRecyclerView
import org.telegram.ui.SettingsActivity
import java.lang.reflect.Method

internal object ClientSettingsCompat {
    // до 12.5.1 у клиента другой экран настроек
    private val activityClass: Class<*>? =
        runCatching { Class.forName("org.telegram.ui.SettingsActivity") }.getOrNull()

    private fun hookTarget(name: String, vararg types: Class<*>): Method? =
        runCatching { activityClass?.getDeclaredMethod(name, *types) }.getOrNull()

    val fillItems: Method? =
        hookTarget("fillItems", ArrayList::class.java, UniversalAdapter::class.java)

    val onResume: Method? = hookTarget("onResume")

    val onClick: Method? = runCatching {
        activityClass?.declaredMethods?.firstOrNull {
            it.name == "onClick" && it.parameterTypes.firstOrNull() == UItem::class.java
        }
    }.getOrNull()

    private val listView = runCatching {
        activityClass
            ?.getDeclaredField("listView")
            ?.apply { isAccessible = true }
    }.getOrNull()

    val isAvailable: Boolean =
        fillItems != null &&
                onResume != null &&
                onClick != null &&
                listView != null

    fun adapterOf(activity: Any): UniversalAdapter? =
        (listView!!.get(activity) as UniversalRecyclerView?)?.adapter

    fun isCell(item: UItem): Boolean =
        item.instanceOf(SettingsActivity.SettingCell.Factory::class.java)

    fun createCell(id: Int, iconRes: Int, item: ClientSettingsItem): UItem =
        SettingsActivity.SettingCell.Factory.of(
            id,
            item.iconTopColor,
            item.iconBottomColor,
            iconRes,
            item.text,
            item.subtext
        )
}
