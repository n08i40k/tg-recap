package ru.n08i40k.recap.ui.stats

import ru.n08i40k.recap.core.month.MessageRef
import ru.n08i40k.recap.ui.card.RowIcon

internal sealed interface StatsTarget {
    data class Chat(val chatId: Long) : StatsTarget
    data class Message(val message: MessageRef) : StatsTarget
}

internal sealed interface StatsItem {
    class Row(
        val title: String,
        val value: String,
        val subtitle: String? = null,
        val share: Float? = null,
        val icon: RowIcon? = null,
        val target: StatsTarget? = null,
    ) : StatsItem

    class Bars(
        val values: List<Int>,
        val axisLabels: List<String?>,
        val describe: (index: Int) -> String,
    ) : StatsItem

    class Heatmap(
        val values: List<List<Int>>,
        val rowLabels: List<String>,
        val describe: (row: Int, column: Int) -> String,
    ) : StatsItem
}

internal class StatsSection(
    val title: String,
    val items: List<StatsItem>,
    val info: String? = null,
    val isCollapsible: Boolean = false,
)
