package org.kylepitcock.legacyconnector.v1_17_1.world;

import net.minecraft.core.Holder;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.RandomFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.CountPlacement;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import net.minecraft.world.level.levelgen.feature.WeightedPlacedFeature;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.Worldgen1192;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Forward stage A2 (1.17.1 to 1.18.2), features: the calls of 1.17's configured-feature API ({@code forward/1.17.1/mc-calls.tsv}). 1.17 configured a
 * feature ({@code feature.configured(config)}) and decorated it in place ({@code .rangeUniform(...).squared().count(20)}); 1.18 keeps the configured
 * feature and puts the placement in a placed feature. Here a decorated feature is a {@link DecoratedFeature1171}, and a biome gets a placed feature
 * that runs its modifiers, then 1.18's biome check (1.17 decorated a chunk with the features of its own biome).
 */
public final class Features1171 {
    private Features1171() {
    }

    /** The layer's features and placement types of 1.17 (called by the mod class with the mod bus). */
    public static void register(IEventBus modBus) {
        DeferredRegister<Feature<?>> features = DeferredRegister.create(Registries.FEATURE, "legacyconnector");
        features.register("decorated_1171", () -> DecoratedFeature1171.INSTANCE);
        features.register("random_patch_1171", () -> RandomPatchFeature1171.INSTANCE);
        features.register(modBus);
        Placements1171.register(modBus);
        modBus.addListener((net.neoforged.neoforge.registries.NewRegistryEvent e) -> e.register(DECORATORS));
    }

    /**
     * Forge 36/37's {@code ForgeRegistries.DECORATORS}: mods register their own decorators there. A registry of the layer ({@code
     * legacyconnector:decorator_1171}, not synced) holds them; they run where a configured feature uses them ({@link Placements1171.ModDecorator}).
     */
    public static final net.minecraft.resources.ResourceKey<net.minecraft.core.Registry<FeatureDecorator1171<?>>> DECORATOR_KEY =
            net.minecraft.resources.ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "decorator_1171"));
    private static final net.minecraft.core.Registry<FeatureDecorator1171<?>> DECORATORS =
            new net.neoforged.neoforge.registries.RegistryBuilder<>(DECORATOR_KEY).sync(false).create();

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry decorators() {
        return new legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper(DECORATORS);
    }

    /** 1.18 dropped {@code ParticleTypes.BARRIER} (the barrier icon is {@code BLOCK_MARKER} with a block state now, not a simple type): the nearest simple one. */
    public static net.minecraft.core.particles.SimpleParticleType barrierParticle() {
        return net.minecraft.core.particles.ParticleTypes.SMOKE;
    }

    /** A 1.17 mushroom block's huge mushroom: none (1.17 grew only the vanilla red and brown ones, by block identity). */
    public static java.util.function.Supplier<?> noHugeMushroom(net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
        return null;
    }

    /**
     * 1.16/1.17's {@code VanillaBiomes.theVoidBiome()}: a biome made in code (1.18 made biomes data). The void's climate and colours, no features and no
     * spawns; the object is not the registered {@code minecraft:the_void}.
     */
    public static net.minecraft.world.level.biome.Biome theVoidBiome() {
        return new net.minecraft.world.level.biome.Biome.BiomeBuilder().hasPrecipitation(false).temperature(0.5F).downfall(0.5F)
                .specialEffects(new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder().waterColor(4159204).waterFogColor(329011).fogColor(12638463)
                        .skyColor(8103167).ambientMoodSound(net.minecraft.world.level.biome.AmbientMoodSettings.LEGACY_CAVE_SETTINGS).build())
                .mobSpawnSettings(new net.minecraft.world.level.biome.MobSpawnSettings.Builder().build())
                .generationSettings(net.minecraft.world.level.biome.BiomeGenerationSettings.EMPTY).build();
    }

    /** {@code feature.configured(config)}; a 1.17 random patch configuration given to the game's patch features runs 1.17's patch (RandomPatchFeature1171). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ConfiguredFeature<?, ?> configured(Feature<?> feature, FeatureConfiguration config) {
        if (config instanceof RandomPatchConfiguration1171 patch && (feature == Feature.RANDOM_PATCH || feature == Feature.FLOWER || feature == Feature.NO_BONEMEAL_FLOWER)) {
            return new ConfiguredFeature<>(RandomPatchFeature1171.INSTANCE, patch);
        }
        return new ConfiguredFeature(feature, config);
    }

    /** 1.16/1.17 {@code new SpringConfiguration(fluid, requiresBlockBelow, rockCount, holeCount, Set<Block> validBlocks)}: 1.18 takes the blocks as a holder set. */
    @SuppressWarnings("deprecation")
    public static net.minecraft.core.HolderSet<net.minecraft.world.level.block.Block> blockSet(java.util.Set<?> blocks) {
        List<Holder<net.minecraft.world.level.block.Block>> holders = new ArrayList<>();
        if (blocks != null) for (Object b : blocks) if (b instanceof net.minecraft.world.level.block.Block block) holders.add(block.builtInRegistryHolder());
        return net.minecraft.core.HolderSet.direct(holders);
    }

    /** {@code configuredFeature.decorated(decorator)}: the decorator's positions, then the feature's own decoration at each (one flat list). */
    public static ConfiguredFeature<?, ?> decorated(ConfiguredFeature<?, ?> feature, ConfiguredDecorator1171 decorator) {
        if (feature.feature() == DecoratedFeature1171.INSTANCE && feature.config() instanceof DecoratedFeature1171.Config inner) {
            List<PlacementModifier> all = new ArrayList<>(decorator.modifiers());
            all.addAll(inner.placement());
            return new ConfiguredFeature<>(DecoratedFeature1171.INSTANCE, new DecoratedFeature1171.Config(inner.feature(), List.copyOf(all)));
        }
        return new ConfiguredFeature<>(DecoratedFeature1171.INSTANCE, new DecoratedFeature1171.Config(Holder.direct(feature), decorator.modifiers()));
    }

    public static ConfiguredFeature<?, ?> squared(ConfiguredFeature<?, ?> feature) {
        return decorated(feature, ConfiguredDecorator1171.of(InSquarePlacement.spread()));
    }

    public static ConfiguredFeature<?, ?> count(ConfiguredFeature<?, ?> feature, int count) {
        return decorated(feature, ConfiguredDecorator1171.of(CountPlacement.of(count)));
    }

    public static ConfiguredFeature<?, ?> count(ConfiguredFeature<?, ?> feature, IntProvider count) {
        return decorated(feature, ConfiguredDecorator1171.of(CountPlacement.of(count)));
    }

    public static ConfiguredFeature<?, ?> rarity(ConfiguredFeature<?, ?> feature, int chance) {
        return decorated(feature, ConfiguredDecorator1171.of(RarityFilter.onAverageOnceEvery(chance)));
    }

    public static ConfiguredFeature<?, ?> range(ConfiguredFeature<?, ?> feature, RangeDecoratorConfiguration1171 range) {
        return decorated(feature, ConfiguredDecorator1171.of(HeightRangePlacement.of(range.height)));
    }

    /** 1.16's {@code range(maximum)}: {@code RANGE} with {@code (0, 0, maximum)}. */
    public static ConfiguredFeature<?, ?> range(ConfiguredFeature<?, ?> feature, int maximum) {
        return range(feature, new RangeDecoratorConfiguration1171(0, 0, maximum));
    }

    /** 1.16's {@code chance(n)}: one in {@code n}. */
    public static ConfiguredFeature<?, ?> chance(ConfiguredFeature<?, ?> feature, int chance) {
        return rarity(feature, Math.max(1, chance));
    }

    /** 1.16's {@code countRandom(n)}: {@code COUNT} with {@code FeatureSpread.of(0, n)}, 0 to n. */
    public static ConfiguredFeature<?, ?> countRandom(ConfiguredFeature<?, ?> feature, int count) {
        return count(feature, net.minecraft.util.valueproviders.UniformInt.of(0, Math.max(0, count)));
    }

    public static ConfiguredFeature<?, ?> rangeUniform(ConfiguredFeature<?, ?> feature, VerticalAnchor bottom, VerticalAnchor top) {
        return decorated(feature, ConfiguredDecorator1171.of(HeightRangePlacement.uniform(bottom, top)));
    }

    public static ConfiguredFeature<?, ?> rangeTriangle(ConfiguredFeature<?, ?> feature, VerticalAnchor bottom, VerticalAnchor top) {
        return decorated(feature, ConfiguredDecorator1171.of(HeightRangePlacement.triangle(bottom, top)));
    }

    /** The placed feature a biome gets for a 1.17 configured feature: its decoration (if any), then the biome check. */
    public static Holder<PlacedFeature> placed(ConfiguredFeature<?, ?> feature) {
        return placed(feature, true);
    }

    /** A 1.17 configured feature as a placed feature: its decoration (if any), then (for a biome's own list) the biome check. */
    static Holder<PlacedFeature> placed(ConfiguredFeature<?, ?> feature, boolean biomeCheck) {
        // a feature whose mod class failed to load (null): refused here, where the mod adds it, not when a chunk places it
        if (feature == null || feature.feature() == null) throw new IllegalStateException("a configured feature without a feature (its class did not load)");
        List<PlacementModifier> modifiers = new ArrayList<>();
        Holder<ConfiguredFeature<?, ?>> inner;
        if (feature.feature() == DecoratedFeature1171.INSTANCE && feature.config() instanceof DecoratedFeature1171.Config decorated) {
            inner = decorated.feature();
            modifiers.addAll(decorated.placement());
        } else {
            inner = Holder.direct(feature);
        }
        if (inner.value() == null || inner.value().feature() == null) throw new IllegalStateException("a decorated feature without a feature (its class did not load)");
        if (biomeCheck) modifiers.add(BiomeFilter.biome());
        return Holder.direct(org.kylepitcock.legacyconnector.v1_16_5.world.TwinOres1165.adaptPlacedFeature(inner, modifiers));
    }

    /**
     * 1.16/1.17 {@code new WeightedConfiguredFeature(feature, chance)} and {@code configuredFeature.weighted(chance)}: 1.18's weighted entry of a random
     * selector holds a placed feature. The configured feature's own decoration (if any) becomes its placement; no biome check (the selector is placed
     * itself, and 1.17 ran the chosen feature where the selector stood).
     */
    public static WeightedPlacedFeature weighted(ConfiguredFeature<?, ?> feature, float chance) {
        return new WeightedPlacedFeature(placed(feature, false), chance);
    }

    /**
     * 1.16/1.17 {@code new RandomFeatureConfiguration(List<WeightedConfiguredFeature>, ConfiguredFeature defaultFeature)} (1.16's
     * {@code MultipleRandomFeatureConfig}): the entries are already 1.18 weighted placed features ({@link #weighted}); the default becomes a placed feature.
     */
    @SuppressWarnings("unchecked")
    public static RandomFeatureConfiguration randomFeatures(List<?> features, ConfiguredFeature<?, ?> defaultFeature) {
        return new RandomFeatureConfiguration((List<WeightedPlacedFeature>) List.copyOf(features), placed(defaultFeature, false));
    }

    /**
     * 1.16/1.17 {@code Features.register(name, configuredFeature)} (private; mods reach it through a static {@code @Invoker}): what its body did,
     * {@code Registry.register(BuiltinRegistries.CONFIGURED_FEATURE, name, feature)}, through the layer's path for that call; answers the feature.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ConfiguredFeature<?, ?> register(String name, ConfiguredFeature<?, ?> feature) {
        return (ConfiguredFeature<?, ?>) org.kylepitcock.legacyconnector.v1_20_1.migrate.MiscCompat.registerLate(
                (net.minecraft.core.Registry) org.kylepitcock.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registry("CONFIGURED_FEATURE"), name, feature);
    }

    /** {@code generation.addFeature(step, configuredFeature)} (a biome builder, Forge's or the game's). */
    public static BiomeGenerationSettings.Builder addFeature(BiomeGenerationSettings.PlainBuilder builder, GenerationStep.Decoration step, ConfiguredFeature<?, ?> feature) {
        return Worldgen1192.addFeature(builder, step, placed(feature));
    }

    /** {@code generation.addFeature(stepIndex, () -> configuredFeature)}. */
    public static BiomeGenerationSettings.Builder addFeature(BiomeGenerationSettings.PlainBuilder builder, int step, Supplier<?> feature) {
        return Worldgen1192.addFeature(builder, step, placed((ConfiguredFeature<?, ?>) feature.get()));
    }
}
