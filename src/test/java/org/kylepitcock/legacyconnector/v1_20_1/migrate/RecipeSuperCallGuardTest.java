package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.SimpleCookingSerializer;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A legacy serializer's call back into {@link RecipeCompat} for the recipe it is reading (its super call, when the loader had no more precise row) must
 * read with the nearest game superclass's codec, never run the mod's override again (a StackOverflowError per recipe).
 */
class RecipeSuperCallGuardTest {
    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(
                java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("test", "stone");
    /** 1.20.1's smelting file: the result a bare item name. */
    private static final String SMELTING = "{\"type\":\"minecraft:smelting\",\"ingredient\":{\"item\":\"minecraft:cobblestone\"},\"result\":\"minecraft:stone\","
            + "\"experience\":0.1,\"cookingtime\":200}";

    /** A mod's cooking serializer whose {@code super.fromJson} landed on the general RecipeSerializer row, as the loop looked in translated code. */
    public static final class LoopingCookingSerializer extends SimpleCookingSerializer<SmeltingRecipe> {
        int calls;

        public LoopingCookingSerializer() {
            super(SmeltingRecipe::new, 200);
        }

        public AbstractCookingRecipe fromJson(ResourceLocation id, JsonObject json) {
            calls++;
            return (AbstractCookingRecipe) RecipeCompat.fromJson(this, id, json);
        }
    }

    /** The same loop in a serializer with no game superclass: nothing could stand in. */
    public static final class LoopingOwnSerializer implements net.minecraft.world.item.crafting.RecipeSerializer<SmeltingRecipe> {
        public Recipe<?> fromJson(ResourceLocation id, JsonObject json) {
            return RecipeCompat.fromJson(this, id, json);
        }

        @Override
        public com.mojang.serialization.MapCodec<SmeltingRecipe> codec() {
            throw new UnsupportedOperationException();
        }

        @Override
        public net.minecraft.network.codec.StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, SmeltingRecipe> streamCodec() {
            throw new UnsupportedOperationException();
        }
    }

    private static JsonObject smelting() {
        return JsonParser.parseString(SMELTING).getAsJsonObject();
    }

    @Test
    void aSuperCallBackIntoTheGeneralHelperReadsWithTheVanillaCodec() {
        LoopingCookingSerializer serializer = new LoopingCookingSerializer();
        Recipe<?> recipe = RecipeCompat.fromJson(serializer, ID, smelting());
        SmeltingRecipe smelting = assertInstanceOf(SmeltingRecipe.class, recipe);
        assertEquals(Items.STONE, smelting.getResultItem(RegistryAccess.EMPTY).getItem());
        assertEquals(200, smelting.getCookingTime());
        assertEquals(1, serializer.calls, "the mod's override ran once");
    }

    @Test
    void aLoopWithoutAGameSuperclassIsAPlainError() {
        var e = assertThrows(com.google.gson.JsonParseException.class, () -> RecipeCompat.fromJson(new LoopingOwnSerializer(), ID, smelting()));
        assertTrue(e.getMessage().contains("called its own fromJson again"), e.getMessage());
    }

    @Test
    void anotherRecipeOfTheSameSerializerIsNotASuperCall() {
        Object serializer = new Object();
        JsonObject outer = smelting();
        JsonObject inner = smelting();
        inner.addProperty("cookingtime", 100);
        RecipeCompat.inLegacyCall(serializer, outer, () -> {
            assertTrue(RecipeCompat.reentered(serializer, outer, true));
            assertTrue(RecipeCompat.reentered(serializer, outer.deepCopy(), true), "an equal copy is the same recipe");
            assertFalse(RecipeCompat.reentered(serializer, inner, true), "a nested recipe of its own type is read by the mod");
            assertFalse(RecipeCompat.reentered(new Object(), outer, true));
            return null;
        });
        assertFalse(RecipeCompat.reentered(serializer, outer, true), "the call is over");
    }

    @Test
    void cookingSuperHelperReadsTheLegacyFile() {
        LoopingCookingSerializer serializer = new LoopingCookingSerializer();
        AbstractCookingRecipe recipe = RecipeSerializerCompat.cookingFromJson(serializer, ID, smelting());
        assertEquals(Items.STONE, recipe.getResultItem(RegistryAccess.EMPTY).getItem());
        assertEquals(0, serializer.calls);
    }

    @Test
    void gameCodecFindsInstanceFieldsAndConstants() {
        assertTrue(RecipeSerializerCompat.gameCodec(SimpleCookingSerializer.class, new LoopingCookingSerializer(), com.mojang.serialization.MapCodec.class) != null);
        var smithing = new net.minecraft.world.item.crafting.SmithingTransformRecipe.Serializer();
        assertTrue(RecipeSerializerCompat.gameCodec(smithing.getClass(), smithing, net.minecraft.network.codec.StreamCodec.class) != null);
        assertEquals(SimpleCookingSerializer.class, RecipeSerializerCompat.nearestGameClass(LoopingCookingSerializer.class));
        assertEquals(null, RecipeSerializerCompat.nearestGameClass(LoopingOwnSerializer.class));
    }
}
