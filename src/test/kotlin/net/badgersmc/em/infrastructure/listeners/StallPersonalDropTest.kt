package net.badgersmc.em.infrastructure.listeners

import io.mockk.every
import io.mockk.mockk
import net.badgersmc.em.application.StallAccessIndex
import net.badgersmc.em.application.StallAccessSettingsService
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.domain.ports.MarketMutationGate
import net.badgersmc.em.domain.stall.*
import org.bukkit.Location
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.entity.ItemMergeEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.potion.PotionEffect
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import java.time.Instant
import java.util.UUID
import kotlin.test.*

class StallPersonalDropTest {
    private val owner = UUID.randomUUID()
    private val stall = Stall(StallId("a"), "a", "world", StallState.OWNED, OwnerRef.solo(owner),
        Instant.parse("2026-12-11T00:00:00Z"), 100, RentTerms.formula(1.0))
    private val next = stall.copy(id = StallId("b"), regionId = "b")
    private val visitors = mapOf(StallCapability.ITEM_PICKUP to false)
    private val position = mockk<Location>()
    private val ground = mockk<Location>()
    private val visitor = player()
    private val other = player()
    private var locked = false
    private lateinit var server: ServerMock
    private lateinit var index: StallAccessIndex
    private lateinit var access: StallAccessSettingsService
    private lateinit var listener: StallAccessListener
    private val regions = mockk<StallAccessRegions>()

    private fun player(id: UUID = UUID.randomUUID()) = mockk<Player> {
        every { uniqueId } returns id
        every { location } returns position
        every { hasPermission(any<String>()) } returns false
        every { activePotionEffects } returns emptyList()
    }

    @BeforeTest fun setup() {
        server = MockBukkit.mock()
        val stalls = listOf(stall, next)
        val store = mockk<StallRepository>(relaxed = true)
        every { store.all() } returns stalls
        index = StallAccessIndex(store).also { it.rebuild() }
        val settings = mockk<StallAccessSettingsRepository>()
        every { settings.all() } returns stalls.map { StallAccessSettings.defaults(it).copy(visitorFlags = visitors) }
        every { settings.save(any(), any()) } answers { firstArg() }
        val gate = mockk<MarketMutationGate>()
        every { gate.isStallLocked(any()) } answers { locked }
        access = StallAccessSettingsService(index, settings, mockk<GuildProvider>(relaxed = true), gate)
        every { regions.at(position) } returns listOf(stall)
        every { regions.at(ground) } returns listOf(stall)
        listener = StallAccessListener(regions, access)
        server.pluginManager.registerEvents(listener, MockBukkit.createMockPlugin())
    }

    @AfterTest fun cleanup() = MockBukkit.unmock()

    private fun item() = mockk<Item> { every { location } returns ground }
    private fun <E : Event> fire(event: E): E = event.also { server.pluginManager.callEvent(it) }
    private fun drop(who: Player = visitor, cancelled: Boolean = false): Item {
        val dropped = item()
        fire(PlayerDropItemEvent(who, dropped).apply { isCancelled = cancelled })
        return dropped
    }
    private fun pickup(dropped: Item, who: Player = visitor, remaining: Int = 0) =
        !fire(EntityPickupItemEvent(who, dropped, remaining)).isCancelled

    @Test fun `visitor can reclaim a personal drop but does not gain general pickup`() {
        val dropped = drop()
        assertFalse(pickup(dropped, other))
        assertTrue(pickup(dropped, remaining = 1))
        assertTrue(pickup(dropped))
        assertFalse(pickup(item()))
        assertTrue(pickup(item(), player(owner)))
    }

    @Test fun `thrower without an observed drop and cancelled drops have no claim`() {
        val untracked = item()
        every { untracked.thrower } returns visitor.uniqueId
        assertFalse(pickup(untracked))
        assertFalse(pickup(drop(cancelled = true)))
        assertTrue(fire(EntityPickupItemEvent(visitor, drop(), 0).apply { isCancelled = true }).isCancelled)
    }

    @Test fun `same visitor drops merge but mixed and unrecorded drops stay separate in either direction`() {
        val mine = drop()
        val alsoMine = drop()
        val theirs = drop(other)
        val stock = item()
        assertFalse(fire(ItemMergeEvent(mine, alsoMine)).isCancelled)
        assertTrue(pickup(alsoMine))
        assertFalse(fire(ItemMergeEvent(stock, item())).isCancelled)
        for (foreign in listOf(theirs, stock)) {
            assertTrue(fire(ItemMergeEvent(mine, foreign)).isCancelled)
            assertTrue(fire(ItemMergeEvent(foreign, mine)).isCancelled)
            assertFalse(pickup(foreign))
        }
        assertTrue(pickup(theirs, other))
    }

    @Test fun `entry must be valid at drop and at pickup including after a blacklist`() {
        val mine = drop()
        access.edit(owner, "a") { it.copy(visitorFlags = visitors + (StallCapability.ENTRY to false)) }
        assertFalse(pickup(mine))
        val invalid = drop()
        access.edit(owner, "a") { it.copy(visitorFlags = visitors, blacklist = setOf(visitor.uniqueId)) }
        assertFalse(pickup(mine))
        access.edit(owner, "a") { it.copy(blacklist = emptySet()) }
        assertFalse(pickup(invalid))
    }

    @Test fun `an accepted mixed merge drops both claims even after partial stacking`() {
        val mine = drop()
        val theirs = drop(other)
        listener.onAcceptedMerge(ItemMergeEvent(mine, theirs))
        assertFalse(pickup(mine))
        assertFalse(pickup(theirs, other))
    }

    @Test fun `cancelled merge keeps both personal drops recoverable`() {
        val mine = drop()
        val theirs = drop(other)
        assertTrue(fire(ItemMergeEvent(mine, theirs).apply { isCancelled = true }).isCancelled)
        assertTrue(pickup(mine))
        assertTrue(pickup(theirs, other))
    }

    @Test fun `blocked effects are still enforced`() {
        val mine = drop()
        val effect = mockk<PotionEffect>()
        every { effect.type.name } returns "INVISIBILITY"
        every { visitor.activePotionEffects } returns listOf(effect)
        assertFalse(pickup(mine))
        val blocked = drop()
        every { visitor.activePotionEffects } returns emptyList()
        assertFalse(pickup(blocked))
    }

    @Test fun `stale or moderated stalls cannot grant the exception`() {
        val mine = drop()
        locked = true
        assertFalse(pickup(mine))
        val reserved = drop()
        locked = false
        assertFalse(pickup(reserved))
        index.invalidate("a")
        assertFalse(pickup(mine))
    }

    @Test fun `both actor and item must be in one matching stall at both ends`() {
        val mine = drop()
        every { regions.at(position) } returns emptyList()
        assertFalse(pickup(mine))
        val fromOutside = drop()
        every { regions.at(position) } returns listOf(stall)
        assertFalse(pickup(fromOutside))
        every { regions.at(ground) } returns listOf(stall, next)
        assertFalse(pickup(mine))
        val ambiguous = drop()
        every { regions.at(ground) } returns listOf(stall)
        assertFalse(pickup(ambiguous))
        every { regions.at(ground) } returns listOf(next)
        every { regions.at(position) } returns listOf(next)
        assertFalse(pickup(mine))
    }

    @Test fun `new tenancy cannot inherit the previous claim even with the same owner`() {
        val mine = drop()
        val newStall = stall.copy(ownerSince = stall.ownerSince!!.plusSeconds(60))
        index.save(newStall)
        access.edit(owner, "a") { it.copy(visitorFlags = visitors) }
        every { regions.at(position) } returns listOf(newStall)
        every { regions.at(ground) } returns listOf(newStall)
        assertFalse(pickup(mine))
        assertTrue(pickup(drop()))
    }

    @Test fun `after an item leaves the stall its ordinary merge cannot carry a claim back`() {
        val mine = drop()
        every { regions.at(ground) } returns emptyList()
        assertFalse(fire(ItemMergeEvent(item(), mine)).isCancelled)
        every { regions.at(ground) } returns listOf(stall)
        assertFalse(pickup(mine))
    }

    @Test fun `replacing a moderation reservation fences earlier drops`() {
        val mine = drop()
        val updated = stall.copy(moderationRevision = 1L)
        index.save(updated)
        every { regions.at(position) } returns listOf(updated)
        every { regions.at(ground) } returns listOf(updated)
        assertFalse(pickup(mine))
        assertTrue(pickup(drop()))
    }

    @Test fun `ordinary pickup stays unchanged outside stalls and for an open visitor flag`() {
        access.edit(owner, "a") { it.copy(visitorFlags = emptyMap()) }
        assertTrue(pickup(item()))
        assertFalse(fire(ItemMergeEvent(drop(), item())).isCancelled)
        every { regions.at(ground) } returns emptyList()
        every { regions.at(position) } returns emptyList()
        assertTrue(pickup(item()))
        assertFalse(fire(ItemMergeEvent(drop(), item())).isCancelled)
    }
}
