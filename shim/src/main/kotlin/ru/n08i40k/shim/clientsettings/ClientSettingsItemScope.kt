package ru.n08i40k.shim.clientsettings

import ru.n08i40k.shim.menu.MenuItemClickListener

public class ClientSettingsItemScope internal constructor(
    private val id: String
) {
    private companion object {
        const val DEFAULT_TOP_COLOR = 0xFFB57BF7.toInt()
        const val DEFAULT_BOTTOM_COLOR = 0xFF8A56E8.toInt()
    }

    public var icon: String? = null
    public var iconTopColor: Int = DEFAULT_TOP_COLOR
    public var iconBottomColor: Int = DEFAULT_BOTTOM_COLOR

    public var text: String? = null
    public var subtext: String? = null

    private var clickListener: MenuItemClickListener? = null

    public fun onClick(listener: MenuItemClickListener) {
        this.clickListener = listener
    }

    internal fun toItem(): ClientSettingsItem =
        ClientSettingsItem(
            key = id,
            text = requireNotNull(text?.takeIf { it.isNotEmpty() }) { "Settings item '$id' has no text" },
            subtext = subtext,
            icon = icon,
            iconTopColor = iconTopColor,
            iconBottomColor = iconBottomColor,
            clickListener = requireNotNull(clickListener) { "Settings item '$id' has no click listener" },
        )
}
