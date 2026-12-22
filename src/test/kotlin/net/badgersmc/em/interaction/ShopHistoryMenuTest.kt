package net.badgersmc.em.interaction

import net.badgersmc.em.domain.shop.*
import java.util.UUID
import kotlin.test.*

class ShopHistoryMenuTest {
    private val viewer = UUID.randomUUID()
    private val other = UUID.randomUUID()
    private val sale = ShopTransaction(1, 1, viewer, other, SignDirection.SELL, "bundle", 2, 320, 0,
        contents = "64x Iron Ingot")

    @Test fun `menu pages use one lookahead and reserve control rows`() {
        val page = HistoryPage(0, List(22) { sale })
        assertEquals(21, page.entries.size)
        assertTrue(page.hasNext)
        assertFalse(HistoryPage(1, listOf(sale)).hasNext)
        assertEquals(21, HistoryPage.offset(1))
        assertEquals(999 * 21, HistoryPage.offset(Int.MAX_VALUE))
    }

    @Test fun `buy signs reverse the sale and trade signs are exchanges`() {
        assertEquals("Sold to", sale.historyAction(viewer))
        assertEquals("Bought from", sale.historyAction(other))
        val buy = sale.copy(direction = SignDirection.BUY)
        assertEquals("Bought from", buy.historyAction(viewer))
        assertEquals("Sold to", buy.historyAction(other))
        assertEquals("Traded with", sale.copy(direction = SignDirection.TRADE).historyAction(viewer))
    }
}
