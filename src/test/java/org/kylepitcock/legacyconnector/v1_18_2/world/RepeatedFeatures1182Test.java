package org.kylepitcock.legacyconnector.v1_18_2.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import net.neoforged.neoforge.common.world.BiomeGenerationSettingsBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** ATM7 run 97: a biome step that lists one placed feature twice is a cycle for 1.21.1's feature index ("Feature order cycle found"). */
class RepeatedFeatures1182Test {
    @BeforeAll
    static void boot() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Holder<PlacedFeature> placed(int chance) {
        return Holder.direct(new PlacedFeature(Holder.direct(new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE)),
                List.of(RarityFilter.onAverageOnceEvery(chance))));
    }

    @Test
    void theLaterRepeatOfAFeatureGoes() {
        BiomeGenerationSettingsBuilder g = new BiomeGenerationSettingsBuilder(BiomeGenerationSettings.EMPTY);
        Holder<PlacedFeature> a = placed(3), b = placed(5), c = placed(7);
        g.addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, a);
        g.addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, b);
        g.addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, a);
        g.addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, c);
        g.addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, a);
        int dropped = Biomes1182.dropRepeatedFeatures(ResourceLocation.withDefaultNamespace("test"), g);
        assertEquals(1, dropped);
        List<Holder<PlacedFeature>> ores = g.getFeatures(GenerationStep.Decoration.UNDERGROUND_ORES);
        assertEquals(3, ores.size());
        assertSame(a, ores.get(0));
        assertSame(b, ores.get(1));
        assertSame(c, ores.get(2));
        assertEquals(1, g.getFeatures(GenerationStep.Decoration.VEGETAL_DECORATION).size(), "the same feature in another step stays");
    }

    /** ATM7 runs 98 and 100: a legacy placed feature whose configured feature holder has no value; dropping it must not throw. */
    @Test
    void aPlacedFeatureWithoutAConfiguredFeatureIsDropped() {
        BiomeGenerationSettingsBuilder g = new BiomeGenerationSettingsBuilder(BiomeGenerationSettings.EMPTY);
        Holder<PlacedFeature> empty = Holder.direct(new PlacedFeature(Holder.direct(null), List.of()));
        g.addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, empty);
        g.addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, placed(5));
        g.addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, empty);
        assertEquals(2, Biomes1182.dropRepeatedFeatures(ResourceLocation.withDefaultNamespace("test"), g));
        assertEquals(1, g.getFeatures(GenerationStep.Decoration.UNDERGROUND_ORES).size(), "both copies go: it can never place (ATM7 run 100)");
    }
}
