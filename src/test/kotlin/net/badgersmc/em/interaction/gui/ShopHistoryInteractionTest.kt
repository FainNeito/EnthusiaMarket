package net.badgersmc.em.interaction.gui

import io.mockk.every
import io.mockk.mockk
import net.badgersmc.em.domain.shop.HistoryFilter
import net.badgersmc.em.domain.shop.ShopTransaction
import net.badgersmc.em.domain.shop.ShopTransactionRepository
import net.badgersmc.em.domain.shop.SignDirection
import org.bukkit.Material
import org.mockbukkit.mockbukkit.MockBukkit
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShopHistoryInteractionTest : ShopMenuFixture() {
    private fun waitFor(slot: Int, material: Material) {
        repeat(100) {
            MockBukkit.getMock()!!.scheduler.performOneTick()
            if (item(slot)?.type == material) return
            Thread.sleep(10)
        }
        assertEquals(material, item(slot)?.type)
    }

    @Test fun `menu shows paged contents and filters without giving items`() {
        val server = MockBukkit.getMock()!!
        player.addAttachment(server.pluginManager.plugins.first(), "enthusiamarket.shop.use", true)
        val viewer = player.uniqueId
        val other = server.addPlayer()
        val row = ShopTransaction(1, 1, viewer, other.uniqueId, SignDirection.SELL, "bundle", 2, 320, 0,
            contents = (1..11).joinToString("\n") { "${it}x Diamond" })
        val repo = mockk<ShopTransactionRepository>()
        every { repo.historyPage(viewer, HistoryFilter.ALL, 22, 0) } returns List(22) { row }
        every { repo.historyPage(viewer, HistoryFilter.ALL, 22, 21) } returns listOf(row.copy(item = "apple"))
        every { repo.historyPage(viewer, HistoryFilter.PURCHASES, 22, 0) } returns emptyList()
        ShopHistoryMenu(repo, ZoneId.of("UTC")).open(player)
        waitFor(10, Material.BUNDLE)
        assertTrue(lore(10).contains("Contents per container"))
        assertTrue(lore(10).contains("320"))
        click(10)
        assertTrue(lore(10).contains("11x Diamond"))
        assertTrue(player.itemOnCursor.type.isAir)
        click(52)
        waitFor(10, Material.APPLE)
        assertEquals(Material.ARROW, item(46)?.type)
        assertNull(item(52))
        click(6)
        waitFor(22, Material.BARRIER)
        assertNull(item(10))
        click(49)
        waitFor(10, Material.BUNDLE)
    }
}
