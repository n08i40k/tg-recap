package ru.n08i40k.shim.clientsettings

import ru.n08i40k.shim.menu.MenuItemClickListener

internal class ClientSettingsItem(
    val key: String,
    val text: String,
    val subtext: String?,
    val icon: String?,
    val iconTopColor: Int,
    val iconBottomColor: Int,
    val clickListener: MenuItemClickListener,
)
