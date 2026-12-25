package net.badgersmc.em.application

import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.bukkit.inventory.meta.Repairable

internal data class StockReport(
    val units: Int,
    val trades: Int,
    val repair: Int,
    val damage: Int,
    val enchants: Int,
    val other: Int
)

/** Report one visible difference per rejected item. Only the actual sale matcher decides eligibility. */
internal fun explainStock(inv: Inventory, template: ItemStack, amount: Int): StockReport {
    require(amount > 0)
    val accepts = ItemStackMatch.stockMatcher(template)
    val expected = template.itemMeta
    var units = 0
    var repair = 0
    var damage = 0
    var enchants = 0
    var other = 0
    for (item in inv.storageContents) {
        if (item == null || item.type != template.type) continue
        if (accepts(item)) {
            units += item.amount
            continue
        }
        val meta = item.itemMeta
        when {
            meta is Damageable && expected is Damageable && meta.damage != expected.damage -> damage += item.amount
            item.enchantments != template.enchantments -> enchants += item.amount
            meta is Repairable && expected is Repairable && meta.repairCost != expected.repairCost -> repair += item.amount
            else -> other += item.amount
        }
    }
    return StockReport(units, units / amount, repair, damage, enchants, other)
}
