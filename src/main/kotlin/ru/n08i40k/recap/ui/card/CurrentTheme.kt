package ru.n08i40k.recap.ui.card

import org.telegram.ui.ActionBar.Theme
import ru.n08i40k.recap.core.palette.ThemeColors

internal fun currentThemeColors() =
    ThemeColors(
        Theme.getColor(Theme.key_windowBackgroundWhite),
        Theme.getColor(Theme.key_windowBackgroundWhiteBlueHeader),
        Theme.getColor(Theme.key_chat_outBubble),
        Theme.getColor(Theme.key_color_blue)
    )
