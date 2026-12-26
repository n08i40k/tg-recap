package ru.n08i40k.recap.ui.stats

import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.ui.card.PeerDirectory

internal class StatsOptions(
    val peers: PeerDirectory? = null,
    val prepareReport: (RecapReport) -> RecapReport = { it },
)
