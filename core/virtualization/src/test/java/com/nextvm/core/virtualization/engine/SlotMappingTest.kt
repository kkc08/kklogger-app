package com.nextvm.core.virtualization.engine

import org.junit.Assert.*
import org.junit.Test

class SlotMappingTest {
    @Test fun compactSlotsOnlyExposeDeclaredStubs() {
        val registry = StubRegistry()
        for (slot in 0..9) {
            val mapping = registry.getMapping(slot)!!
            val compact = slot >= 5
            assertEquals(if (compact) 3 else 5, mapping.stubActivityStandard.size)
            assertEquals(if (compact) 1 else 2, mapping.stubActivitySingleTop.size)
            assertEquals(if (compact) 1 else 2, mapping.stubActivitySingleTask.size)
            assertEquals(1, mapping.stubActivitySingleInstance.size)
            assertEquals(if (compact) 3 else 5, mapping.stubServices.size)
            assertEquals(if (compact) 2 else 3, mapping.stubProviders.size)
            assertEquals(if (compact) 1 else 2, mapping.stubReceivers.size)
            assertTrue(mapping.allComponents().all { registry.getSlotForStub(it) == slot })
        }
    }

    @Test fun restoreKeepsRecordedSlotsAndRejectsCollisions() {
        val manager = VirtualProcessManager(3)
        assertTrue(manager.reserveSlot("second", 1))
        assertTrue(manager.reserveSlot("first", 0))
        assertFalse(manager.reserveSlot("third", 1))
        assertEquals(2, manager.allocateSlot("third"))
        assertEquals(1, manager.getSlotForInstance("second"))
        manager.releaseSlotForInstance("second")
        assertTrue(manager.reserveSlot("fourth", 1))
        assertEquals(0, manager.getSlotForInstance("first"))
    }
}
