package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.19.2's {@code FeatureUtils.register}/{@code PlacementUtils.register} gave references of the built-in registries. A biome built from them lists
 * them beside vanilla's features; written as data, every element must be a reference by id (1.21.1 refuses a list that mixes direct holders with
 * references, and the biome was left out of the world).
 */
class CodeRegisteredFeatures1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void codeRegisteredFeaturesAreBoundReferencesWrittenById() {
        Holder<ConfiguredFeature<?, ?>> configured = Worldgen1192.registerConfigured("cr1192test:noop", Feature.NO_OP);
        Holder<PlacedFeature> placed = Worldgen1192.registerPlaced("cr1192test:noop_placed", configured, new PlacementModifier[0]);
        assertEquals(Holder.Kind.REFERENCE, placed.kind());
        assertTrue(placed.isBound());
        assertSame(configured.value(), placed.value().feature().value());
        assertEquals(ResourceKey.create(Registries.PLACED_FEATURE, ResourceLocation.parse("cr1192test:noop_placed")), placed.unwrapKey().orElseThrow());

        // a biome's feature step: the mod's feature beside a vanilla one (a reference through the stand-in's lookup)
        Holder<PlacedFeature> vanilla = BuiltinRegistries1192.<PlacedFeature>referenceLookup(Registries.PLACED_FEATURE)
                .getOrThrow(ResourceKey.create(Registries.PLACED_FEATURE, ResourceLocation.withDefaultNamespace("ore_coal_upper")));
        var written = PlacedFeature.LIST_CODEC.encodeStart(BuiltinRegistries1192.dataOps(JsonOps.INSTANCE), HolderSet.direct(List.of(vanilla, placed)));
        JsonElement json = written.result().orElseThrow(() -> new AssertionError(written.error().orElseThrow().message()));
        assertEquals("[\"minecraft:ore_coal_upper\",\"cr1192test:noop_placed\"]", json.toString());
    }
}
