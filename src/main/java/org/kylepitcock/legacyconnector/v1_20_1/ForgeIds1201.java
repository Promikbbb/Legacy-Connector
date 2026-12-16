package org.kylepitcock.legacyconnector.v1_20_1;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.MiscCompat;

/**
 * Registry ids Forge 1.20.1 had that 1.21.1 renamed or dropped, kept answering the way Forge's registrations answered them. The data converter rewrites
 * these ids in the JSON it understands; a mod's own codec (a gem file, a config, a command) still names the Forge id, and Forge resolved it.
 * <ul>
 * <li>Forge's attributes ({@code forge:entity_reach}, {@code forge:block_reach}, {@code forge:step_height_addition}, {@code forge:swim_speed},
 * {@code forge:entity_gravity}, {@code forge:nametag_distance}): aliases of the vanilla / NeoForge attribute that took their place.</li>
 * <li>Forge's loot condition {@code forge:loot_table_id}: an alias of NeoForge's.</li>
 * <li>Forge's NBT ingredients ({@code forge:nbt}, {@code forge:partial_nbt}, and the {@code neoforge:} spelling the id mapping writes): ingredient
 * types of the layer, decoded as the data converter decodes them ({@link MiscCompat#legacyNbtIngredient}, a data component ingredient), so the
 * decoded ingredient is a NeoForge one and encodes and syncs as such.</li>
 * </ul>
 * Aliases resolve only names the registry does not hold, so a mod that registers one of these names itself keeps it.
 */
public final class ForgeIds1201 {
    private ForgeIds1201() {}

    static final Map<String, String> ATTRIBUTES = Map.of(
            "forge:step_height_addition", "minecraft:generic.step_height",
            "forge:entity_gravity", "minecraft:generic.gravity",
            "forge:swim_speed", "neoforge:swim_speed",
            "forge:block_reach", "minecraft:player.block_interaction_range",
            "forge:entity_reach", "minecraft:player.entity_interaction_range",
            "forge:nametag_distance", "neoforge:nametag_distance",
            // 1.20.1's horse-only jump attribute is the generic one in 1.21.1
            "minecraft:horse.jump_strength", "minecraft:generic.jump_strength");

    static final Map<String, String> LOOT_CONDITIONS = Map.of("forge:loot_table_id", "neoforge:loot_table_id",
            "forge:can_tool_perform_action", "neoforge:can_item_perform_ability");

    static final ResourceLocation STRICT_NBT = ResourceLocation.fromNamespaceAndPath("legacyconnector", "forge_nbt");
    static final ResourceLocation PARTIAL_NBT = ResourceLocation.fromNamespaceAndPath("legacyconnector", "forge_partial_nbt");
    static final Map<String, ResourceLocation> INGREDIENTS = Map.of(
            "forge:nbt", STRICT_NBT, "neoforge:nbt", STRICT_NBT, "forge:strict_nbt", STRICT_NBT, "neoforge:strict_nbt", STRICT_NBT,
            "forge:partial_nbt", PARTIAL_NBT, "neoforge:partial_nbt", PARTIAL_NBT);

    static final IngredientType<ICustomIngredient> STRICT_TYPE = new IngredientType<>(nbtCodec("forge:nbt"));
    static final IngredientType<ICustomIngredient> PARTIAL_TYPE = new IngredientType<>(nbtCodec("forge:partial_nbt"));

    /** Mod bus listener. */
    public static void onRegister(RegisterEvent event) {
        if (event.getRegistryKey().equals(NeoForgeRegistries.Keys.INGREDIENT_TYPES)) {
            event.register(NeoForgeRegistries.Keys.INGREDIENT_TYPES, STRICT_NBT, () -> STRICT_TYPE);
            event.register(NeoForgeRegistries.Keys.INGREDIENT_TYPES, PARTIAL_NBT, () -> PARTIAL_TYPE);
            for (var e : INGREDIENTS.entrySet()) alias(NeoForgeRegistries.INGREDIENT_TYPES, ResourceLocation.parse(e.getKey()), e.getValue());
        } else if (event.getRegistryKey().equals(net.minecraft.core.registries.Registries.ATTRIBUTE)) {
            aliasAttributes();
        } else if (event.getRegistryKey().equals(net.minecraft.core.registries.Registries.LOOT_CONDITION_TYPE)) {
            for (var e : LOOT_CONDITIONS.entrySet()) alias(BuiltInRegistries.LOOT_CONDITION_TYPE, ResourceLocation.parse(e.getKey()), ResourceLocation.parse(e.getValue()));
        }
    }

    static void aliasAttributes() {
        for (var e : ATTRIBUTES.entrySet()) alias(BuiltInRegistries.ATTRIBUTE, ResourceLocation.parse(e.getKey()), ResourceLocation.parse(e.getValue()));
    }

    private static void alias(Registry<?> registry, ResourceLocation from, ResourceLocation to) {
        try {
            registry.addAlias(from, to);
        } catch (IllegalArgumentException e) {
            // another mod already aliased the name elsewhere: its mapping stands
        }
    }

    /**
     * A map codec that reads Forge's NBT ingredient fields ({@code item} or {@code items}, {@code nbt}) as the given Forge type. The ingredient it makes
     * is NeoForge's own (its type is NeoForge's), so this codec is never asked to encode.
     */
    static MapCodec<ICustomIngredient> nbtCodec(String forgeType) {
        return new MapCodec<>() {
            @Override
            public <T> Stream<T> keys(DynamicOps<T> ops) {
                return Stream.of("item", "items", "nbt").map(ops::createString);
            }

            @Override
            public <T> DataResult<ICustomIngredient> decode(DynamicOps<T> ops, MapLike<T> input) {
                try {
                    JsonObject json = new JsonObject();
                    input.entries().forEach(p -> {
                        String key = ops.getStringValue(p.getFirst()).result().orElse(null);
                        if (key != null && !key.equals("type")) json.add(key, ops.convertTo(JsonOps.INSTANCE, p.getSecond()));
                    });
                    json.addProperty("type", forgeType);
                    var ingredient = MiscCompat.legacyNbtIngredient((JsonElement) json);
                    ICustomIngredient custom = ingredient == null ? null : ingredient.getCustomIngredient();
                    return custom == null ? DataResult.error(() -> "Not a Forge NBT ingredient: " + json) : DataResult.success(custom);
                } catch (RuntimeException e) {
                    return DataResult.error(() -> "Forge NBT ingredient: " + e.getMessage());
                }
            }

            @Override
            public <T> RecordBuilder<T> encode(ICustomIngredient value, DynamicOps<T> ops, RecordBuilder<T> prefix) {
                return prefix.withErrorsFrom(DataResult.error(() -> "A Forge NBT ingredient is encoded as the NeoForge ingredient it became"));
            }
        };
    }
}
