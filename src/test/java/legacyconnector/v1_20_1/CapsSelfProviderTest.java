package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.20.1's game objects were capability providers; the layer's mixins make entities, block entities, stacks and chunks implement the facade
 * with {@link Caps1201#objectGetCapability} as the body. A handler that passes such an object on as a provider keeps the object itself (a library
 * typed {@code E extends ICapabilityProvider} cast it back to the entity), and an object attached to itself answers without asking itself again.
 */
class CapsSelfProviderTest {
    /** Stands for a game object as the mixins make it. */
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
        // a handler that attaches the object itself, as a library holding "E extends ICapabilityProvider" did on Forge
        NeoForge.EVENT_BUS.addListener((AttachCapabilitiesEvent<?> event) -> {
            if (event.getObject() instanceof GameObject o) event.addCapability(ResourceLocation.fromNamespaceAndPath("test", "self"), Caps1201.asProvider(o));
        });
    }

    @Test
    void aGameObjectPassedOnAsAProviderIsItself() {
        GameObject o = new GameObject();
        assertSame(o, Caps1201.asProvider(o));
        assertTrue(Caps1201.isProvider(o));
    }

    @Test
    void anObjectAttachedToItselfAnswersWithoutRecursing() {
        GameObject o = new GameObject();
        assertFalse(Caps1201.getCapability(o, ForgeCapabilities.ENERGY, null).isPresent());
        assertFalse(Caps1201.getCapability(o, ForgeCapabilities.ITEM_HANDLER).isPresent());
    }
}
