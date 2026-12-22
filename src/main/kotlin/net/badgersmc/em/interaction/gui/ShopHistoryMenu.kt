package net.badgersmc.em.interaction.gui

import com.github.stefvanschie.inventoryframework.gui.GuiItem
import com.github.stefvanschie.inventoryframework.gui.type.ChestGui
import com.github.stefvanschie.inventoryframework.pane.StaticPane
import com.github.stefvanschie.inventoryframework.pane.util.Slot
import net.badgersmc.em.domain.shop.HistoryFilter
import net.badgersmc.em.domain.shop.ShopTransaction
import net.badgersmc.em.domain.shop.ShopTransactionRepository
import net.badgersmc.em.domain.shop.SignDirection
import net.badgersmc.em.interaction.HistoryPage
import net.badgersmc.em.interaction.Menu
import net.badgersmc.em.interaction.blockItemTheft
import net.badgersmc.em.interaction.historyAction
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.NamedTextColor.*
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.logging.Level

/** One read-only view per invocation. Closing it invalidates any outstanding result. */
internal class ShopHistoryMenu(
    private val transactions: ShopTransactionRepository,
    zone: ZoneId,
) : Menu {
    private val date = DateTimeFormatter.ofPattern("MMM d, yyyy  HH:mm z").withZone(zone)

    override fun open(player: Player) {
        if (!ShopMenuNavigation.allowed(player)) return
        val plugin = JavaPlugin.getProvidingPlugin(javaClass)
        val viewer = player.uniqueId
        val gui = ChestGui(6, "Shop History")
        val pane = StaticPane(9, 6)
        var closed = false
        var loading = false
        gui.blockItemTheft()
        gui.setOnClose { closed = true }
        gui.addPane(Slot.fromXY(0, 0), pane)
        pane.button(4, 2, Material.CLOCK, "Loading history...")
        gui.show(player)

        fun load(filter: HistoryFilter, index: Int) {
            if (closed || loading || !ShopMenuNavigation.allowed(player, viewer)) return
            loading = true
            Bukkit.getScheduler().runTaskAsynchronously(plugin, Runnable {
                val result = runCatching {
                    val rows = transactions.historyPage(viewer, filter, HistoryPage.SIZE + 1, HistoryPage.offset(index))
                    val page = HistoryPage(index, rows)
                    page.entries.map { row ->
                        val other = if (viewer == row.owner) row.buyer else row.owner
                        row to (names.resolveOffMainThread(other) ?: "Unknown")
                    } to page.hasNext
                }
                Bukkit.getScheduler().runTask(plugin, Runnable render@{
                    if (closed || !player.isOnline || !ShopMenuNavigation.allowed(player, viewer)) return@render
                    loading = false
                    pane.clear()
                    result.onSuccess { (entries, next) ->
                        entries.forEachIndexed { i, (row, name) ->
                            addEntry(pane, gui, i, row, viewer, name)
                        }
                        if (entries.isEmpty()) pane.button(4, 2, Material.BARRIER, "No transactions")
                        controls(pane, filter, index, next, ::load)
                    }.onFailure {
                        plugin.logger.log(Level.WARNING, "Could not load shop history", it)
                        pane.button(4, 2, Material.BARRIER, "History unavailable - retry") { load(filter, index) }
                    }
                    gui.update()
                })
            })
        }
        load(HistoryFilter.ALL, 0)
    }

    private fun controls(
        pane: StaticPane, filter: HistoryFilter, index: Int, next: Boolean,
        load: (HistoryFilter, Int) -> Unit,
    ) {
        fun tab(x: Int, type: HistoryFilter, material: Material, title: String) {
            val label = if (type == filter) "> $title <" else title
            pane.button(x, 0, material, label) { load(type, 0) }
        }
        tab(2, HistoryFilter.ALL, Material.BOOK, "All transactions")
        tab(4, HistoryFilter.SALES, Material.EMERALD, "Sales")
        tab(6, HistoryFilter.PURCHASES, Material.GOLD_INGOT, "Purchases")
        if (index > 0) pane.button(1, 5, Material.ARROW, "Previous page") { load(filter, index - 1) }
        pane.button(4, 5, Material.PAPER, "Page ${index + 1} - Reset filters") { load(HistoryFilter.ALL, 0) }
        if (next) pane.button(7, 5, Material.ARROW, "Next page") { load(filter, index + 1) }
    }

    private fun addEntry(
        pane: StaticPane, gui: ChestGui, i: Int, row: ShopTransaction, viewer: UUID, name: String,
    ) {
        val material = Material.matchMaterial(row.item)?.takeIf { it.isItem && !it.isAir } ?: Material.PAPER
        val title = row.item.split('_').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
        val action = row.historyAction(viewer)
        val color = when (action) {
            "Sold to" -> GREEN
            "Bought from" -> AQUA
            else -> LIGHT_PURPLE
        }
        val details = row.contents?.lines().orEmpty().chunked(10)
        var part = 0
        fun icon(): ItemStack {
            val lore = buildList {
                add(line("$action $name", color))
                add(line(date.format(Instant.ofEpochMilli(row.createdAt)), GRAY))
                if (row.direction != SignDirection.TRADE) add(line("Total  $${row.totalPrice}", WHITE))
                if (details.isNotEmpty()) {
                    add(line(if (row.quantity > 1) "Contents per container" else "Contents", GOLD))
                    details[part].forEach { add(line(it, WHITE)) }
                    if (details.size > 1) add(line("Click for more (${part + 1}/${details.size})", YELLOW))
                } else if (row.item.endsWith("bundle") || row.item.endsWith("shulker_box")) {
                    add(line("Contents not recorded", GRAY))
                }
            }
            return item(material, "${row.quantity}x $title", lore, color, row.quantity)
        }
        val button = GuiItem(icon())
        button.setAction { event ->
            event.isCancelled = true
            if (details.size > 1 && event.whoClicked.uniqueId == viewer) {
                part = (part + 1) % details.size
                button.item = icon()
                gui.update()
            }
        }
        pane.addItem(button, 1 + i % 7, 1 + i / 7)
    }

    private fun StaticPane.button(x: Int, y: Int, material: Material, title: String, click: () -> Unit = {}) {
        addItem(GuiItem(item(material, title)) { event ->
            event.isCancelled = true
            click()
        }, x, y)
    }

    private fun line(value: String, color: NamedTextColor) =
        Component.text(value, color).decoration(TextDecoration.ITALIC, false)

    private fun item(
        material: Material, title: String, lore: List<Component> = emptyList(),
        color: NamedTextColor = GOLD, quantity: Int = 1,
    ) = ItemStack(material, quantity.coerceIn(1, material.maxStackSize.coerceAtLeast(1))).apply {
        itemMeta = itemMeta?.apply {
            displayName(line(title, color))
            lore(lore)
        }
    }

    companion object {
        private val names = OfflinePlayerNameCache()
    }
}
