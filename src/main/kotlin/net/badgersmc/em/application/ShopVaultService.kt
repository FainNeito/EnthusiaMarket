package net.badgersmc.em.application

import net.badgersmc.em.domain.shop.ShopVaultRepository
import net.badgersmc.nexus.annotations.Service
import org.bukkit.inventory.ItemStack
import java.util.Base64
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Per-owner barter vault (ItemShops parity SP3). Items are keyed by their Paper NBT
 * serialization (serializeAsBytes → Base64) — data-component-aware and migrated on
 * read via deserializeBytes, unlike the legacy ItemStackSerializer.
 */
@Service
class ShopVaultService(private val vault: ShopVaultRepository) {

    fun deposit(owner: UUID, item: ItemStack, amount: Int) = vault.deposit(owner, key(item), amount)

    /**
     * Remove up to [amount] of [item]. The same item is stored as different bytes by different
     * Minecraft versions, so rows written before an update are matched by the item they decode to.
     */
    fun withdraw(owner: UUID, item: ItemStack, amount: Int): Int {
        val wanted = key(item)
        var removed = vault.withdraw(owner, wanted, amount)
        if (removed >= amount) return removed
        try {
            for (row in vault.findByOwner(owner)) {
                if (removed >= amount) break
                if (row.itemBytes == wanted || decode(row.itemBytes)?.let(::key) != wanted) continue
                removed += vault.withdraw(owner, row.itemBytes, amount - removed)
            }
        } catch (e: Exception) {
            // Items already removed must still reach the player.
            if (removed == 0) throw e
            log.log(Level.WARNING, "Barter vault withdrawal for $owner stopped after $removed of $amount", e)
        }
        return removed
    }

    fun contents(owner: UUID): List<Pair<ItemStack, Int>> =
        vault.findByOwner(owner).mapNotNull { row ->
            // Skip rows that can't be decoded (corrupt bytes / direct DB edits) rather than
            // failing the whole /shopvault GUI open.
            decode(row.itemBytes)?.let { it to row.amount }
        }

    private fun decode(itemBytes: String): ItemStack? =
        runCatching { ItemStack.deserializeBytes(Base64.getDecoder().decode(itemBytes)) }.getOrNull()

    private fun key(item: ItemStack): String {
        val one = item.clone().apply { amount = 1 }
        return Base64.getEncoder().encodeToString(one.serializeAsBytes())
    }

    private companion object {
        private val log = Logger.getLogger(ShopVaultService::class.java.name)
    }
}
