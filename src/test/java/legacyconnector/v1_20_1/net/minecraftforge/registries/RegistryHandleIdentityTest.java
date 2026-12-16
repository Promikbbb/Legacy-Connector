package legacyconnector.v1_20_1.net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Constructor;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.ForgeApi1201;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.20.1 had one handle per registry: {@code RegisterEvent.getForgeRegistry()} was the {@code ForgeRegistries} constant, and libraries test it with
 * {@code ==} before re-posting their own per-registry event to every mod. A new handle per call made that test fail, and nothing built on such a library
 * registered anything.
 */
class RegistryHandleIdentityTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static RegisterEvent event(ResourceKey<? extends Registry<?>> key) throws Exception {
        Constructor<RegisterEvent> c = RegisterEvent.class.getDeclaredConstructor(ResourceKey.class, Registry.class);
        c.setAccessible(true);
        return c.newInstance(key, BuiltInRegistries.REGISTRY.get(key.location()));
    }

    @Test
    void theRegisterEventsHandleIsTheForgeRegistriesConstant() throws Exception {
        assertSame(ForgeRegistries.BLOCKS, ForgeApi1201.registerEventForgeRegistry(event(Registries.BLOCK)));
        assertSame(ForgeRegistries.ITEMS, ForgeApi1201.registerEventForgeRegistry(event(Registries.ITEM)));
        assertSame(ForgeRegistries.ATTRIBUTES, ForgeApi1201.registerEventForgeRegistry(event(Registries.ATTRIBUTE)));
        assertSame(ForgeRegistries.MOB_EFFECTS, ForgeApi1201.registerEventForgeRegistry(event(Registries.MOB_EFFECT)));
        assertSame(ForgeRegistries.POTIONS, ForgeApi1201.registerEventForgeRegistry(event(Registries.POTION)));
    }

    @Test
    void everyWayToTheSameGameRegistryGivesOneHandle() {
        assertSame(ForgeRegistries.ITEMS, RegistryManager.ACTIVE.getRegistry(Registries.ITEM));
        assertSame(ForgeApi1201.wrap(BuiltInRegistries.GAME_EVENT), ForgeApi1201.wrap(BuiltInRegistries.GAME_EVENT));
        assertSame(ForgeApi1201.wrap(BuiltInRegistries.GAME_EVENT), RegistryManager.ACTIVE.getRegistry(Registries.GAME_EVENT));
    }

    @Test
    void aRegistryThatIsNotTheGamesGetsAHandleOfItsOwn() {
        MappedRegistry<net.minecraft.world.level.block.Block> other = new MappedRegistry<>(Registries.BLOCK, com.mojang.serialization.Lifecycle.stable());
        assertNotSame(ForgeRegistries.BLOCKS, ForgeRegistryWrapper.of(other));
        assertSame(other, ForgeRegistryWrapper.of(other).mcc$registry());
    }

    @Test
    void anUnknownIdIsNotInADefaultedRegistry() {
        // the item and block registries answer an unknown id with air; Forge's containsKey said false (mods register block items for the ids it lacks)
        var unknown = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacytest", "no_such_entry");
        org.junit.jupiter.api.Assertions.assertFalse(ForgeRegistries.ITEMS.containsKey(unknown));
        org.junit.jupiter.api.Assertions.assertFalse(ForgeRegistries.BLOCKS.containsKey(unknown));
        org.junit.jupiter.api.Assertions.assertTrue(ForgeRegistries.ITEMS.containsKey(net.minecraft.resources.ResourceLocation.withDefaultNamespace("stone")));
        org.junit.jupiter.api.Assertions.assertTrue(ForgeRegistries.ITEMS.containsKey(net.minecraft.resources.ResourceLocation.withDefaultNamespace("air")));
    }
}
