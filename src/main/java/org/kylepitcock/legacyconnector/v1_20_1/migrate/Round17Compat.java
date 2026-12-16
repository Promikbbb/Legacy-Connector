package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.ResultConsumer;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import net.minecraft.advancements.critereon.EnchantmentPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.advancements.critereon.NbtPredicate;
import net.minecraft.commands.CommandSigningContext;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.util.TaskChainer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * 1.20.1 members that 1.21.1 removed or reshaped, found by gap reports of 1.20.1 mods: JSON readers of the
 * advancement predicates, the full {@code CommandSourceStack} constructor, function execution with a result, the tooltip hide flags, the beacon's
 * effect table and {@code Codec.unit(Supplier)}. Each keeps the 1.20.1 meaning on the 1.21.1 types.
 */
public final class Round17Compat {
    private Round17Compat() {}

    /** {@code Codec.unit(Supplier)}: a codec of no data that decodes to the supplied value. */
    public static <A> Codec<A> codecUnit(Supplier<A> value) {
        return com.mojang.serialization.MapCodec.unit(value).codec();
    }

    /** {@code EnchantmentPredicate.fromJsonArray(json)}: each {"enchantment": id, "levels": bounds}; null or JSON null is no predicate. */
    public static EnchantmentPredicate[] enchantmentPredicatesFromJson(JsonElement json) {
        if (json == null || json.isJsonNull()) return new EnchantmentPredicate[0];
        JsonArray array = GsonHelper.convertToJsonArray(json, "enchantments");
        List<EnchantmentPredicate> out = new ArrayList<>();
        for (JsonElement e : array) {
            JsonObject o = GsonHelper.convertToJsonObject(e, "enchantment");
            MinMaxBounds.Ints levels = o.has("levels")
                    ? MinMaxBounds.Ints.CODEC.parse(JsonOps.INSTANCE, o.get("levels")).result().orElse(MinMaxBounds.Ints.ANY)
                    : MinMaxBounds.Ints.ANY;
            if (o.has("enchantment")) {
                LegacyEnchantment enchantment = LegacyEnchantment.ofId(ResourceLocation.parse(GsonHelper.getAsString(o, "enchantment")));
                if (enchantment != null) out.add(RoundCompat.newEnchantmentPredicate(enchantment, levels));
            } else {
                out.add(new EnchantmentPredicate(java.util.Optional.empty(), levels));
            }
        }
        return out.toArray(new EnchantmentPredicate[0]);
    }

    /** {@code NbtPredicate.fromJson(json)}: the SNBT string of the element; null or JSON null matches every tag. */
    public static NbtPredicate nbtPredicateFromJson(JsonElement json) {
        if (json == null || json.isJsonNull()) return PredicateCompat.nbtAny();
        try {
            return new NbtPredicate(TagParser.parseTag(GsonHelper.convertToString(json, "nbt")));
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new com.google.gson.JsonSyntaxException("Invalid nbt tag: " + e.getMessage());
        }
    }

    /**
     * The 1.20.1 full constructor {@code new CommandSourceStack(source, position, rotation, level, permission, textName, displayName, server, entity,
     * silent, consumer, anchor, signingContext, chatMessageChainer, returnValueConsumer)}: the public constructor and the matching {@code with*}.
     */
    public static CommandSourceStack newCommandSourceStack(CommandSource source, Vec3 position, Vec2 rotation, ServerLevel level, int permission, String textName,
            Component displayName, MinecraftServer server, Entity entity, boolean silent, ResultConsumer<CommandSourceStack> consumer,
            EntityAnchorArgument.Anchor anchor, CommandSigningContext signingContext, TaskChainer chatMessageChainer, IntConsumer returnValueConsumer) {
        CommandSourceStack stack = new CommandSourceStack(source, position, rotation, level, permission, textName, displayName, server, entity);
        if (silent) stack = stack.withSuppressedOutput();
        if (anchor != null) stack = stack.withAnchor(anchor);
        if (signingContext != null && chatMessageChainer != null) stack = stack.withSigningContext(signingContext, chatMessageChainer);
        if (consumer != null || returnValueConsumer != null) {
            stack = stack.withCallback((success, result) -> {
                if (consumer != null) consumer.onCommandComplete(null, success, result);
                if (returnValueConsumer != null) returnValueConsumer.accept(result);
            });
        }
        return stack;
    }

    /**
     * {@code Item.getEnchantmentLevel(stack, enchantment)} (the Forge item hook, called as {@code super} from an override): Forge's default, the level
     * the stack's own enchantments hold. The gameplay level ({@code stack.getEnchantmentLevel}) asks the item's hook, which a mod overriding this
     * method answers through its bridge (mc-bridges), so this must not ask it again (an override calling super looped).
     */
    public static int itemEnchantmentLevel(Item item, ItemStack stack, LegacyEnchantment enchantment) {
        Holder<net.minecraft.world.item.enchantment.Enchantment> holder = HolderCompat.holderOrNullOf(enchantment);
        return holder == null ? 0 : net.minecraft.world.item.enchantment.EnchantmentHelper.getTagEnchantmentLevel(holder, stack);
    }

    /** {@code Item.getAllEnchantments(stack)} (the Forge item hook, called as {@code super}): Forge's default, the stack's own enchantments. */
    public static java.util.Map<LegacyEnchantment, Integer> itemAllEnchantments(Item item, ItemStack stack) {
        java.util.Map<LegacyEnchantment, Integer> out = new java.util.LinkedHashMap<>();
        for (var e : stack.getTagEnchantments().entrySet()) out.put(LegacyEnchantments.legacy(e.getKey()), e.getIntValue());
        return out;
    }

    /**
     * {@code getAllEnchantments(stack)} called through a mod interface that extends Forge's {@code IForgeItem} (1.20.1 resolved it to IForgeItem's
     * default; NeoForge's {@code IItemExtension} has no such method, so the call failed with NoSuchMethodError): the receiver's own 1.20.1-signature
     * method when its class has one (the mod's override), otherwise Forge's default.
     */
    @SuppressWarnings("unchecked")
    public static java.util.Map<LegacyEnchantment, Integer> extensionAllEnchantments(Object receiver, ItemStack stack) {
        java.lang.reflect.Method own = receiver == null ? null : ALL_ENCHANTMENTS.get(receiver.getClass());
        if (own != null) {
            try {
                return (java.util.Map<LegacyEnchantment, Integer>) own.invoke(receiver, stack);
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw sneaky(e.getCause());
            } catch (IllegalAccessException e) {
                // not reachable: fall back to Forge's default below
            }
        }
        return itemAllEnchantments(receiver instanceof Item i ? i : null, stack);
    }

    /** {@code getEnchantmentLevel(stack, enchantment)} through a mod interface: as {@link #extensionAllEnchantments}. */
    public static int extensionEnchantmentLevel(Object receiver, ItemStack stack, LegacyEnchantment enchantment) {
        java.lang.reflect.Method own = receiver == null ? null : ENCHANTMENT_LEVEL.get(receiver.getClass());
        if (own != null) {
            try {
                return (Integer) own.invoke(receiver, stack, enchantment);
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw sneaky(e.getCause());
            } catch (IllegalAccessException e) {
                // fall back below
            }
        }
        return itemEnchantmentLevel(receiver instanceof Item i ? i : null, stack, enchantment);
    }

    private static final ClassValue<java.lang.reflect.Method> ALL_ENCHANTMENTS = ownMethod("getAllEnchantments", java.util.Map.class, ItemStack.class);
    private static final ClassValue<java.lang.reflect.Method> ENCHANTMENT_LEVEL = ownMethod("getEnchantmentLevel", int.class, ItemStack.class, LegacyEnchantment.class);

    /** The public method {@code name(params)} returning {@code ret} that a class has (a mod's 1.20.1-signature override), or null. */
    static ClassValue<java.lang.reflect.Method> ownMethod(String name, Class<?> ret, Class<?>... params) {
        return new ClassValue<>() {
            @Override
            protected java.lang.reflect.Method computeValue(Class<?> type) {
                try {
                    java.lang.reflect.Method m = type.getMethod(name, params);
                    if (m.getReturnType() != ret) return null;
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException | RuntimeException e) {
                    return null;
                }
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException sneaky(Throwable t) throws T {
        throw (T) t;
    }

    /** The result of a mod's {@code getAllEnchantments(stack)} override as NeoForge's hook returns it (bridge result adapter). */
    public static net.minecraft.world.item.enchantment.ItemEnchantments itemEnchantmentsOf(java.util.Map<LegacyEnchantment, Integer> map) {
        if (map == null || map.isEmpty()) return net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY;
        var out = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        map.forEach((e, level) -> {
            Holder<net.minecraft.world.item.enchantment.Enchantment> h = HolderCompat.holderOrNullOf(e);
            if (h != null && level != null && level > 0) out.set(h, level);
        });
        return out.toImmutable();
    }

    /** {@code ItemStack.appendEnchantmentNames(lines, enchantmentTags)}: the name and level of each {id, lvl} entry. */
    public static void appendEnchantmentNames(List<Component> lines, ListTag tags) {
        for (int i = 0; i < tags.size(); i++) {
            CompoundTag t = tags.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(t.getString("id"));
            if (id == null) continue;
            LegacyEnchantment enchantment = LegacyEnchantment.ofId(id);
            if (enchantment == null) continue;
            Holder<net.minecraft.world.item.enchantment.Enchantment> holder = HolderCompat.holder(enchantment);
            if (holder != null) lines.add(net.minecraft.world.item.enchantment.Enchantment.getFullname(holder, t.getInt("lvl")));
        }
    }

    /**
     * {@code ItemStack.getHideFlags()}: the 1.20.1 HideFlags word, from the components that hold its parts now (a part hidden in the tooltip sets its
     * {@link LegacyTooltipPart} bit).
     */
    public static int hideFlags(ItemStack stack) {
        int flags = 0;
        var enchantments = stack.get(DataComponents.ENCHANTMENTS);
        if (enchantments != null && !enchantments.equals(enchantments.withTooltip(true))) flags |= LegacyTooltipPart.ENCHANTMENTS.getMask();
        var modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (modifiers != null && !modifiers.showInTooltip()) flags |= LegacyTooltipPart.MODIFIERS.getMask();
        var unbreakable = stack.get(DataComponents.UNBREAKABLE);
        if (unbreakable != null && !unbreakable.showInTooltip()) flags |= LegacyTooltipPart.UNBREAKABLE.getMask();
        var canBreak = stack.get(DataComponents.CAN_BREAK);
        if (canBreak != null && !canBreak.showInTooltip()) flags |= LegacyTooltipPart.CAN_DESTROY.getMask();
        var canPlace = stack.get(DataComponents.CAN_PLACE_ON);
        if (canPlace != null && !canPlace.showInTooltip()) flags |= LegacyTooltipPart.CAN_PLACE_ON.getMask();
        if (stack.has(DataComponents.HIDE_ADDITIONAL_TOOLTIP)) flags |= LegacyTooltipPart.ADDITIONAL.getMask();
        var dyed = stack.get(DataComponents.DYED_COLOR);
        if (dyed != null && !dyed.showInTooltip()) flags |= LegacyTooltipPart.DYE.getMask();
        var trim = stack.get(DataComponents.TRIM);
        if (trim != null && !trim.equals(trim.withTooltip(true))) flags |= LegacyTooltipPart.UPGRADES.getMask();
        return flags;
    }

    /** {@code ItemStack.shouldShowInTooltip(flags, part)}: the part's bit is clear. */
    public static boolean shouldShowInTooltip(int flags, LegacyTooltipPart part) {
        return (flags & part.getMask()) == 0;
    }

    /** {@code BeaconBlockEntity.BEACON_EFFECTS} as the 1.20.1 array of effect arrays (one per pyramid tier). */
    public static MobEffect[][] beaconEffects(List<List<Holder<MobEffect>>> tiers) {
        MobEffect[][] out = new MobEffect[tiers.size()][];
        for (int i = 0; i < tiers.size(); i++) {
            List<Holder<MobEffect>> tier = tiers.get(i);
            out[i] = new MobEffect[tier.size()];
            for (int j = 0; j < tier.size(); j++) out[i][j] = tier.get(j).value();
        }
        return out;
    }

    /** Whether an SNBT value is a compound (the shape the predicate readers expect). */
    static boolean isCompound(Tag tag) {
        return tag instanceof CompoundTag;
    }
}
