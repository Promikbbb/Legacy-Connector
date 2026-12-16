package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_20_1.ForgeApi1201;
import legacyconnector.v1_20_1.ForgeApiTail1201;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Enchantments were a static registry under {@code Registries.ENCHANTMENT} in 1.20.1; the layer keeps the mods' enchantment objects in its own registry.
 * A registration made under the vanilla key (a library's {@code RegistryObject.create(id, Registries.ENCHANTMENT, modid)}, a mod's
 * {@code DeferredRegister.create(Registries.ENCHANTMENT, modid)}) goes there, and the registration event is repeated under the vanilla key for listeners
 * that compare with it. Before, such a holder threw "Registry not present" on its first read (a server crash in a pack run).
 */
class EnchantmentRegistrationKey1201Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void theVanillaEnchantmentKeyRegistersIntoTheLegacyRegistry() {
        assertSame(LegacyEnchantments.KEY, ForgeApiTail1201.registrationKey(Registries.ENCHANTMENT));
        assertSame(Registries.ITEM, ForgeApiTail1201.registrationKey(Registries.ITEM));
    }

    @Test
    void aHolderMadeUnderTheVanillaKeyBindsToTheLegacyRegistry() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("lctest", "tempting");
        var holder = ForgeApiTail1201.holderCreateWithNamespace(id, Registries.ENCHANTMENT, "lctest");
        assertEquals(LegacyEnchantments.KEY.location(), holder.getKey().registry());
        assertEquals(id, holder.getId());
    }

    @Test
    void aDeferredRegisterUnderTheVanillaKeyUsesTheLegacyRegistry() {
        assertSame(LegacyEnchantments.KEY, ForgeApi1201.createDeferredKey(Registries.ENCHANTMENT, "lctest").getRegistryKey());
        assertSame(Registries.ITEM, ForgeApi1201.createDeferredKey(Registries.ITEM, "lctest").getRegistryKey());
        assertSame(LegacyEnchantments.KEY, ForgeApi1201.createDeferredOptional(Registries.ENCHANTMENT.location(), "lctest").getRegistryKey());
    }

    @Test
    void theRepeatedEventCarriesTheVanillaKeyAndWritesIntoTheLegacyRegistry() {
        var event = LegacyEnchantments.vanillaKeyEvent();
        assertNotNull(event);
        assertEquals(Registries.ENCHANTMENT, event.getRegistryKey());
        assertSame(LegacyEnchantments.REGISTRY, event.getRegistry());
    }

    private static net.neoforged.neoforge.registries.RegisterEvent firstEvent() throws ReflectiveOperationException {
        var c = net.neoforged.neoforge.registries.RegisterEvent.class.getDeclaredConstructor(net.minecraft.resources.ResourceKey.class, net.minecraft.core.Registry.class);
        c.setAccessible(true);
        return c.newInstance(LegacyEnchantments.KEY, LegacyEnchantments.REGISTRY);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aListenerThatRegisteredInTheFirstEventSitsOutTheRepeat() throws ReflectiveOperationException {
        int[] registering = {0};
        int[] idle = {0};
        java.util.function.Consumer<net.neoforged.bus.api.Event> registers = org.kylepitcock.legacyconnector.v1_20_1.RegisterOrder1201.ordered(e -> {
            registering[0]++;
            // a library re-posting Forge's registry event resolves either key to the same registry: it would add the entries again
            var reg = ((net.neoforged.neoforge.registries.RegisterEvent) e).getRegistry();
            net.minecraft.core.Registry.register((net.minecraft.core.Registry) reg, ResourceLocation.fromNamespaceAndPath("lctest", "repeat_" + registering[0]), new Object());
        });
        java.util.function.Consumer<net.neoforged.bus.api.Event> comparesVanillaKey = org.kylepitcock.legacyconnector.v1_20_1.RegisterOrder1201.ordered(e -> idle[0]++);
        var first = firstEvent();
        registers.accept(first);
        comparesVanillaKey.accept(first);
        var repeat = LegacyEnchantments.vanillaKeyEvent();
        registers.accept(repeat);
        comparesVanillaKey.accept(repeat);
        assertEquals(1, registering[0], "registered in the first event: not handed the repeat");
        assertEquals(2, idle[0], "registered nothing in the first event: handed the repeat");
    }
}
