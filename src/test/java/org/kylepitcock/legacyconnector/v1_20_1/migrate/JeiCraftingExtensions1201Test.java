package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.IExtendableCraftingRecipeCategory;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** JEI 15 per-recipe crafting extensions on JEI 19's single holder-taking extension. */
class JeiCraftingExtensions1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(
                java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A JEI 15 extension: no recipe parameter, one instance per recipe. */
    static final class Legacy implements ICraftingCategoryExtension<CraftingRecipe> {
        final CraftingRecipe recipe;
        int laidOut;

        Legacy(CraftingRecipe recipe) {
            this.recipe = recipe;
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
            laidOut++;
        }

        @Override
        public int getWidth() {
            return 3;
        }

        @Override
        public ResourceLocation getRegistryName() {
            return ResourceLocation.fromNamespaceAndPath("test", "legacy");
        }
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aLegacyFactoryIsAdaptedAndAskedOncePerRecipe() {
        List<Object> added = new ArrayList<>();
        IExtendableCraftingRecipeCategory category = new IExtendableCraftingRecipeCategory() {
            @Override
            public void addExtension(Class recipeClass, ICraftingCategoryExtension extension) {
                added.add(recipeClass);
                added.add(extension);
            }
        };
        AtomicInteger made = new AtomicInteger();
        List<Legacy> instances = new ArrayList<>();
        JeiCraftingExtensions.addCategoryExtension(category, ShapelessRecipe.class, r -> {
            made.incrementAndGet();
            Legacy l = new Legacy((CraftingRecipe) r);
            instances.add(l);
            return l;
        });
        assertSame(ShapelessRecipe.class, added.get(0));
        ICraftingCategoryExtension<CraftingRecipe> ext = (ICraftingCategoryExtension<CraftingRecipe>) added.get(1);
        ShapelessRecipe recipe = new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(Items.STICK), NonNullList.create());
        RecipeHolder<CraftingRecipe> holder = new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("test", "r"), recipe);
        ext.setRecipe(holder, null, null, null);
        assertEquals(3, ext.getWidth(holder));
        assertEquals(ResourceLocation.fromNamespaceAndPath("test", "legacy"), ext.getRegistryName(holder).orElseThrow());
        ext.setRecipe(holder, null, null, null);
        assertEquals(1, made.get());
        assertSame(recipe, instances.get(0).recipe);
        assertEquals(2, instances.get(0).laidOut);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aRecipeTheFilterRejectsKeepsItsOwnId() {
        List<ICraftingCategoryExtension> added = new ArrayList<>();
        IExtendableCraftingRecipeCategory category = new IExtendableCraftingRecipeCategory() {
            @Override
            public void addExtension(Class recipeClass, ICraftingCategoryExtension extension) {
                added.add(extension);
            }
        };
        JeiCraftingExtensions.addCategoryExtension(category, ShapelessRecipe.class, r -> false, r -> new Legacy((CraftingRecipe) r));
        ShapelessRecipe recipe = new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(Items.STICK), NonNullList.create());
        RecipeHolder<CraftingRecipe> holder = new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("test", "own"), recipe);
        assertEquals(ResourceLocation.fromNamespaceAndPath("test", "own"), added.get(0).getRegistryName(holder).orElseThrow());
        assertTrue(added.get(0).getWidth(holder) == 0);
    }
}
