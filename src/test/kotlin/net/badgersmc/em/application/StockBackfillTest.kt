package net.badgersmc.em.application

import io.mockk.every
import io.mockk.mockk
import java.io.ByteArrayOutputStream
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.bukkit.Material
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.util.io.BukkitObjectOutputStream
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.mockbukkit.mockbukkit.MockBukkit

class StockBackfillTest {
    @BeforeEach fun start() { MockBukkit.mock() }
    @AfterEach fun stop() { MockBukkit.unmock() }

    @Test fun `legacy listing counts only the matching enchanted pickaxe on startup`() {
        val tool = ItemStack(Material.DIAMOND_PICKAXE)
        tool.addUnsafeEnchantment(Enchantment.EFFICIENCY, 5)
        val buffer = ByteArrayOutputStream()
        BukkitObjectOutputStream(buffer).use { it.writeObject(tool) }
        val encoded = Base64.getEncoder().encodeToString(buffer.toByteArray())
        val listing = requireNotNull(ItemStackSerializer.deserialize(encoded))
        val inventory = mockk<Inventory>()
        every { inventory.storageContents } returns arrayOf(tool, ItemStack(Material.DIAMOND_PICKAXE))
        assertEquals(1, ItemStackMatch.countStock(inventory, listing))
        assertEquals(1, ItemStackMatch.countStoredStock(inventory, encoded))
    }

    @Test fun `current listing preserves stack amounts across slots`() {
        val inventory = mockk<Inventory>()
        val encoded = ItemStackSerializer.serialize(ItemStack(Material.IRON_INGOT))
        every { inventory.storageContents } returns arrayOf(
            ItemStack(Material.IRON_INGOT, 4), null, ItemStack(Material.IRON_INGOT, 8), ItemStack(Material.GOLD_INGOT),
        )
        assertEquals(12, ItemStackMatch.countStoredStock(inventory, encoded))
    }

    @Test fun `invalid listing skips only that shop`() {
        assertNull(ItemStackMatch.countStoredStock(mockk(), "%"))
    }
}
