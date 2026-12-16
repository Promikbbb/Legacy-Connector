package org.kylepitcock.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.20.1 ids a mod's own codec still names: the attribute aliases resolve, Forge's NBT ingredient decodes as a NeoForge ingredient. */
class ForgeIds1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void forgeAttributeIdsResolveToTheAttributesThatReplacedThem() {
        ForgeIds1201.aliasAttributes();
        var reach = BuiltInRegistries.ATTRIBUTE.holderByNameCodec().parse(JsonOps.INSTANCE, JsonParser.parseString("\"forge:entity_reach\"")).getOrThrow();
        assertTrue(reach.is(Attributes.ENTITY_INTERACTION_RANGE.unwrapKey().orElseThrow()));
        assertEquals(Attributes.STEP_HEIGHT.value(), BuiltInRegistries.ATTRIBUTE.get(net.minecraft.resources.ResourceLocation.parse("forge:step_height_addition")));
    }

    @Test
    void aForgePartialNbtIngredientDecodes() {
        var json = JsonParser.parseString("{\"item\": \"minecraft:diamond_sword\", \"nbt\": \"{Damage: 0}\"}");
        var decoded = ForgeIds1201.nbtCodec("forge:partial_nbt").codec().parse(JsonOps.INSTANCE, json).getOrThrow();
        assertTrue(decoded.test(new ItemStack(Items.DIAMOND_SWORD)));
        assertTrue(!decoded.test(new ItemStack(Items.IRON_SWORD)));
    }
}
