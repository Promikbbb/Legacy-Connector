package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Mod bus events Forge 1.20.1 never delivered to a handler on an object registered to the Forge bus ({@link ForgeApi1201#forgeModBusOnly}). */
class ForgeModBusOnly1201Test {
    @Test
    void configEventsOnTheGameBusNeverRan() {
        assertTrue(ForgeApi1201.forgeModBusOnly(net.neoforged.fml.event.config.ModConfigEvent.Loading.class));
        assertTrue(ForgeApi1201.forgeModBusOnly(net.neoforged.fml.event.config.ModConfigEvent.Reloading.class));
        assertTrue(ForgeApi1201.forgeModBusOnly(net.neoforged.fml.event.config.ModConfigEvent.class));
    }

    @Test
    void otherModBusEventsAreStillRouted() {
        assertFalse(ForgeApi1201.forgeModBusOnly(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent.class));
        assertFalse(ForgeApi1201.forgeModBusOnly(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class));
    }
}
