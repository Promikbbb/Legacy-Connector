package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The layer's NeoForge providers for legacy objects ask the object's Forge {@code getCapability}; an object without its own answers through
 * {@link Caps1201#objectGetCapability}, which asked NeoForge, which asked the provider again (a server overflowed its stack ticking a mob). While a
 * provider asks an object, nested asks for that object answer nothing and the object's own body does not ask NeoForge again.
 */
class CapsBridgeReentryTest {
    static final class GameObject implements ICapabilityProvider {
        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return Caps1201.objectGetCapability(this, cap, side);
        }
    }

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aNestedAskForTheSameObjectAnswersNothing() {
        Object o = new Object();
        assertNull(Caps1201.bridged(o, () -> Caps1201.bridged(o, () -> "again")));
        Object other = new Object();
        assertEquals("other", Caps1201.bridged(o, () -> Caps1201.bridged(other, () -> "other")), "another object is still asked");
    }

    @Test
    void anObjectWithoutItsOwnAnswerIsAskedOnceWhileBridged() {
        GameObject o = new GameObject();
        int[] asked = {0};
        Object found = Caps1201.bridged(o, () -> {
            asked[0]++;
            // the provider asks the object; its body must not reach NeoForge (and through it this provider) again
            return o.getCapability(ForgeCapabilities.ITEM_HANDLER, null).resolve().orElse(null);
        });
        assertNull(found);
        assertEquals(1, asked[0]);
        assertTrue(!o.getCapability(ForgeCapabilities.ENERGY, null).isPresent(), "outside the bridge the object answers as before");
    }

    @Test
    void aCapabilityAModNeverFilledAnswersNothing() {
        GameObject o = new GameObject();
        assertTrue(!o.getCapability(null, null).isPresent());
        assertTrue(!Caps1201.getCapability(o, null).isPresent());
    }
}
