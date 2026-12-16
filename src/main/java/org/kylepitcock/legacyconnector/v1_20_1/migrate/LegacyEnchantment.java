package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * Stands in for the 1.20.1 {@code Enchantment} class in translated mods. In 1.21.1 an enchantment is a final record read from a data pack, so a mod's
 * subclass (cost methods, compatibility, category) cannot link. The subclass extends this class instead; {@link LegacyEnchantments} registers it in a registry of
 * its own and writes the data pack entry (costs, supported items, exclusive set) from its methods, so the enchantment exists in the game under the mod's id and
 * the mod's code finds its level on stacks through {@link #holder()}. Hooks that vanilla 1.21.1 runs through effect components ({@code doPostAttack}...) are not
 * run. For the vanilla enchantments this is a thin wrapper around the data-driven entry ({@link #of(Holder)}).
 */
public class LegacyEnchantment {
    /** 1.20.1's rarity (a weight in the enchanting table). */
    public enum Rarity {
        COMMON(10),
        UNCOMMON(5),
        RARE(2),
        VERY_RARE(1);

        private final int weight;

        Rarity(int weight) {
            this.weight = weight;
        }

        public int getWeight() {
            return weight;
        }
    }

    /**
     * Public and not final: legacy access transformers widen vanilla's {@code Enchantment.rarity} ({@code public-f}), and mods read and write it
     * (Apotheosis sets each enchantment's rarity from its config); the weight in the generated enchantment data is read from it.
     */
    public Rarity rarity;
    public LegacyEnchantmentCategory category;
    /** Public and not final: mods write it (TC widens the fire/blast protection slots through an access transformer). */
    public EquipmentSlot[] slots;
    protected String descriptionId; // protected as in vanilla 1.20.1: subclasses set it (Mending overrides)
    private Holder<Enchantment> vanilla;

    protected LegacyEnchantment(Rarity rarity, LegacyEnchantmentCategory category, EquipmentSlot[] slots) {
        this.rarity = rarity;
        this.category = category;
        this.slots = slots;
    }

    /** Wrapper of an entry of the data-driven registry. */
    public static LegacyEnchantment of(Holder<Enchantment> holder) {
        LegacyEnchantment e = new LegacyEnchantment(Rarity.COMMON, categoryOf(holder.unwrapKey().map(ResourceKey::location).orElse(null)), new EquipmentSlot[0]) {
            @Override
            public int getMaxLevel() {
                return holder.value().getMaxLevel();
            }

            @Override
            public boolean canEnchant(ItemStack stack) {
                return stack.is(holder.value().definition().supportedItems());
            }

            @Override
            public boolean isCurse() {
                return holder.is(net.minecraft.tags.EnchantmentTags.CURSE);
            }

            @Override
            public int getMinCost(int level) {
                return holder.value().getMinCost(level);
            }

            @Override
            public int getMaxCost(int level) {
                return holder.value().getMaxCost(level);
            }

            @Override
            public boolean isTreasureOnly() {
                return holder.is(net.minecraft.tags.EnchantmentTags.TREASURE);
            }

            @Override
            public String getDescriptionId() {
                return Util.makeDescriptionId("enchantment", holder.unwrapKey().map(ResourceKey::location).orElse(null));
            }

            @Override
            public boolean equals(Object o) {
                return o instanceof LegacyEnchantment other && holder.equals(other.vanilla);
            }

            @Override
            public int hashCode() {
                return holder.hashCode();
            }
        };
        e.vanilla = holder;
        return e;
    }

    /**
     * The category a vanilla enchantment had in 1.20.1 (mods read {@code enchantment.category}: it was never null). An enchantment 1.20.1 did not have
     * (the mace's, a data pack's) gets {@code BREAKABLE}; what it applies to is still its own supported items ({@code canEnchant}).
     */
    static LegacyEnchantmentCategory categoryOf(ResourceLocation id) {
        if (id == null || !id.getNamespace().equals("minecraft")) return LegacyEnchantmentCategory.BREAKABLE;
        return switch (id.getPath()) {
            case "protection", "fire_protection", "blast_protection", "projectile_protection" -> LegacyEnchantmentCategory.ARMOR;
            case "feather_falling", "depth_strider", "frost_walker", "soul_speed" -> LegacyEnchantmentCategory.ARMOR_FEET;
            case "swift_sneak" -> LegacyEnchantmentCategory.ARMOR_LEGS;
            case "thorns" -> LegacyEnchantmentCategory.ARMOR_CHEST;
            case "respiration", "aqua_affinity" -> LegacyEnchantmentCategory.ARMOR_HEAD;
            case "binding_curse" -> LegacyEnchantmentCategory.WEARABLE;
            case "vanishing_curse" -> LegacyEnchantmentCategory.VANISHABLE;
            case "sharpness", "smite", "bane_of_arthropods", "knockback", "fire_aspect", "looting", "sweeping_edge", "sweeping" -> LegacyEnchantmentCategory.WEAPON;
            case "efficiency", "silk_touch", "fortune" -> LegacyEnchantmentCategory.DIGGER;
            case "power", "punch", "flame", "infinity" -> LegacyEnchantmentCategory.BOW;
            case "luck_of_the_sea", "lure" -> LegacyEnchantmentCategory.FISHING_ROD;
            case "loyalty", "impaling", "riptide", "channeling" -> LegacyEnchantmentCategory.TRIDENT;
            case "multishot", "quick_charge", "piercing" -> LegacyEnchantmentCategory.CROSSBOW;
            default -> LegacyEnchantmentCategory.BREAKABLE;   // unbreaking, mending (1.20.1: BREAKABLE), and the 1.21 additions
        };
    }

    /**
     * {@code Enchantment.byId(int)}: the enchantment with that numeric registry id, or null. APPROXIMATION: the numbering is that of the legacy enchantment
     * registry of this layer (mod enchantments in registration order), not 1.20.1's vanilla numbering (vanilla enchantments are data now).
     */
    public static LegacyEnchantment byId(int id) {
        return LegacyEnchantments.REGISTRY.byId(id);
    }

    /** A stand-in for a vanilla enchantment that is known by id only (no registry yet): equal to every other stand-in of the id. */
    public static LegacyEnchantment ofId(ResourceLocation id) {
        return new LegacyEnchantment(Rarity.COMMON, categoryOf(id), new EquipmentSlot[0]) {
            @Override
            public ResourceLocation wrappedId() {
                return id;
            }

            @Override
            public String getDescriptionId() {
                return Util.makeDescriptionId("enchantment", id);
            }

            @Override
            public boolean equals(Object o) {
                return o instanceof LegacyEnchantment other && id.equals(other.wrappedId());
            }

            @Override
            public int hashCode() {
                return id.hashCode();
            }
        };
    }

    // ------------------------------------------------------------------ the 1.20.1 surface

    public Rarity getRarity() {
        return rarity;
    }

    public EquipmentSlot[] mcc$slots() {
        return slots;
    }

    public Map<EquipmentSlot, ItemStack> getSlotItems(LivingEntity entity) {
        Map<EquipmentSlot, ItemStack> map = new java.util.EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : slots) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!stack.isEmpty()) map.put(slot, stack);
        }
        return map;
    }

    public int getMinLevel() {
        return 1;
    }

    public int getMaxLevel() {
        return 1;
    }

    public int getMinCost(int level) {
        return 1 + level * 10;
    }

    public int getMaxCost(int level) {
        return getMinCost(level) + 5;
    }

    public int getDamageProtection(int level, DamageSource source) {
        return 0;
    }

    public float getDamageBonus(int level, LegacyMobType type) {
        return 0.0F;
    }

    /** Forge 1.20.1's stack-aware form; the default asks the two-argument method (an enchantment overrides either). */
    public float getDamageBonus(int level, LegacyMobType type, net.minecraft.world.item.ItemStack stack) {
        return getDamageBonus(level, type);
    }

    public final boolean isCompatibleWith(LegacyEnchantment other) {
        return checkCompatibility(other) && other.checkCompatibility(this);
    }

    protected boolean checkCompatibility(LegacyEnchantment other) {
        return this != other;
    }

    /** Calls the mod's (protected) compatibility check for the pack generator. */
    boolean mcc$checkCompatibility(LegacyEnchantment other) {
        return checkCompatibility(other);
    }

    protected String getOrCreateDescriptionId() {
        if (descriptionId == null) descriptionId = Util.makeDescriptionId("enchantment", LegacyEnchantments.idOf(this));
        return descriptionId;
    }

    public String getDescriptionId() {
        return getOrCreateDescriptionId();
    }

    public Component getFullname(int level) {
        MutableComponent name = Component.translatable(getDescriptionId());
        name.withStyle(isCurse() ? ChatFormatting.RED : ChatFormatting.GRAY);
        if (level != 1 || getMaxLevel() != 1) name.append(CommonComponents.SPACE).append(Component.translatable("enchantment.level." + level));
        return name;
    }

    public boolean canEnchant(ItemStack stack) {
        return category != null && category.canEnchant(stack.getItem());
    }

    /** Forge's {@code Enchantment.canApplyAtEnchantingTable(stack)}: asks the item, whose default is the primary-item test. */
    public boolean canApplyAtEnchantingTable(ItemStack stack) {
        return stack.getItem().isPrimaryItemFor(stack, holder());
    }

    public void doPostAttack(LivingEntity attacker, Entity target, int level) {
    }

    public void doPostHurt(LivingEntity victim, Entity attacker, int level) {
    }

    public boolean isTreasureOnly() {
        return false;
    }

    public boolean isCurse() {
        return false;
    }

    public boolean isTradeable() {
        return true;
    }

    public boolean isDiscoverable() {
        return true;
    }

    public boolean isAllowedOnBooks() {
        return true;
    }

    // ------------------------------------------------------------------ bridge to 1.21.1

    /** The id of the data-driven entry this wraps (a vanilla or native enchantment), or null for an enchantment a mod registered itself. */
    public ResourceLocation wrappedId() {
        return vanilla == null ? null : vanilla.unwrapKey().map(ResourceKey::location).orElse(null);
    }

    /** The holder of this enchantment in the running game's data-driven registry. */
    public Holder<Enchantment> holder() {
        if (vanilla != null) return vanilla;
        // a stand-in known by id only (a vanilla enchantment named before any registry existed) answers through that id
        ResourceLocation wrapped = wrappedId();
        ResourceLocation id = wrapped != null ? wrapped : LegacyEnchantments.idOf(this);
        if (id == null) throw new IllegalStateException("enchantment " + getClass().getName() + " is not registered");
        ResourceKey<Enchantment> key = ResourceKey.create(Registries.ENCHANTMENT, id);
        var live = MigrateContext.registries().registry(Registries.ENCHANTMENT);
        if (live.isPresent()) return live.get().getHolderOrThrow(key);
        // no world yet (a mod building an enchanted display stack while it loads): a vanilla id resolves against the built-in vanilla entries. APPROXIMATION:
        // that holder belongs to a registry of its own, so a world compares it by key only (codecs and tooltips work, an identity lookup does not)
        if (wrapped != null) {
            var builtIn = BuiltInEnchantments.LOOKUP.lookupOrThrow(Registries.ENCHANTMENT).get(key);
            if (builtIn.isPresent()) return builtIn.get();
        }
        throw new IllegalStateException("enchantment " + id + " has no registry yet (no world is loaded)");
    }

    /** Vanilla's own enchantment entries, built once on first need when a holder is asked for before any world exists. */
    private static final class BuiltInEnchantments {
        static final net.minecraft.core.HolderLookup.Provider LOOKUP = net.minecraft.data.registries.VanillaRegistries.createLookup();
    }
}
