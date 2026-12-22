package net.badgersmc.em.interaction

import net.badgersmc.em.domain.shop.ShopTransaction
import net.badgersmc.em.domain.shop.SignDirection
import java.util.UUID

internal class HistoryPage(val index: Int, rows: List<ShopTransaction>) {
    val entries = rows.take(SIZE)
    val hasNext = rows.size > SIZE && index < LAST

    companion object {
        const val SIZE = 21
        private const val LAST = 999
        fun offset(index: Int) = index.coerceIn(0, LAST) * SIZE
    }
}

internal fun ShopTransaction.historyAction(viewer: UUID): String = when {
    direction == SignDirection.TRADE -> "Traded with"
    (owner == viewer) == (direction == SignDirection.SELL) -> "Sold to"
    else -> "Bought from"
}
