package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A legacy recipe the layer had to build under a placeholder id (a codec decoding a class whose constructor wants an id) reports the id it was parsed
 * under once that is known, so a mod keying recipes by getId() (KubeJS) does not collapse thousands of them onto the placeholder.
 */
class RecipeIdPlaceholder1201Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A 1.20.1 recipe class: it keeps the id its constructor got and answers it from its own getId(). */
    static final class LegacyRecipe implements Recipe<RecipeInput> {
        private final ResourceLocation id;

        LegacyRecipe(ResourceLocation id) {
            this.id = id;
        }

        public ResourceLocation getId() {
            return id;
        }

        @Override
        public boolean matches(RecipeInput input, Level level) {
            return false;
        }

        @Override
        public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return false;
        }

        @Override
        public ItemStack getResultItem(HolderLookup.Provider registries) {
            return ItemStack.EMPTY;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return null;
        }

        @Override
        public RecipeType<?> getType() {
            return null;
        }
    }

    @Test
    void aRecipeBuiltUnderAPlaceholderReportsTheIdItWasParsedUnder() {
        assertTrue(RecipeCompat.isPlaceholder(Round16Compat.UNKNOWN_RECIPE_ID));
        assertTrue(RecipeCompat.isPlaceholder(RecipeCompat.UNKNOWN_ID));
        LegacyRecipe recipe = new LegacyRecipe(Round16Compat.UNKNOWN_RECIPE_ID);
        ResourceLocation real = ResourceLocation.fromNamespaceAndPath("legacytest", "machine/plate");
        RecipeCompat.rememberId(recipe, real);
        assertEquals(real, RecipeCompat.getId(recipe));
    }

    @Test
    void aRecipeWithItsOwnRealIdKeepsIt() {
        ResourceLocation own = ResourceLocation.fromNamespaceAndPath("legacytest", "own");
        LegacyRecipe recipe = new LegacyRecipe(own);
        RecipeCompat.rememberId(recipe, ResourceLocation.fromNamespaceAndPath("legacytest", "other"));
        assertEquals(own, RecipeCompat.getId(recipe));
    }

    @Test
    void withNothingBetterThePlaceholderIsStillTheAnswer() {
        LegacyRecipe recipe = new LegacyRecipe(Round16Compat.UNKNOWN_RECIPE_ID);
        assertEquals(Round16Compat.UNKNOWN_RECIPE_ID, RecipeCompat.getId(recipe));
    }

    /** A 1.20.1 recipe serializer: writes one number, and records the id its fromNetwork was handed. */
    public static final class LegacySerializer {
        ResourceLocation readId;

        public void toNetwork(net.minecraft.network.FriendlyByteBuf buf, Recipe<?> recipe) {
            buf.writeVarInt(7);
        }

        public Recipe<?> fromNetwork(ResourceLocation id, net.minecraft.network.FriendlyByteBuf buf) {
            readId = id;
            assertEquals(7, buf.readVarInt());
            return new LegacyRecipe(id);
        }
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void fromNetworkIsHandedTheIdTheRecipeWasSentUnder() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("lctest", "generated_list");
        LegacySerializer serializer = new LegacySerializer();
        net.minecraft.network.codec.StreamCodec codec = RecipeCompat.streamCodec(serializer);
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), net.minecraft.core.RegistryAccess.EMPTY,
                net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
        codec.encode(buf, new LegacyRecipe(id));
        Recipe<?> back = (Recipe<?>) codec.decode(buf);
        assertEquals(id, serializer.readId, "Forge 1.20.1 handed fromNetwork the recipe's own id, not a placeholder");
        assertEquals(id, RecipeCompat.getId(back));
        assertEquals(0, buf.readableBytes());
    }
}
