package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge's {@code DungeonHooks.getRandomDungeonMob}: called from mods' world generators, so it must never throw. */
class DungeonMobs1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void emptyDataMapFallsBackToForgeDefaultsWithoutThrowing() {
        // no data maps are loaded here: NeoForge's own hook would throw NoSuchElementException
        RandomSource random = RandomSource.create(42);
        // Forge's three defaults, and the witch another test of this class may have added (the list is static)
        Set<EntityType<?>> defaults = Set.of(EntityType.SKELETON, EntityType.ZOMBIE, EntityType.SPIDER, EntityType.WITCH);
        for (int i = 0; i < 200; i++) {
            EntityType<?> type = assertDoesNotThrow(() -> DungeonMobs1201.randomMob(random));
            assertTrue(defaults.contains(type), "unexpected " + type);
        }
    }

    @Test
    void drawIsWeighted() {
        Map<EntityType<?>, Integer> weights = new LinkedHashMap<>();
        weights.put(EntityType.SKELETON, 1);
        weights.put(EntityType.ZOMBIE, 3);
        RandomSource random = RandomSource.create(7);
        int zombies = 0;
        for (int i = 0; i < 4000; i++) if (DungeonMobs1201.pick(random, weights) == EntityType.ZOMBIE) zombies++;
        assertTrue(zombies > 2700 && zombies < 3300, "zombies " + zombies);
    }

    @Test
    void zeroAndNegativeWeightsNeverDrawnAndEmptyListGivesZombie() {
        Map<EntityType<?>, Integer> weights = new LinkedHashMap<>();
        weights.put(EntityType.SKELETON, 0);
        weights.put(EntityType.SPIDER, -5);
        weights.put(EntityType.CAVE_SPIDER, 2);
        RandomSource random = RandomSource.create(3);
        for (int i = 0; i < 100; i++) assertEquals(EntityType.CAVE_SPIDER, DungeonMobs1201.pick(random, weights));
        assertEquals(EntityType.ZOMBIE, DungeonMobs1201.pick(random, Map.of()));
    }

    @Test
    void codeRegisteredMobsJoinTheForgeList() {
        DungeonMobs1201.add(EntityType.WITCH, 50);
        Map<EntityType<?>, Integer> list = DungeonMobs1201.forgeList();
        assertEquals(200, list.get(EntityType.ZOMBIE));
        assertTrue(list.get(EntityType.WITCH) >= 50);
    }
}
