package net.badgersmc.em.application

import net.badgersmc.em.domain.shop.ShopVaultRepository
import net.badgersmc.em.domain.shop.VaultItem
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.mockbukkit.mockbukkit.MockBukkit
import java.sql.SQLException
import java.util.Base64
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ShopVaultServiceTest {

    @BeforeTest fun setup() { MockBukkit.mock() }
    @AfterTest fun teardown() { MockBukkit.unmock() }

    /** Tiny in-memory ShopVaultRepository fake. */
    private class FakeVault : ShopVaultRepository {
        val store = mutableMapOf<Pair<UUID, String>, Int>()
        override fun deposit(owner: UUID, itemBytes: String, amount: Int) {
            store[owner to itemBytes] = (store[owner to itemBytes] ?: 0) + amount
        }
        override fun findByOwner(owner: UUID) =
            store.filterKeys { it.first == owner }.map { VaultItem(owner, it.key.second, it.value) }
        override fun withdraw(owner: UUID, itemBytes: String, amount: Int): Int {
            val cur = store[owner to itemBytes] ?: return 0
            val r = minOf(cur, amount)
            if (r >= cur) store.remove(owner to itemBytes) else store[owner to itemBytes] = cur - r
            return r
        }
    }

    @Test fun `deposit then contents round-trips the item`() {
        val repo = FakeVault()
        val svc = ShopVaultService(repo)
        val owner = UUID.randomUUID()
        svc.deposit(owner, ItemStack(Material.DIAMOND), 7)
        val contents = svc.contents(owner)
        assertEquals(1, contents.size)
        assertEquals(Material.DIAMOND, contents.first().first.type)
        assertEquals(7, contents.first().second)
    }

    @Test fun `withdraw returns the amount removed`() {
        val repo = FakeVault()
        val svc = ShopVaultService(repo)
        val owner = UUID.randomUUID()
        svc.deposit(owner, ItemStack(Material.IRON_INGOT), 10)
        assertEquals(4, svc.withdraw(owner, ItemStack(Material.IRON_INGOT), 4))
    }

    @Test fun `withdraw finds a row stored by an earlier Minecraft version`() {
        val repo = FakeVault()
        val svc = ShopVaultService(repo)
        val owner = UUID.randomUUID()
        repo.deposit(owner, storedDifferently(ItemStack(Material.DIAMOND)), 7)

        val (item, amount) = svc.contents(owner).single()
        assertEquals(5, svc.withdraw(owner, item, 5))
        assertEquals(2, svc.withdraw(owner, item, amount))
        assertEquals(emptyList(), svc.contents(owner))
    }

    @Test fun `withdraw takes no more than requested across old and new rows`() {
        val repo = FakeVault()
        val svc = ShopVaultService(repo)
        val owner = UUID.randomUUID()
        repo.deposit(owner, storedDifferently(ItemStack(Material.DIAMOND)), 7)
        svc.deposit(owner, ItemStack(Material.DIAMOND), 3)

        assertEquals(8, svc.withdraw(owner, ItemStack(Material.DIAMOND), 8))
        assertEquals(2, svc.contents(owner).sumOf { it.second })
    }

    @Test fun `withdraw leaves other items, other owners and unreadable rows alone`() {
        val repo = FakeVault()
        val svc = ShopVaultService(repo)
        val owner = UUID.randomUUID()
        val other = UUID.randomUUID()
        repo.deposit(owner, storedDifferently(ItemStack(Material.IRON_INGOT)), 4)
        repo.deposit(owner, "not-an-item", 6)
        repo.deposit(other, storedDifferently(ItemStack(Material.DIAMOND)), 9)
        val before = repo.store.toMap()

        assertEquals(0, svc.withdraw(owner, ItemStack(Material.DIAMOND), 64))
        assertEquals(before, repo.store)
    }

    @Test fun `withdraw reports what was removed when a later row fails`() {
        val repo = FakeVault()
        val old = storedDifferently(ItemStack(Material.DIAMOND))
        val failing = object : ShopVaultRepository by repo {
            override fun withdraw(owner: UUID, itemBytes: String, amount: Int): Int =
                if (itemBytes == old) throw SQLException("busy") else repo.withdraw(owner, itemBytes, amount)
        }
        val svc = ShopVaultService(failing)
        val owner = UUID.randomUUID()
        repo.deposit(owner, old, 7)
        svc.deposit(owner, ItemStack(Material.DIAMOND), 3)

        assertEquals(3, svc.withdraw(owner, ItemStack(Material.DIAMOND), 10))
        assertFailsWith<SQLException> { svc.withdraw(owner, ItemStack(Material.DIAMOND), 10) }
    }

    /** The same item with different stored bytes, as after a Minecraft update. Decoding ignores the extra byte. */
    private fun storedDifferently(item: ItemStack): String =
        Base64.getEncoder().encodeToString(item.serializeAsBytes() + 0)
}
