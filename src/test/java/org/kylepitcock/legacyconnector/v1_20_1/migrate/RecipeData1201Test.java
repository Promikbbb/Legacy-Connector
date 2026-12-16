package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Recipe data read through 1.20.1 API: Forge's FluidStack codec, an NBT ingredient's values, ShapedRecipe's static helpers looked up by reflection. */
class RecipeData1201Test {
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

    private static FluidStack decode(String json) {
        return LegacyFluidStackCodec.legacyCodec().parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    @Test
    void fluidStackCodecReadsForgesForm() {
        FluidStack s = decode("{\"FluidName\":\"minecraft:water\",\"Amount\":1000}");
        assertSame(Fluids.WATER, s.getFluid());
        assertEquals(1000, s.getAmount());
        FluidStack tagged = decode("{\"FluidName\":\"minecraft:lava\",\"Amount\":250,\"Tag\":{\"Heat\":3}}");
        assertEquals(250, tagged.getAmount());
        assertEquals(3, tagged.get(DataComponents.CUSTOM_DATA).copyTag().getInt("Heat"));
        assertTrue(decode("{\"FluidName\":\"minecraft:empty\",\"Amount\":0}").isEmpty(), "Forge's codec allowed an empty stack");
    }

    @Test
    void fluidStackCodecReadsNeoForgesFormAndWritesIt() {
        FluidStack s = decode("{\"id\":\"minecraft:water\",\"amount\":500}");
        assertEquals(500, s.getAmount());
        JsonElement out = LegacyFluidStackCodec.legacyCodec().encodeStart(JsonOps.INSTANCE, new FluidStack(Fluids.LAVA, 100)).getOrThrow();
        assertEquals("minecraft:lava", out.getAsJsonObject().get("id").getAsString());
        FluidStack back = decode(out.toString());
        assertSame(Fluids.LAVA, back.getFluid());
        assertEquals(100, back.getAmount());
    }

    @Test
    void customIngredientAnswersItemValues() {
        ItemStack egg = new ItemStack(Items.EGG);
        egg.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(new net.minecraft.nbt.CompoundTag()));
        Ingredient custom = net.neoforged.neoforge.common.crafting.DataComponentIngredient.of(false, egg);
        assertTrue(custom.isCustom());
        Ingredient.Value[] values = RecipeCompat.legacyValues(custom);
        assertEquals(1, values.length);
        assertEquals(Items.EGG, values[0].getItems().iterator().next().getItem());
        Ingredient plain = Ingredient.of(Items.STONE, Items.DIRT);
        assertArrayEquals(plain.getValues(), RecipeCompat.legacyValues(plain));
    }

    @Test
    void shapedStaticsLookedUpByReflectionHaveStandIns() throws Exception {
        Class<?> shaped = net.minecraft.world.item.crafting.ShapedRecipe.class;
        assertNotNull(ReflectiveAdapters1201.find(shaped, "keyFromJson", com.google.gson.JsonObject.class));
        assertNotNull(ReflectiveAdapters1201.find(shaped, "patternFromJson", com.google.gson.JsonArray.class));
        assertNotNull(ReflectiveAdapters1201.find(shaped, "itemStackFromJson", com.google.gson.JsonObject.class));
        var dissolve = ReflectiveAdapters1201.find(shaped, "dissolvePattern", String[].class, java.util.Map.class, int.class, int.class);
        assertNotNull(dissolve);
        var shrink = ReflectiveAdapters1201.find(shaped, "shrink", String[].class);
        // invoked as Early1201.methodInvoke does: the null receiver of the static call first
        assertArrayEquals(new String[] {"X"}, (String[]) shrink.invoke(null, null, new String[] {" X ", "   "}));
        assertNull(ReflectiveAdapters1201.find(shaped, "noSuchHelper", String.class));
    }
}
