package net.badgersmc.em.infrastructure.listeners

import io.mockk.every
import io.mockk.mockk
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.StallRepository
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame

class ShopCreationStallLookupTest {
    private val stalls = mockk<StallRepository> {
        every { findByRegion(any(), any()) } returns null
    }
    private val stall = mockk<Stall>()

    @Test
    fun `sign and container in separate air regions resolve to the same registered stall`() {
        every { stalls.findByRegion("world", "stall4") } returns stall

        assertSame(stall, resolveShopCreationStall("world", sequenceOf("stall4__air_0002", "market"), stalls))
        assertSame(stall, resolveShopCreationStall("world", sequenceOf("stall4__air_0003", "market"), stalls))
    }

    @Test
    fun `standalone stall and unregistered regions keep their existing behavior`() {
        every { stalls.findByRegion("world", "stall51") } returns stall

        assertSame(stall, resolveShopCreationStall("world", sequenceOf("stall51", "market"), stalls))
        assertNull(resolveShopCreationStall("world", sequenceOf("stall4__air_0002", "market"), stalls))
        assertNull(resolveShopCreationStall("other_world", sequenceOf("stall51", "market"), stalls))
    }
}
