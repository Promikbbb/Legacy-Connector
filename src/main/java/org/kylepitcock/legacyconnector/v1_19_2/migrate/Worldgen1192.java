package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.TagMatchTest;

import java.util.List;
import java.util.Optional;

/**
 * Forward stage C (1.19.2 to 1.20.1), stage 4 helpers for world generation code: what {@code mc-calls.tsv} ("stage 4" section) sends removed 1.19.2 calls to.
 * Written against the host (NeoForge 1.21.1) API; each method answers the way the 1.19.2 method did.
 */
public final class Worldgen1192 {
    private Worldgen1192() {
    }

    // ---- precipitation (1.19.4: a biome has precipitation or not, rain or snow follows the temperature) ------------------------------

    /** {@code Biome.getPrecipitation()}: 1.19.2 stored rain/snow/none; now it is "has precipitation" plus the temperature at a place (sea level here). */
    public static Biome.Precipitation getPrecipitation(Biome biome) {
        return biome.getPrecipitationAt(BlockPos.ZERO);
    }

    /** {@code Biome.BiomeBuilder.precipitation(Precipitation)}: rain and snow both mean "has precipitation" (snow then follows a cold temperature). */
    public static Biome.BiomeBuilder precipitation(Biome.BiomeBuilder builder, Biome.Precipitation precipitation) {
        return builder.hasPrecipitation(precipitation != Biome.Precipitation.NONE);
    }

    /** {@code Biome.getDownfall()} (removed in 1.19.3; the climate settings still hold it). */
    public static float getDownfall(Biome biome) {
        return biome.getModifiedClimateSettings().downfall();
    }

    /** {@code FeatureUtils.register(name, feature)}: a feature without configuration. */
    public static Holder<ConfiguredFeature<?, ?>> registerConfigured(String name, Feature<net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration> feature) {
        return codeRegistered(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE, name,
                new ConfiguredFeature<>(feature, net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration.INSTANCE));
    }

    // ---- biome generation settings (1.19.3: the builder resolves keys through lookups; the plain builder takes holders) ---------------

    /** A lookup that has nothing: a 1.19.2 builder only ever received holders, so the key overloads (added later) are never reached through it. */
    private static <T> HolderGetter<T> none() {
        return new HolderGetter<>() {
            @Override
            public Optional<Holder.Reference<T>> get(ResourceKey<T> key) {
                return Optional.empty();
            }

            @Override
            public Optional<net.minecraft.core.HolderSet.Named<T>> get(net.minecraft.tags.TagKey<T> tag) {
                return Optional.empty();
            }
        };
    }

    /**
     * {@code new BiomeGenerationSettings.Builder()}: the 1.19.2 builder had no lookups. It still takes holders, and the vanilla helpers a mod's
     * biome calls ({@code BiomeDefaultFeatures.addDripstone}, which name vanilla features by key since 1.19.3) get references by key from the
     * built-in registry stand-ins, written by id when the biome becomes data ({@link BuiltinRegistries1192#referenceLookup}).
     */
    /** {@code StructureSets.register(key, set)} (1.19.2's built-in structure sets): the set becomes data under its id, as BuiltinRegistries.register. */
    @SuppressWarnings("unchecked")
    public static Holder<net.minecraft.world.level.levelgen.structure.StructureSet> registerStructureSet(
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.structure.StructureSet> key, net.minecraft.world.level.levelgen.structure.StructureSet set) {
        return BuiltinRegistries1192.register((net.minecraft.core.Registry<net.minecraft.world.level.levelgen.structure.StructureSet>) BuiltinRegistries1192.registry("STRUCTURE_SETS"), key, set);
    }

    /** {@code StructureSets.register(key, structure, placement)} (1.19.2). */
    public static Holder<net.minecraft.world.level.levelgen.structure.StructureSet> registerStructureSet(
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.structure.StructureSet> key,
            Holder<net.minecraft.world.level.levelgen.structure.Structure> structure, net.minecraft.world.level.levelgen.structure.placement.StructurePlacement placement) {
        return registerStructureSet(key, new net.minecraft.world.level.levelgen.structure.StructureSet(structure, placement));
    }

    public static BiomeGenerationSettings.Builder newGenerationBuilder() {
        return new BiomeGenerationSettings.Builder(BuiltinRegistries1192.referenceLookup(net.minecraft.core.registries.Registries.PLACED_FEATURE),
                BuiltinRegistries1192.referenceLookup(net.minecraft.core.registries.Registries.CONFIGURED_CARVER));
    }

    /** {@code Builder.addFeature(Decoration, Holder)} returning the builder (the inherited method now returns the plain builder type). */
    public static BiomeGenerationSettings.Builder addFeature(BiomeGenerationSettings.Builder builder, GenerationStep.Decoration step, Holder<PlacedFeature> feature) {
        builder.addFeature(step, feature);
        return builder;
    }

    /** {@code Builder.addFeature(int, Holder)} returning the builder. */
    public static BiomeGenerationSettings.Builder addFeature(BiomeGenerationSettings.Builder builder, int step, Holder<PlacedFeature> feature) {
        builder.addFeature(step, feature);
        return builder;
    }

    /** {@code Builder.addCarver(Carving, Holder)} returning the builder. */
    public static BiomeGenerationSettings.Builder addCarver(BiomeGenerationSettings.Builder builder, GenerationStep.Carving step, Holder<ConfiguredWorldCarver<?>> carver) {
        builder.addCarver(step, carver);
        return builder;
    }

    /** {@code Builder.build()} (now inherited from the plain builder). */
    public static BiomeGenerationSettings build(BiomeGenerationSettings.Builder builder) {
        BiomeGenerationSettings settings = builder.build();
        // a 1.16 biome's surface builder goes with its settings (BiomeTerrain1165)
        org.kylepitcock.legacyconnector.v1_16_5.world.BiomeTerrain1165.settingsBuilt(builder, settings);
        return settings;
    }

    /**
     * NeoForge's biome modifier builder ({@code BiomeGenerationSettingsBuilder}) extended the vanilla {@code Builder} in 1.19.2, so its inherited
     * {@code addFeature} answered a {@code Builder}; now it extends the plain builder. The answer is a {@code Builder} that adds to it.
     */
    public static BiomeGenerationSettings.Builder addFeature(BiomeGenerationSettings.PlainBuilder target, GenerationStep.Decoration step, Holder<PlacedFeature> feature) {
        target.addFeature(step, feature);
        return target instanceof BiomeGenerationSettings.Builder b ? b : new Forwarding(target);
    }

    /** As {@link #addFeature(BiomeGenerationSettings.PlainBuilder, GenerationStep.Decoration, Holder)}, by step index. */
    public static BiomeGenerationSettings.Builder addFeature(BiomeGenerationSettings.PlainBuilder target, int step, Holder<PlacedFeature> feature) {
        target.addFeature(step, feature);
        return target instanceof BiomeGenerationSettings.Builder b ? b : new Forwarding(target);
    }

    /** As {@link #addFeature(BiomeGenerationSettings.PlainBuilder, GenerationStep.Decoration, Holder)}, for a carver. */
    public static BiomeGenerationSettings.Builder addCarver(BiomeGenerationSettings.PlainBuilder target, GenerationStep.Carving step, Holder<ConfiguredWorldCarver<?>> carver) {
        target.addCarver(step, carver);
        return target instanceof BiomeGenerationSettings.Builder b ? b : new Forwarding(target);
    }

    /** A {@code Builder} whose additions go to another builder (chained calls on what {@code addFeature} answered keep adding to the biome's builder). */
    static final class Forwarding extends BiomeGenerationSettings.Builder {
        private final BiomeGenerationSettings.PlainBuilder target;

        Forwarding(BiomeGenerationSettings.PlainBuilder target) {
            super(none(), none());
            this.target = target;
        }

        @Override
        public BiomeGenerationSettings.PlainBuilder addFeature(GenerationStep.Decoration step, Holder<PlacedFeature> feature) {
            target.addFeature(step, feature);
            return this;
        }

        @Override
        public BiomeGenerationSettings.PlainBuilder addFeature(int step, Holder<PlacedFeature> feature) {
            target.addFeature(step, feature);
            return this;
        }

        @Override
        public BiomeGenerationSettings.PlainBuilder addCarver(GenerationStep.Carving step, Holder<ConfiguredWorldCarver<?>> carver) {
            target.addCarver(step, carver);
            return this;
        }

        @Override
        public BiomeGenerationSettings build() {
            return target.build();
        }
    }

    // ---- features registered in code (1.19.2 built-in registries; 1.19.3 made world generation data only) ----------------------------

    /**
     * {@code FeatureUtils.register(name, feature, config)}: 1.19.2 put the configured feature into the built-in registry under {@code name}, where data
     * (biome modifiers, other features) found it by id. The feature becomes a file of the layer's data pack under that id ({@link WorldgenData1192}); the
     * code keeps a holder of the same object.
     */
    public static <FC extends FeatureConfiguration, F extends Feature<FC>> Holder<ConfiguredFeature<?, ?>> registerConfigured(String name, F feature, FC config) {
        return codeRegistered(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE, name, new ConfiguredFeature<>(feature, config));
    }

    /**
     * 1.19.2's {@code FeatureUtils.register}/{@code PlacementUtils.register} called {@code BuiltinRegistries.register}: the holder is a reference of the
     * built-in registry's stand-in, bound to the object ({@link BuiltinRegistries1192#register}, which also writes the data pack file). Data written
     * from such holders (a biome's feature list) names them by id, as 1.19.2's data did; a direct holder there, beside the references to vanilla's
     * features, made a list 1.21.1 refuses ("Mixed type list") and the biome was left out.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> Holder<T> codeRegistered(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> registry, String name, T value) {
        return BuiltinRegistries1192.register((net.minecraft.core.Registry<T>) BuiltinRegistries1192.standIn(registry),
                net.minecraft.resources.ResourceKey.create(registry, WorldgenData1192.id(name)), value);
    }

    /** {@code PlacementUtils.register(name, feature, modifiers...)}: the placed feature, likewise a data pack file under {@code name}. */
    public static Holder<PlacedFeature> registerPlaced(String name, Holder<ConfiguredFeature<?, ?>> feature, PlacementModifier[] modifiers) {
        return codeRegistered(net.minecraft.core.registries.Registries.PLACED_FEATURE, name, new PlacedFeature(feature, List.of(modifiers)));
    }

    /** {@code PlacementUtils.register(name, feature, modifierList)}. */
    public static Holder<PlacedFeature> registerPlaced(String name, Holder<ConfiguredFeature<?, ?>> feature, List<PlacementModifier> modifiers) {
        return codeRegistered(net.minecraft.core.registries.Registries.PLACED_FEATURE, name, new PlacedFeature(feature, List.copyOf(modifiers)));
    }

    // ---- ore targets (1.19.2 static fields of OreFeatures; 1.19.3 made them locals of the data bootstrap) ------------------------------

    public static RuleTest naturalStone() {
        return new TagMatchTest(BlockTags.BASE_STONE_OVERWORLD);
    }

    public static RuleTest stoneOreReplaceables() {
        return new TagMatchTest(BlockTags.STONE_ORE_REPLACEABLES);
    }

    public static RuleTest deepslateOreReplaceables() {
        return new TagMatchTest(BlockTags.DEEPSLATE_ORE_REPLACEABLES);
    }

    public static RuleTest netherrack() {
        return new BlockMatchTest(Blocks.NETHERRACK);
    }

    public static RuleTest netherOreReplaceables() {
        return new TagMatchTest(BlockTags.BASE_STONE_NETHER);
    }

    /**
     * 1.19.2's private {@code Structures.structure(TagKey<Biome>, spawns, step, terrain)} (reached through mixin invokers): the settings of a structure that
     * generates in a biome tag. 1.19.3 took the biomes as a holder set and 1.21.1 dropped the helper; the settings hold the tag as a named set, written by its
     * id when the structure becomes data, as 1.19.2 wrote it.
     */
    public static net.minecraft.world.level.levelgen.structure.Structure.StructureSettings structureSettings(
            net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome> biomes,
            java.util.Map<net.minecraft.world.entity.MobCategory, net.minecraft.world.level.levelgen.structure.StructureSpawnOverride> spawns,
            net.minecraft.world.level.levelgen.GenerationStep.Decoration step, net.minecraft.world.level.levelgen.structure.TerrainAdjustment terrain) {
        return new net.minecraft.world.level.levelgen.structure.Structure.StructureSettings(
                BuiltinRegistries1192.tag(net.minecraft.core.registries.Registries.BIOME, biomes), spawns, step, terrain);
    }

    /** {@code Biome.ClimateSettings.precipitation} (1.19.3 and older): none, or rain/snow as the temperature decides (snow below 0.15, vanilla's freezing line). */
    public static Biome.Precipitation climatePrecipitation(Biome.ClimateSettings climate) {
        if (!climate.hasPrecipitation()) return Biome.Precipitation.NONE;
        return climate.temperature() < 0.15F ? Biome.Precipitation.SNOW : Biome.Precipitation.RAIN;
    }

    public static float climateTemperature(Biome.ClimateSettings climate) {
        return climate.temperature();
    }

    public static Biome.TemperatureModifier climateTemperatureModifier(Biome.ClimateSettings climate) {
        return climate.temperatureModifier();
    }

    public static float climateDownfall(Biome.ClimateSettings climate) {
        return climate.downfall();
    }

    /** {@code new Biome.ClimateSettings(precipitation, temperature, modifier, downfall)}: rain and snow both mean "has precipitation". */
    public static Biome.ClimateSettings climateSettings(Biome.Precipitation precipitation, float temperature, Biome.TemperatureModifier modifier, float downfall) {
        return new Biome.ClimateSettings(precipitation != Biome.Precipitation.NONE, temperature, modifier, downfall);
    }

    /**
     * {@code new DiskConfiguration(state, radius, halfHeight, targets)} (until 1.19.2): 1.19.3 takes a rule based state provider and a target predicate,
     * as Mojang converted its own disks: the state everywhere, on blocks whose block is one of the targets'.
     */
    public static net.minecraft.world.level.levelgen.feature.configurations.DiskConfiguration diskConfiguration(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.util.valueproviders.IntProvider radius, int halfHeight, java.util.List<net.minecraft.world.level.block.state.BlockState> targets) {
        java.util.List<net.minecraft.world.level.block.Block> blocks = new java.util.ArrayList<>();
        for (net.minecraft.world.level.block.state.BlockState t : targets) if (!blocks.contains(t.getBlock())) blocks.add(t.getBlock());
        return new net.minecraft.world.level.levelgen.feature.configurations.DiskConfiguration(
                net.minecraft.world.level.levelgen.feature.stateproviders.RuleBasedBlockStateProvider.simple(net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider.simple(state)),
                net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate.matchesBlocks(blocks), radius, halfHeight);
    }
}
