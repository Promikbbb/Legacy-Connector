package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.inventory.ItemCombinerMenuSlotDefinition;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;

/**
 * Forward stage C: methods a 1.19.2 class leaves out because 1.19.2 did not have them, but which 1.21.1 declares abstract
 * ({@code forward/1.19.2/mc-defaults.tsv}: the receiver as Object, then the 1.21.1 parameters), and converters for methods whose 1.19.2 form the class does
 * have ({@code forward/1.19.2/mc-bridges.tsv}). Each answer is what 1.19.2 did for such a class.
 */
public final class AbstractGaps1192 {
    private AbstractGaps1192() {}

    // ------------------------------------------------------------------ mc-defaults

    /** {@code CraftingRecipe.category()} (1.19.3): 1.19.2 had no recipe book categories for crafting; vanilla's own fallback is MISC. */
    public static CraftingBookCategory craftingCategory(Object recipe) {
        return CraftingBookCategory.MISC;
    }

    /**
     * {@code LevelReader.enabledFeatures()} (1.19.3) of a mod's own level or level reader (fake levels, path-finding caches): 1.19.2 had no feature flags,
     * so everything a 1.19.2 world held is in the default set; the running server's flags when there is one.
     */
    public static FeatureFlagSet enabledFeatures(Object level) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.getWorldData().enabledFeatures();
        return FeatureFlags.DEFAULT_FLAGS;
    }

    /** {@code LevelReader.registryAccess()} of a mod's own level reader that 1.19.2 never asked for: the registries of the running game. */
    public static RegistryAccess registryAccess(Object reader) {
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.MigrateContext.registries();
    }

    /** {@code HolderSet.unwrapKey()} (1.19.3) of a mod's own holder set: the tag its {@code unwrap()} names, as vanilla's named set answers. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Optional unwrapKey(Object set) {
        return ((HolderSet) set).unwrap().left();
    }

    /**
     * The configured feature a 1.19.2 tree grower answers as a holder, as the key 1.20.1's grower answers: a registered holder names its key; a direct one is
     * looked up by value in the running game's registry; null (no tree) when it is in none.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static net.minecraft.resources.ResourceKey featureKey(Holder holder) {
        if (holder == null) return null;
        Optional<net.minecraft.resources.ResourceKey> key = (Optional) holder.unwrapKey();
        if (key.isPresent()) return key.get();
        RegistryAccess registries = org.kylepitcock.legacyconnector.v1_20_1.migrate.MigrateContext.registries();
        if (registries == null) return null;
        Optional<net.minecraft.core.Registry> registry = (Optional) registries.registry(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE);
        if (registry.isEmpty()) return null;
        Optional<net.minecraft.resources.ResourceKey> found = registry.get().getResourceKey(holder.value());
        return found.orElse(null);
    }

    /** {@code TooltipFlag.isCreative()} (1.19.3) of a mod's own tooltip flag: 1.19.2 tooltips had no creative flag. */
    public static boolean isCreative(Object flag) {
        return false;
    }

    /** {@code LightEventListener.propagateLightSources(ChunkPos)} (1.20) of a mod's own light listener: 1.19.2 had no such pass, nothing to do. */
    public static void propagateLightSources(Object listener, ChunkPos pos) {
    }

    /**
     * {@code ItemCombinerMenu.createInputSlotDefinitions()} (1.19.4): 1.19.2's ItemCombinerMenu always made two input slots and a result slot at the anvil's
     * positions; the result slot's pickup and take still go through the menu's own {@code mayPickup}/{@code onTake}.
     */
    public static ItemCombinerMenuSlotDefinition combinerSlots(Object menu) {
        return ItemCombinerMenuSlotDefinition.create()
                .withSlot(0, 27, 47, stack -> true)
                .withSlot(1, 76, 47, stack -> true)
                .withResultSlot(2, 134, 47)
                .build();
    }

    /** {@code Tag.sizeInBytes()} (after 1.19.2) of a mod's own NBT tag type: 1.19.2 did not count memory per tag; a tag counts as one object header. */
    public static int tagSize(Object tag) {
        return net.minecraft.nbt.Tag.OBJECT_HEADER;
    }

    // ------------------------------------------------------------------ mc-bridges converters

    /** {@code playSeededSound}: 1.19.3 passes the sound as a holder, the 1.19.2 override takes the sound itself. */
    public static SoundEvent sound(Holder<SoundEvent> sound) {
        return sound.value();
    }

    /** {@code LevelEntityGetter.get(test, consumer)}: 1.19.3 passes a consumer that can stop the walk; the 1.19.2 override takes a plain one (never stops). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Consumer consumer(AbortableIterationConsumer consumer) {
        return value -> consumer.accept(value);
    }

    /** A 1.19.2 caller's plain consumer as the 1.21.1 stoppable one: it always goes on. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static AbortableIterationConsumer abortable(Consumer consumer) {
        return value -> {
            consumer.accept(value);
            return AbortableIterationConsumer.Continuation.CONTINUE;
        };
    }

    /** {@code LevelLightEngine.runUpdates(max, skylight, edges)} of 1.19.2 as 1.20's {@code runLightUpdates()}: everything, both kinds of light. */
    public static int allUpdates(Object listener) {
        return Integer.MAX_VALUE;
    }

    public static boolean yes(Object listener) {
        return true;
    }

    /** {@code LightChunkGetter.getChunkForLighting}: 1.19.2 answered a BlockGetter (a chunk, or a mod's empty getter); 1.20 asks for a light chunk. */
    public static LightChunk lightChunk(BlockGetter getter) {
        return getter instanceof LightChunk chunk ? chunk : null;
    }
}
