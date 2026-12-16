package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.20.1 Ingredient subclasses that fill the private itemStacks cache in their own getItems(); their reads of the field are translated to
 * {@link ApiCompat#ingredientStacks}. Such a read must see the field, as on 1.20.1, and not call getItems() again (that recursed until the stack overflowed).
 */
class IngredientCacheRead1201Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** "if (itemStacks == null) itemStacks = compute(); return itemStacks;" (an item ingredient with a count). */
    static final class FillInGetItems extends Ingredient {
        int computed, calls;

        FillInGetItems() {
            super(java.util.stream.Stream.empty());
        }

        @Override
        public ItemStack[] getItems() {
            calls++;
            if (ApiCompat.ingredientStacks(this) == null) {
                computed++;
                this.itemStacks = new ItemStack[0];
            }
            return ApiCompat.ingredientStacks(this);
        }
    }

    /** "if (itemStacks == null) dissolve(); return itemStacks;" with dissolve() checking the field again (a scripted ingredient). */
    static final class FillInHelper extends Ingredient {
        int computed;

        FillInHelper() {
            super(java.util.stream.Stream.empty());
        }

        @Override
        public ItemStack[] getItems() {
            if (ApiCompat.ingredientStacks(this) == null) dissolve();
            return ApiCompat.ingredientStacks(this);
        }

        void dissolve() {
            if (ApiCompat.ingredientStacks(this) == null) {
                computed++;
                this.itemStacks = new ItemStack[0];
            }
        }
    }

    /** Answers getItems() itself and never fills the field. */
    static final class NeverFills extends Ingredient {
        final ItemStack[] items = new ItemStack[0];

        NeverFills() {
            super(java.util.stream.Stream.empty());
        }

        @Override
        public ItemStack[] getItems() {
            return items;
        }
    }

    @Test
    void aSubclassReadingItsOwnCacheInGetItemsDoesNotRecurse() {
        FillInGetItems ingredient = new FillInGetItems();
        ItemStack[] first = ingredient.getItems();
        assertSame(first, ingredient.itemStacks, "getItems() fills the field and returns it");
        assertEquals(1, ingredient.computed);
        ingredient.calls = 0;
        assertSame(first, ingredient.getItems());
        assertSame(first, ApiCompat.ingredientStacks(ingredient));
        assertEquals(1, ingredient.calls, "once filled, a read is the field: getItems() is not called again");
        assertEquals(1, ingredient.computed);
    }

    @Test
    void aFillHelperCalledFromGetItemsSeesTheEmptyField() {
        FillInHelper ingredient = new FillInHelper();
        ItemStack[] items = ingredient.getItems();
        assertSame(items, ingredient.itemStacks);
        assertEquals(1, ingredient.computed);
        FillInHelper outside = new FillInHelper();
        outside.dissolve();   // called outside getItems(): the empty field is answered with getItems(), which fills it, so dissolve() has nothing left to do
        assertEquals(1, outside.computed);
    }

    @Test
    void aSubclassThatNeverFillsTheFieldIsAnsweredByGetItems() {
        NeverFills ingredient = new NeverFills();
        assertSame(ingredient.items, ApiCompat.ingredientStacks(ingredient));
        assertNull(ingredient.itemStacks);
    }

    /** Extends Ingredient directly, fills the cache from its values in getItems() (both reads translated), and is made custom by the layer's adoption. */
    static final class FromValues extends Ingredient {
        int computed;

        FromValues(Ingredient.Value... values) {
            super(java.util.Arrays.stream(values));
        }

        @Override
        public ItemStack[] getItems() {
            if (ApiCompat.ingredientStacks(this) == null) {
                computed++;
                this.itemStacks = java.util.Arrays.stream(RecipeCompat.legacyValues(this)).flatMap(v -> v.getItems().stream()).toArray(ItemStack[]::new);
            }
            return ApiCompat.ingredientStacks(this);
        }
    }

    @Test
    void anAdoptedSubclassReadsTheValuesItWasBuiltWith() {
        Ingredient.Value value = () -> java.util.List.of();
        FromValues ingredient = new FromValues(value);
        legacyconnector.v1_20_1.net.minecraftforge.common.crafting.AbstractIngredient.Bridge.adopt(ingredient, null);
        org.junit.jupiter.api.Assertions.assertTrue(ingredient.isCustom(), "adoption makes it a custom ingredient, as for a 1.20.1 serializer's result");
        org.junit.jupiter.api.Assertions.assertArrayEquals(new Ingredient.Value[] {value}, RecipeCompat.legacyValues(ingredient));
        assertEquals(0, ingredient.getItems().length);
        assertEquals(1, ingredient.computed);
    }
}
