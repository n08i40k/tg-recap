package ru.n08i40k.recap.ui.player

import ru.n08i40k.recap.core.palette.ThemeColors
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.recap.RecapSubject
import ru.n08i40k.recap.ui.card.PeerDirectory
import ru.n08i40k.recap.ui.card.Phrasing

internal class PlayerOptions(
    val firstCard: Int = 0,
    val frozenTime: Float? = null,
    val themeColors: ThemeColors? = null,
    val peers: PeerDirectory? = null,
    val prepareReport: (RecapReport) -> RecapReport = { it },
    val subject: RecapSubject = RecapSubject.Account,
    val period: RecapPeriod? = null,
    val firstKey: String? = null,
    val phrasing: Phrasing = Phrasing.next(),
)
