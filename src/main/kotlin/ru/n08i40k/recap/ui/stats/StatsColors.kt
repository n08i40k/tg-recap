package ru.n08i40k.recap.ui.stats

import androidx.core.graphics.ColorUtils
import org.telegram.ui.ActionBar.Theme
import ru.n08i40k.recap.core.palette.RecapPalette
import ru.n08i40k.recap.ui.card.currentThemeColors

internal class StatsColors {
    val surface = Theme.getColor(Theme.key_windowBackgroundWhite)
    val text = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText)
    val secondaryText = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2)
    val mark = RecapPalette(currentThemeColors()).mark(surface)
    val track = tint(0.10f)

    fun tint(share: Float): Int =
        ColorUtils.blendARGB(surface, mark, share)
}
