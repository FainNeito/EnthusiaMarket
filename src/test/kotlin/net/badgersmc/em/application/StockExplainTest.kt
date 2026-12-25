package net.badgersmc.em.application

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.Test
import kotlin.test.assertEquals
import org.bukkit.Material
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.bukkit.inventory.meta.Repairable
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.mockbukkit.mockbukkit.MockBukkit

class StockExplainTest {
    private val server = MockBukkit.mock()
    private val inv = server.createInventory(null, 27)
    private val pick = ItemStack(Material.DIAMOND_PICKAXE)
    @BeforeEach fun prepare() { pick.addUnsafeEnchantment(Enchantment.EFFICIENCY, 5) }
    @AfterEach fun stop() { MockBukkit.unmock() }

    @Test fun mixedPicks() {
        val changed = pick.clone()
        val meta = changed.itemMeta as Repairable
        meta.repairCost = 3
        changed.itemMeta = meta
        repeat(27) { inv.setItem(it, if (it < 6) pick.clone() else changed.clone()) }
        assertEquals(StockReport(27, 27, 0, 0, 0, 0), explainStock(inv, pick, 1))
        assertEquals(27, ItemStackMatch.countStoredStock(inv, ItemStackSerializer.serialize(changed.clone())))
        assertEquals(6, ItemStackMatch.countSimilar(inv, pick))
        assertEquals(true, ItemStackMatch.hasStockVariants(pick))
        assertEquals(3, (inv.getItem(26)!!.itemMeta as Repairable).repairCost)
    }

    @Test fun onlyFullPickaxesIgnorePriorWork() {
        fun worked(item: ItemStack) = item.clone().apply {
            val meta = itemMeta as Repairable
            meta.repairCost = 7
            itemMeta = meta
        }
        val damaged = pick.clone()
        val wear = damaged.itemMeta as Damageable
        wear.damage = 1
        damaged.itemMeta = wear
        val axe = ItemStack(Material.DIAMOND_AXE)
        assertEquals(false, ItemStackMatch.stockMatcher(axe)(worked(axe)))
        assertEquals(false, ItemStackMatch.stockMatcher(damaged)(worked(damaged)))
        val accepts = ItemStackMatch.stockMatcher(pick)
        assertEquals(false, accepts(worked(damaged)))
        assertEquals(false, accepts(worked(ItemStack(Material.NETHERITE_PICKAXE))))
        assertEquals(false, accepts(worked(pick).apply { addUnsafeEnchantment(Enchantment.MENDING, 1) }))
        assertEquals(false, accepts(worked(pick).apply {
            val renamed = itemMeta
            renamed.displayName(net.kyori.adventure.text.Component.text("Mine"))
            itemMeta = renamed
        }))
        assertEquals(true, accepts(worked(pick)))
        assertEquals(true, ItemStackMatch.stockMatcher(worked(pick))(pick))
    }

    @Test fun separatesReasons() {
        val damaged = pick.clone()
        val meta = damaged.itemMeta as Damageable
        meta.damage = 1
        damaged.itemMeta = meta
        inv.setItem(0, damaged)
        inv.setItem(1, ItemStack(Material.DIAMOND_PICKAXE))
        inv.setItem(2, ItemStack(Material.DIRT))
        inv.setItem(3, pick.clone())
        assertEquals(StockReport(1, 1, 0, 1, 1, 0), explainStock(inv, pick, 1))
    }

    @Test fun countsCompleteBundles() {
        val item = ItemStack(Material.DIAMOND)
        inv.setItem(0, ItemStack(Material.DIAMOND, 27))
        assertEquals(StockReport(27, 6, 0, 0, 0, 0), explainStock(inv, item, 4))
    }

    @Test fun showsOnlyOwnerLiveResults() {
        val target = mockk<org.bukkit.block.Block>(relaxed = true)
        val viewer = mockk<org.bukkit.entity.Player>(relaxed = true)
        val shops = mockk<net.badgersmc.em.domain.shop.ShopRepository>()
        val listing = mockk<net.badgersmc.em.domain.shop.Shop>()
        val lang = mockk<net.badgersmc.nexus.i18n.LangService>()
        every { lang.msg(any(), *anyVararg()) } returns net.kyori.adventure.text.Component.empty()
        every { viewer.getTargetBlockExact(6) } returns target
        every { viewer.uniqueId } returns java.util.UUID.randomUUID()
        every { listing.owner } returns java.util.UUID.randomUUID()
        every { shops.findBySign(any(), any(), any(), any()) } returns listing
        val commands = net.badgersmc.em.infrastructure.commands.ShopCommands(
            mockk(), shops, mockk(), mockk(), mockk(), mockk(), mockk(), lang,
            mockk(), mockk(), mockk(), mockk()
        )
        commands.stock(viewer)
        verify { lang.msg("shop.cmd.stock_target") }
        verify(exactly = 0) { listing.containerWorld }

        val world = server.addSimpleWorld("shop")
        val block = world.getBlockAt(0, 65, 0)
        block.type = Material.CHEST
        world.loadChunk(0, 0)
        val chest = (block.getState(false) as org.bukkit.block.Container).inventory
        chest.setItem(0, pick.clone())
        chest.setItem(1, ItemStack(Material.DIAMOND_PICKAXE))
        every { listing.owner } returns viewer.uniqueId
        every { target.state } returns mockk<org.bukkit.block.Sign>()
        every { listing.adminShop } returns false
        every { listing.direction } returns net.badgersmc.em.domain.shop.SignDirection.SELL
        every { listing.containerWorld } returns world.name
        every { listing.containerX } returns 0
        every { listing.containerY } returns 65
        every { listing.containerZ } returns 0
        every { listing.sellAmount } returns 1
        every { listing.sellItem } returns ItemStackSerializer.serialize(pick.clone())
        commands.stock(viewer)
        verify { lang.msg("shop.cmd.stock_summary", "units" to 1, "trades" to 1, "amount" to 1) }
        verify { lang.msg("shop.cmd.stock_enchants", "count" to 1) }
    }
}
