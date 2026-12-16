package legacyconnector.v1_20_1.net.minecraftforge.fml;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Forge 1.20.1's {@code ModLoader.hasCompletedState} (Moonlight asks for LOAD_REGISTRIES before it loads its configs). */
class ModLoaderStates1201Test {
    @Test
    void statesCompleteInForgesOrder() {
        ModLoader loader = ModLoader.get();
        ModLoader.completed("CONFIG_LOAD");
        assertTrue(loader.hasCompletedState("LOAD_REGISTRIES"));
        assertTrue(loader.hasCompletedState("CONFIG_LOAD"));
        assertFalse(loader.hasCompletedState("COMMON_SETUP"));
        assertFalse(loader.hasCompletedState("NO_SUCH_STATE"));
        ModLoader.completed("CONSTRUCT");
        assertTrue(loader.hasCompletedState("CONFIG_LOAD"), "a state never goes back");
    }

    @Test
    void registriesLoadedCompletesTheStatesBeforeConfigLoading() {
        // NeoForge's COMMON config load (Moonlight's check) comes after its registry initialization, before any lifecycle event
        assertTrue(ModLoader.completedState("LOAD_REGISTRIES", 0, true));
        assertTrue(ModLoader.completedState("CONSTRUCT", 0, true));
        assertFalse(ModLoader.completedState("CONFIG_LOAD", 0, true));
        assertFalse(ModLoader.completedState("LOAD_REGISTRIES", 0, false));
        assertTrue(ModLoader.completedState("COMMON_SETUP", ModLoader.STATES.indexOf("COMMON_SETUP") + 1, true));
    }
}
