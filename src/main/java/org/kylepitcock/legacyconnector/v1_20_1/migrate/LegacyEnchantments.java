package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Enchantments of translated 1.20.1 mods. They are objects registered in a registry of their own ({@code legacyconnector:legacy_enchantment}); a generated data
 * pack contributor writes the 1.21.1 data-driven entry for each (description, costs, supported items, exclusive set, weight) and puts it in the vanilla
 * enchanting table tag, so the game knows the enchantment under the mod's id. See {@link LegacyEnchantment}.
 */
public final class LegacyEnchantments {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Enchantments1201");
    public static final ResourceKey<Registry<LegacyEnchantment>> KEY = ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_enchantment"));
    public static final Registry<LegacyEnchantment> REGISTRY = new RegistryBuilder<>(KEY).sync(false).create();

    private static boolean traced;

    private LegacyEnchantments() {}

    /** Mod bus listener of the runtime. */
    public static void onNewRegistry(NewRegistryEvent event) {
        event.register(REGISTRY);
    }

    private static volatile java.lang.reflect.Constructor<net.neoforged.neoforge.registries.RegisterEvent> registerEventConstructor;

    /** Legacy listeners that added enchantments in the registration under the layer's key: the repeat under the vanilla key passes them by. */
    private static final java.util.Set<Object> REGISTERED_FIRST = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    /** The registry's size before a legacy listener has the registration under the layer's key, else -1. */
    public static int sizeIfFirst(net.neoforged.neoforge.registries.RegisterEvent event) {
        // either key: the two posts of this registry reach a listener in priority phases, so the vanilla-key one can come first (a NORMAL listener gets it
        // before the layer-key event's NORMAL phase); whichever a listener registers in first is its registration, the other its repeat
        return event.getRegistry() == REGISTRY ? REGISTRY.size() : -1;
    }

    /** After a legacy listener had the registration under the layer's key: one that added entries does not get the repeat. */
    public static void afterFirst(Object listener, net.neoforged.neoforge.registries.RegisterEvent event, int sizeBefore) {
        if (sizeBefore >= 0 && event.getRegistry() == REGISTRY && REGISTRY.size() > sizeBefore) REGISTERED_FIRST.add(listener);
    }

    /**
     * Whether a legacy listener sits out the repeated registration: it registered in the first one (a listener that resolves either key to the same Forge
     * registry, such as a library re-posting Forge's registry event, would register every entry twice: "Adding duplicate key").
     */
    public static boolean skipRepeat(Object listener, net.neoforged.neoforge.registries.RegisterEvent event) {
        return event.getRegistry() == REGISTRY && REGISTERED_FIRST.contains(listener);
    }

    /**
     * Mod bus listener of the runtime, for the registration of this registry: Forge 1.20.1 fired it under {@code Registries.ENCHANTMENT}, so a mod (or a
     * library such as a registration helper) that compares the event's key with that one registers nothing in the event NeoForge fires under the layer's
     * key. The legacy mods' buses get the same registration once more under the vanilla key; what they register lands in this registry
     * ({@code RegisterEvent.register} writes into the event's registry). A listener that compared with the layer's key registered in the first event.
     */
    public static void onRegister(net.neoforged.neoforge.registries.RegisterEvent event, java.util.Collection<String> legacyModIds) {
        if (!KEY.equals(event.getRegistryKey())) return;
        net.neoforged.neoforge.registries.RegisterEvent underVanillaKey = vanillaKeyEvent();
        if (underVanillaKey == null) return;
        for (String id : legacyModIds) {
            net.neoforged.fml.ModList.get().getModContainerById(id).ifPresent(c -> {
                if (c.getEventBus() == null) return;
                try {
                    c.getEventBus().post(underVanillaKey);
                } catch (RuntimeException ex) {
                    LOG.warn("{} failed while registering enchantments: {}", id, ex.toString());
                }
            });
        }
    }

    static net.neoforged.neoforge.registries.RegisterEvent vanillaKeyEvent() {
        try {
            java.lang.reflect.Constructor<net.neoforged.neoforge.registries.RegisterEvent> c = registerEventConstructor;
            if (c == null) {
                c = net.neoforged.neoforge.registries.RegisterEvent.class.getDeclaredConstructor(ResourceKey.class, Registry.class);
                c.setAccessible(true);
                registerEventConstructor = c;
            }
            return c.newInstance(net.minecraft.core.registries.Registries.ENCHANTMENT, REGISTRY);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("Could not repeat the enchantment registration under the vanilla key; enchantments registered under it are missing", e);
            return null;
        }
    }

    public static ResourceLocation idOf(LegacyEnchantment e) {
        return REGISTRY.getKey(e);
    }

    // ------------------------------------------------------------------ the generated data pack entries

    /** {@code GeneratedPack.Contributor}: one enchantment file per registered legacy enchantment, plus the enchanting table tags. */
    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA || REGISTRY.size() == 0) return;
        List<LegacyEnchantment> all = new ArrayList<>();
        for (LegacyEnchantment e : REGISTRY) all.add(e);
        JsonArray inTable = new JsonArray();
        JsonArray tradeable = new JsonArray();
        JsonArray treasure = new JsonArray();
        JsonArray curse = new JsonArray();
        JsonArray nonTreasure = new JsonArray();
        JsonArray discoverable = new JsonArray();
        for (LegacyEnchantment e : all) {
            ResourceLocation id = REGISTRY.getKey(e);
            try {
                JsonObject json = definition(e, id, all, out);
                byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
                out.put("data/" + id.getNamespace() + "/enchantment/" + id.getPath() + ".json", () -> bytes);
                String s = id.toString();
                if (e.isDiscoverable() && !e.isTreasureOnly()) inTable.add(s);
                if (e.isTradeable()) tradeable.add(s);
                if (e.isTreasureOnly()) treasure.add(s);
                else nonTreasure.add(s);
                if (e.isCurse()) curse.add(s);
                if (e.isDiscoverable()) discoverable.add(s);
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("enchantment {} could not be converted to a data pack entry: {}", id, ex.toString());
                if (!traced) { traced = true; LOG.warn("first failure", ex); }
            }
        }
        tag(out, "in_enchanting_table", inTable);
        tag(out, "tradeable", tradeable);
        tag(out, "treasure", treasure);
        tag(out, "non_treasure", nonTreasure);
        tag(out, "curse", curse);
        tag(out, "on_random_loot", discoverable);
    }

    private static void tag(Map<String, Supplier<byte[]>> out, String name, JsonArray values) {
        if (values.isEmpty()) return;
        JsonObject tag = new JsonObject();
        tag.addProperty("replace", false);
        tag.add("values", values);
        byte[] bytes = tag.toString().getBytes(StandardCharsets.UTF_8);
        out.put("data/minecraft/tags/enchantment/" + name + ".json", () -> bytes);
    }

    /**
     * The item tag holding an enchantment's supported items. The enchantment names the tag instead of listing the items: an enchantment that takes any
     * item listed every item of the pack inline (5.5 MB of NBT in a large pack), and the client refuses a synced registry entry over 2 MiB, so joining
     * failed. Tags are synced as numeric ids in their own packet, as vanilla's enchantments use theirs ({@code #minecraft:enchantable/...}).
     */
    static ResourceLocation supportedItemsTag(ResourceLocation id) {
        return ResourceLocation.fromNamespaceAndPath("legacyconnector", "enchantable/" + id.getNamespace() + "/" + id.getPath());
    }

    private static JsonObject definition(LegacyEnchantment e, ResourceLocation id, List<LegacyEnchantment> all, Map<String, Supplier<byte[]>> out) {
        JsonObject json = new JsonObject();
        JsonObject description = new JsonObject();
        description.addProperty("translate", "enchantment." + id.getNamespace() + "." + id.getPath().replace('/', '.'));
        json.add("description", description);
        JsonArray items = new JsonArray();
        for (Item item : BuiltInRegistries.ITEM) {
            boolean ok;
            try {
                ok = e.canEnchant(new ItemStack(item));
            } catch (RuntimeException | LinkageError ex) {
                ok = false;
            }
            if (ok) items.add(BuiltInRegistries.ITEM.getKey(item).toString());
        }
        ResourceLocation tag = supportedItemsTag(id);
        JsonObject tagFile = new JsonObject();
        tagFile.addProperty("replace", false);
        tagFile.add("values", items);
        byte[] tagBytes = tagFile.toString().getBytes(StandardCharsets.UTF_8);
        out.put("data/" + tag.getNamespace() + "/tags/item/" + tag.getPath() + ".json", () -> tagBytes);
        json.addProperty("supported_items", "#" + tag);
        LegacyEnchantment.Rarity rarity = e.getRarity();
        json.addProperty("weight", rarity.getWeight());
        int max = maxLevel(e.getMaxLevel());
        json.addProperty("max_level", max);
        json.add("min_cost", cost(e.getMinCost(1), max > 1 ? e.getMinCost(2) - e.getMinCost(1) : 0));
        json.add("max_cost", cost(e.getMaxCost(1), max > 1 ? e.getMaxCost(2) - e.getMaxCost(1) : 0));
        json.addProperty("anvil_cost", switch (rarity) {
            case COMMON -> 1;
            case UNCOMMON -> 2;
            case RARE -> 4;
            case VERY_RARE -> 8;
        });
        json.add("slots", slots(e.mcc$slots()));
        JsonArray exclusive = new JsonArray();
        for (LegacyEnchantment other : all) {
            if (other != e && !(e.mcc$checkCompatibility(other) && other.mcc$checkCompatibility(e))) exclusive.add(REGISTRY.getKey(other).toString());
        }
        if (!exclusive.isEmpty()) json.add("exclusive_set", exclusive);
        json.add("effects", new JsonObject());
        return json;
    }

    /**
     * The data file's {@code max_level}: 1.21.1 refuses a value outside 1 to 255 and drops the whole registry load with it (1.20.1 took any int; some mods
     * answer {@code Short.MAX_VALUE} for "no limit"). Item enchantment levels are capped at 255 in 1.21.1 anyway.
     */
    static int maxLevel(int legacy) {
        return Math.min(255, Math.max(1, legacy));
    }

    private static JsonObject cost(int base, int perLevel) {
        JsonObject c = new JsonObject();
        c.addProperty("base", Math.max(1, base));
        c.addProperty("per_level_above_first", Math.max(0, perLevel));
        return c;
    }

    private static JsonArray slots(EquipmentSlot[] slots) {
        JsonArray out = new JsonArray();
        List<EquipmentSlot> list = List.of(slots);
        if (list.containsAll(List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET))) {
            out.add("any");
            return out;
        }
        for (EquipmentSlot s : slots) {
            out.add(switch (s) {
                case MAINHAND -> "mainhand";
                case OFFHAND -> "offhand";
                case HEAD -> "head";
                case CHEST -> "chest";
                case LEGS -> "legs";
                case FEET -> "feet";
                default -> "any";
            });
        }
        if (out.isEmpty()) out.add("mainhand");
        return out;
    }

    // ------------------------------------------------------------------ conversions used by the migrated code

    /** The entry of the enchantment registry (vanilla or another mod's) with that id as the legacy type, or null; reads the registries of the running reload or server. */
    public static LegacyEnchantment lookupLegacy(ResourceLocation id) {
        try {
            net.minecraft.core.HolderLookup.Provider p = MigrateContext.provider();
            return p.lookup(net.minecraft.core.registries.Registries.ENCHANTMENT)
                    .flatMap(l -> l.get(ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, id)))
                    .map(LegacyEnchantments::legacy).orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * A vanilla enchantment value as the legacy type (a legacy coremod hook called from vanilla code: the loader's vanilla-typed overload of the hook
     * converts with this). The registry of the running reload or server gives its holder; before one exists the value stands alone.
     */
    public static LegacyEnchantment legacyOf(net.minecraft.world.item.enchantment.Enchantment enchantment) {
        if (enchantment == null) return null;
        net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder = MigrateContext.registries()
                .registry(net.minecraft.core.registries.Registries.ENCHANTMENT).map(r -> r.wrapAsHolder(enchantment))
                .orElseGet(() -> net.minecraft.core.Holder.direct(enchantment));
        return legacy(holder);
    }

    /** The vanilla value of a legacy enchantment (the way back for a hook's result), or null when it has none. */
    public static net.minecraft.world.item.enchantment.Enchantment vanillaOf(LegacyEnchantment enchantment) {
        if (enchantment == null) return null;
        net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder = HolderCompat.holder(enchantment);
        return holder == null ? null : holder.value();
    }

    /** A vanilla entry as the legacy type. */
    public static LegacyEnchantment legacy(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder) {
        return holder.unwrapKey().map(k -> {
            LegacyEnchantment mine = REGISTRY.get(k.location());
            return mine != null ? mine : LegacyEnchantment.of(holder);
        }).orElseGet(() -> LegacyEnchantment.of(holder));
    }
}
