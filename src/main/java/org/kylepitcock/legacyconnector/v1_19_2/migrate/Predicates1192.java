package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import com.google.common.collect.MapMaker;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.advancements.critereon.BlockPredicate;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.ItemUsedOnLocationTrigger;
import net.minecraft.advancements.critereon.LocationPredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.predicates.LocationCheck;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * 1.19.2 advancement predicates were plain objects with public, mutable fields: a mod could read the location of an item-used-on-block trigger
 * ({@code TriggerInstance.location}), its block predicate ({@code LocationPredicate.block}) and the predicate's block set ({@code BlockPredicate.blocks}),
 * and add blocks to it or set a new set (a mod adds its own waxed blocks to the vanilla "wax on"/"wax off" advancements this way). In 1.21.1 they are records
 * whose location is a list of loot conditions and whose block set is an immutable {@code HolderSet}.
 * <p>
 * The stage C rows ({@code forward/1.19.2/mc-calls.tsv}, {@code $get$}/{@code $set$}) read and write through here. The block set a mod reads is a live,
 * writable set kept for that predicate object; {@code BlockPredicateLegacyBlocksMixin} matches against it, so blocks the mod adds (or a set it puts in
 * place) count, as they did in 1.19.2.
 */
public final class Predicates1192 {
    /** Identity keys (records compare by value: two equal predicates of different advancements stay apart); weak, so reloaded advancements go. */
    private static final Map<BlockPredicate, Set<Block>> LIVE = new MapMaker().weakKeys().concurrencyLevel(1).makeMap();
    /** A set put in place as {@code null}: 1.19.2's "no block filter". */
    private static final Set<Block> ANY = Collections.unmodifiableSet(new HashSet<>());

    private Predicates1192() {}

    /** {@code TriggerInstance.location}: the location predicate of the trigger's location check (null when it has none, a 1.19.2 {@code ANY}). */
    public static LocationPredicate location(ItemUsedOnLocationTrigger.TriggerInstance instance) {
        if (instance == null) return null;
        return instance.location().map(Predicates1192::locationOf).orElse(null);
    }

    static LocationPredicate locationOf(ContextAwarePredicate predicate) {
        for (LootItemCondition condition : predicate.conditions) {
            if (condition instanceof LocationCheck check && check.predicate().isPresent()) return check.predicate().get();
        }
        return null;
    }

    /** {@code LocationPredicate.block}. */
    public static BlockPredicate block(LocationPredicate location) {
        return location == null ? null : location.block().orElse(null);
    }

    /** {@code BlockPredicate.blocks}: the live set of this predicate (writes count when it matches), null without a block filter. */
    public static Set<Block> blocks(BlockPredicate predicate) {
        Set<Block> live = LIVE.get(predicate);
        if (live == null) {
            if (predicate.blocks().isEmpty()) return null;
            Set<Block> made = Collections.synchronizedSet(new LinkedHashSet<>());
            for (Holder<Block> holder : predicate.blocks().get()) made.add(holder.value());
            Set<Block> raced = LIVE.putIfAbsent(predicate, made);
            live = raced != null ? raced : made;
        }
        return live == ANY ? null : live;
    }

    /** {@code BlockPredicate.blocks = set}: the set the predicate matches from now on (null: any block). */
    public static void setBlocks(BlockPredicate predicate, Set<Block> blocks) {
        LIVE.put(predicate, blocks == null ? ANY : blocks);
    }

    /** {@code BlockPredicateLegacyBlocksMixin}: the predicate's block set, or the one a legacy mod changed or put in place. */
    public static Optional<HolderSet<Block>> blocksFor(BlockPredicate predicate, Optional<HolderSet<Block>> original) {
        if (LIVE.isEmpty()) return original;
        Set<Block> live = LIVE.get(predicate);
        if (live == null) return original;
        if (live == ANY) return Optional.empty();
        List<Block> copy;
        synchronized (live) {
            copy = List.copyOf(live);
        }
        return Optional.of(HolderSet.direct(Block::builtInRegistryHolder, copy));
    }
}
