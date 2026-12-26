package ru.n08i40k.recap.core.palette

data class ThemeColors(
    val background: Int,
    val accent: Int,
    val outBubble: Int,
    val fallbackAccent: Int,
)

class CardPalette(
    val isDark: Boolean,
    val gradient: List<Int>,
    val text: Int,
    val secondaryText: Int,
    val accent: Int,
    val onAccent: Int,
    val surface: Int,
    val surfaceHighlight: Int,
    val surfaceText: Int,
    val surfaceSecondaryText: Int,
    val surfaceAccent: Int,
    val outBubble: Int,
    val onOutBubble: Int,
    val emblemEdge: Int,
    val onEmblem: Int,
    val isPlain: Boolean = false,
)

enum class CardTone {
    ACCENT,
    VIVID,
    DEEP,
}

class StickerPalette(
    val die: Int,
    val vivid: Int,
    val muted: Int,
    val deep: Int,
)

class PairPalette(
    val mine: Int,
    val theirs: Int,
    val ink: Int,
    val stickerMine: Int,
    val stickerTheirs: Int,
)

class RecapPalette(theme: ThemeColors) {
    private companion object {
        const val GRAY_CHROMA = 0.04
        const val DARK_THEME_LIGHTNESS = 0.55

        const val MIN_CHROMA = 0.10
        const val MAX_CHROMA = 0.19

        const val TEXT_CONTRAST = 7.0
        const val SECONDARY_CONTRAST = 4.5
        const val MARK_CONTRAST = 3.0

        const val LIGHTNESS_STEP = 0.01
        const val PEER_HUE_SHIFT = 150.0
    }

    val isDark = Oklch.of(theme.background).lightness < DARK_THEME_LIGHTNESS

    private val base = listOf(theme.accent, theme.outBubble, theme.fallbackAccent)
        .map(Oklch::of)
        .let { colors -> colors.firstOrNull { it.chroma >= GRAY_CHROMA } ?: colors.last() }

    private val chroma = base.chroma.coerceIn(MIN_CHROMA, MAX_CHROMA)

    fun mark(surface: Int): Int =
        readable(
            Oklch(if (isDark) 0.70 else 0.58, chroma, base.hue),
            listOf(surface),
            MARK_CONTRAST
        )

    val sticker: StickerPalette = run {
        val die = Oklch(1.0, 0.0, 0.0).toArgb()

        fun ink(lightness: Double, chromaShare: Double) =
            readable(Oklch(lightness, chroma * chromaShare, base.hue), listOf(die), SECONDARY_CONTRAST)

        StickerPalette(die, ink(0.56, 1.15), ink(0.45, 0.7), ink(0.24, 0.45))
    }

    val pair: PairPalette = run {
        val plain = plain()
        val mine = Oklch.of(plain.accent)
        val surfaces = plain.gradient + plain.onAccent

        val theirs = Oklch(mine.lightness, mine.chroma.coerceIn(MIN_CHROMA, 0.13), base.hue + PEER_HUE_SHIFT)

        PairPalette(
            mine = plain.accent,
            theirs = readable(theirs, surfaces, SECONDARY_CONTRAST),
            ink = plain.onAccent,
            stickerMine = sticker.vivid,
            stickerTheirs = readable(
                Oklch(0.54, 0.13, base.hue + PEER_HUE_SHIFT),
                listOf(sticker.die),
                SECONDARY_CONTRAST
            )
        )
    }

    fun plate(background: Int, ink: Int): CardPalette =
        CardPalette(
            isDark = Oklch.of(ink).lightness > DARK_THEME_LIGHTNESS,
            gradient = List(4) { background },
            text = ink,
            secondaryText = ink,
            accent = ink,
            onAccent = background,
            surface = background,
            surfaceHighlight = background,
            surfaceText = ink,
            surfaceSecondaryText = ink,
            surfaceAccent = ink,
            outBubble = ink,
            onOutBubble = background,
            emblemEdge = background,
            onEmblem = ink,
            isPlain = true
        )

    fun companion(hueShift: Double, lightness: Double = 0.60): Int =
        Oklch(lightness, chroma.coerceAtMost(0.13), base.hue + hueShift).toArgb()

    fun solid(tone: CardTone): CardPalette {
        val background = when (tone) {
            CardTone.ACCENT -> Oklch(0.77, chroma * 0.75, base.hue)
            CardTone.VIVID -> Oklch(0.46, chroma, base.hue)
            CardTone.DEEP -> Oklch(0.31, chroma * 0.55, base.hue)
        }

        val isDark = tone != CardTone.ACCENT
        val backgrounds = listOf(background.toArgb())

        val ink = Oklch(if (isDark) 0.98 else 0.20, chroma * 0.25, base.hue)
        val softInk = Oklch(if (isDark) 0.86 else 0.34, chroma * 0.40, base.hue)
        val vividInk = Oklch(if (isDark) 0.86 else 0.36, chroma * 0.85, base.hue)

        val surface = Oklch(if (isDark) background.lightness - 0.09 else 0.90, chroma * 0.35, base.hue)
        val surfaceHighlight = surface.copy(lightness = surface.lightness + 0.05)
        val surfaces = listOf(surface.toArgb(), surfaceHighlight.toArgb())

        val accent = readable(vividInk, backgrounds, SECONDARY_CONTRAST)
        val outBubble = Oklch(0.56, chroma, base.hue).toArgb()
        val paper = Oklch(1.0, 0.0, 0.0)

        return CardPalette(
            isDark,
            List(4) { backgrounds.single() },
            text = readable(ink, backgrounds, SECONDARY_CONTRAST),
            secondaryText = readable(softInk, backgrounds, SECONDARY_CONTRAST),
            accent,
            onAccent = onAccent(accent),
            surface.toArgb(),
            surfaceHighlight.toArgb(),
            surfaceText = readable(ink, surfaces, SECONDARY_CONTRAST),
            surfaceSecondaryText = readable(softInk, surfaces, SECONDARY_CONTRAST),
            surfaceAccent = readable(vividInk, surfaces, SECONDARY_CONTRAST),
            outBubble,
            onOutBubble = readable(paper, listOf(outBubble), 3.0),
            emblemEdge = backgrounds.single(),
            onEmblem = readable(paper, backgrounds, SECONDARY_CONTRAST),
            isPlain = true
        )
    }

    private fun onAccent(accent: Int): Int {
        val isLight = Oklch.of(accent).lightness > 0.6

        return readable(
            Oklch(if (isLight) 0.22 else 0.98, chroma * 0.3, base.hue),
            listOf(accent),
            SECONDARY_CONTRAST
        )
    }

    fun plain(): CardPalette =
        card(0.0, isPlain = true)

    fun card(hueShift: Double): CardPalette =
        card(hueShift, isPlain = false)

    private fun card(hueShift: Double, isPlain: Boolean): CardPalette {
        val hue = base.hue + hueShift

        fun color(lightness: Double, chromaShare: Double, shift: Double = 0.0) =
            Oklch(lightness, chroma * chromaShare, hue + shift)

        val gradient =
            if (isPlain)
                List(4) { if (isDark) color(0.19, 0.22) else color(0.92, 0.28) }
            else if (isDark)
                listOf(
                    color(0.30, 0.70),
                    color(0.22, 0.55, 22.0),
                    color(0.27, 0.70, -22.0),
                    color(0.18, 0.45, 8.0)
                )
            else
                listOf(
                    color(0.87, 0.50),
                    color(0.93, 0.32, 22.0),
                    color(0.86, 0.48, -22.0),
                    color(0.95, 0.24, 12.0)
                )

        val background = gradient.map { it.toArgb() }

        val surface = (if (isDark) color(0.335, 0.30) else color(0.995, 0.02)).toArgb()
        val surfaceHighlight = (if (isDark) color(0.40, 0.42) else color(0.955, 0.12)).toArgb()
        val surfaces = listOf(surface, surfaceHighlight)

        val outBubble = color(if (isDark) 0.56 else 0.60, 1.0).toArgb()

        val emblemEdge = color(0.38, 0.85, -14.0).toArgb()

        val ink = if (isDark) color(0.98, 0.05) else color(0.24, 0.40)
        val softInk = if (isDark) color(0.80, 0.25) else color(0.44, 0.45)
        val vividInk = if (isDark) color(0.82, 0.75) else color(0.50, 1.0)
        val paper = Oklch(1.0, 0.0, 0.0)

        return CardPalette(
            isDark,
            background,
            text = readable(ink, background, TEXT_CONTRAST),
            secondaryText = readable(softInk, background, SECONDARY_CONTRAST),
            accent = readable(vividInk, background, SECONDARY_CONTRAST),
            onAccent = onAccent(readable(vividInk, background, SECONDARY_CONTRAST)),
            surface,
            surfaceHighlight,
            surfaceText = readable(ink, surfaces, TEXT_CONTRAST),
            surfaceSecondaryText = readable(softInk, surfaces, SECONDARY_CONTRAST),
            surfaceAccent = readable(vividInk, surfaces, SECONDARY_CONTRAST),
            outBubble,
            onOutBubble = readable(paper, listOf(outBubble), 3.0),
            emblemEdge,
            onEmblem = readable(paper, listOf(emblemEdge), SECONDARY_CONTRAST),
            isPlain
        )
    }

    private fun readable(color: Oklch, backgrounds: List<Int>, contrast: Double): Int {
        val isLight = color.lightness > backgrounds.map { Oklch.of(it).lightness }.average()

        val step =
            if (isLight)
                LIGHTNESS_STEP
            else
                -LIGHTNESS_STEP

        var candidate = color

        while (true) {
            val argb = candidate.toArgb()
            val isReadable = backgrounds.all { Oklch.contrast(argb, it) >= contrast }

            if (isReadable || candidate.lightness + step !in 0.0..1.0)
                return argb

            candidate = candidate.copy(lightness = candidate.lightness + step)
        }
    }
}