package net.badgersmc.em.application

import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.bukkit.inventory.meta.Repairable

/** Only outgoing pickaxe stock. Never change the actual stack, the listing or payment matching. */
internal object PickaxeStockMatch {
    fun applies(item: ItemStack): Boolean = item.type.name.endsWith("_PICKAXE")

    fun matcher(template: ItemStack): (ItemStack) -> Boolean {
        val expected = template.itemMeta
        if (expected !is Damageable || expected.damage != 0 || expected !is Repairable) {
            return { ItemStackMatch.isSimilarIgnoringDamageNullZero(it, template) }
        }
        val cost = expected.repairCost
        return { item ->
            item.type == template.type && (item.isSimilar(template) || matchesFull(item, template, cost))
        }
    }

    private fun matchesFull(item: ItemStack, template: ItemStack, cost: Int): Boolean {
        val meta = item.itemMeta
        if (meta !is Damageable || meta.damage != 0 || meta !is Repairable) return false
        if (meta.repairCost == cost) return ItemStackMatch.isSimilarIgnoringDamageNullZero(item, template)
        val copy = item.clone()
        meta.repairCost = cost
        if (!copy.setItemMeta(meta)) return false
        return ItemStackMatch.isSimilarIgnoringDamageNullZero(copy, template)
    }
}
