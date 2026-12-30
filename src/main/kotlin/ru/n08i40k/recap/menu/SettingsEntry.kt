package ru.n08i40k.recap.menu

import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.LaunchActivity
import org.telegram.ui.SettingsActivity
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.build.BuildSheet
import ru.n08i40k.shim.hooks.HooksScope

internal class SettingsEntry {
    companion object {
        const val ITEM_ID = 0x7265636

        private const val ICON_TOP_COLOR = 0xFFB57BF7.toInt()
        private const val ICON_BOTTOM_COLOR = 0xFF8A56E8.toInt()

        // до 12.5.1 у клиента другой экран настроек
        private val isAvailable: Boolean =
            runCatching { Class.forName("org.telegram.ui.SettingsActivity") }.isSuccess

        fun createItem(): UItem =
            SettingsActivity.SettingCell.Factory.of(
                ITEM_ID,
                ICON_TOP_COLOR,
                ICON_BOTTOM_COLOR,
                R.drawable.msg_filled_stories,
                Strings.menu_recap_title(),
                Strings.menu_recap_info()
            )
    }

    fun HooksScope.install() {
        if (!isAvailable)
            return

        after(
            SettingsActivity::class.java.getDeclaredMethod(
                "fillItems",
                ArrayList::class.java,
                UniversalAdapter::class.java
            )
        ) { param ->
            @Suppress("UNCHECKED_CAST")
            addItem(param.args[0] as ArrayList<UItem>)
        }

        before(
            SettingsActivity::class.java.declaredMethods.first {
                it.name == "onClick" && it.parameterTypes.firstOrNull() == UItem::class.java
            }
        ) { param ->
            if ((param.args[0] as UItem).id != ITEM_ID)
                return@before

            param.result = null
            openRecap()
        }
    }

    // разделитель отрывает кнопку от настроек клиента, которые идут первыми
    private fun addItem(items: ArrayList<UItem>) {
        val index = items.indexOfFirst { it.instanceOf(SettingsActivity.SettingCell.Factory::class.java) }

        if (index >= 0)
            items.addAll(index, listOf(createItem(), UItem.asShadow(null)))
    }

    private fun openRecap() {
        val activity = LaunchActivity.getSafeLastFragment()?.parentActivity
            ?: return

        BuildSheet.open(activity, UserConfig.selectedAccount)
    }
}
