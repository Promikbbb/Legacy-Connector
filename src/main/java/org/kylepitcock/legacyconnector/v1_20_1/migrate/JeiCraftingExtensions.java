package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.extensions.IExtendableRecipeCategory;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.IExtendableCraftingRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;

/**
 * JEI 15's crafting category extensions on JEI 19. A 1.20.1 plugin called {@code getCraftingCategory().addCategoryExtension(RecipeClass, recipe -> new
 * Extension(recipe))}: a factory making one extension per recipe, whose methods take no recipe. JEI 19's crafting category takes one
 * {@code ICraftingCategoryExtension} whose methods get the recipe holder ({@code addExtension}) and is no longer an {@code IExtendableRecipeCategory}
 * (the old call failed with IncompatibleClassChangeError and the plugin's whole registration stopped). The adapter makes the legacy extension of
 * each recipe with the plugin's factory (kept per recipe, as JEI 15 kept it per layout) and calls its own methods. JEI 19's extension interface still
 * declares the no-recipe methods as defaults, which the legacy class overrides; the ones it dropped are found by name.
 */
public final class JeiCraftingExtensions {
    private JeiCraftingExtensions() {}

    /** {@code IExtendableRecipeCategory.addCategoryExtension(Class, Function)} on whatever category the plugin holds. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addCategoryExtension(Object category, Class recipeClass, Function factory) {
        addCategoryExtension(category, recipeClass, null, factory);
    }

    /** {@code IExtendableRecipeCategory.addCategoryExtension(Class, Predicate, Function)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addCategoryExtension(Object category, Class recipeClass, Predicate filter, Function factory) {
        if (category instanceof IExtendableCraftingRecipeCategory crafting) {
            crafting.addExtension(recipeClass, new Adapter(factory, filter));
        } else if (category instanceof IExtendableRecipeCategory extendable) {
            // a plugin's own extendable category (or another mod's): the old interface is still JEI's
            if (filter == null) extendable.addCategoryExtension(recipeClass, factory);
            else extendable.addCategoryExtension(recipeClass, filter, factory);
        } else {
            throw new IllegalArgumentException("not an extendable recipe category: " + category);
        }
    }

    /** The JEI 19 extension standing for a JEI 15 factory. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static final class Adapter implements ICraftingCategoryExtension<CraftingRecipe> {
        private final Function factory;
        private final Predicate filter;
        private final Map<Object, Object> made = Collections.synchronizedMap(new WeakHashMap<>());

        Adapter(Function factory, Predicate filter) {
            this.factory = factory;
            this.filter = filter;
        }

        /** The legacy extension of the recipe, or null when the plugin's filter leaves the recipe to the plain layout. */
        Object legacy(RecipeHolder<CraftingRecipe> holder) {
            CraftingRecipe recipe = holder.value();
            if (filter != null && !filter.test(recipe)) return null;
            return made.computeIfAbsent(recipe, r -> factory.apply(r));
        }

        @Override
        public void setRecipe(RecipeHolder<CraftingRecipe> holder, IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
            Object ext = legacy(holder);
            if (ext instanceof ICraftingCategoryExtension e) {
                e.setRecipe(builder, grid, focuses);
                return;
            }
            // the plain crafting layout, as JEI draws a recipe no extension claims
            CraftingRecipe recipe = holder.value();
            int w = recipe instanceof ShapedRecipe s ? s.getWidth() : 0;
            int h = recipe instanceof ShapedRecipe s ? s.getHeight() : 0;
            grid.createAndSetIngredients(builder, recipe.getIngredients(), w, h);
            grid.createAndSetOutputs(builder, List.of(recipe.getResultItem(MigrateContext.registries())));
        }

        @Override
        public void onDisplayedIngredientsUpdate(RecipeHolder<CraftingRecipe> holder, List<IRecipeSlotDrawable> slots, IFocusGroup focuses) {
            call(legacy(holder), "onDisplayedIngredientsUpdate", new Class<?>[] {List.class, IFocusGroup.class}, slots, focuses);
        }

        @Override
        public Optional<ResourceLocation> getRegistryName(RecipeHolder<CraftingRecipe> holder) {
            Object ext = legacy(holder);
            ResourceLocation name = ext instanceof ICraftingCategoryExtension e ? e.getRegistryName() : null;
            return Optional.of(name != null ? name : holder.id());
        }

        @Override
        public int getWidth(RecipeHolder<CraftingRecipe> holder) {
            Object ext = legacy(holder);
            if (ext instanceof ICraftingCategoryExtension e) return e.getWidth();
            return holder.value() instanceof ShapedRecipe s ? s.getWidth() : 0;
        }

        @Override
        public int getHeight(RecipeHolder<CraftingRecipe> holder) {
            Object ext = legacy(holder);
            if (ext instanceof ICraftingCategoryExtension e) return e.getHeight();
            return holder.value() instanceof ShapedRecipe s ? s.getHeight() : 0;
        }

        @Override
        public void drawInfo(RecipeHolder<CraftingRecipe> holder, int width, int height, GuiGraphics graphics, double mouseX, double mouseY) {
            if (legacy(holder) instanceof ICraftingCategoryExtension e) e.drawInfo(width, height, graphics, mouseX, mouseY);
        }

        @Override
        public void getTooltip(ITooltipBuilder tooltip, RecipeHolder<CraftingRecipe> holder, double mouseX, double mouseY) {
            Object ext = legacy(holder);
            if (ext == null) return;
            if (!call(ext, "getTooltip", new Class<?>[] {ITooltipBuilder.class, double.class, double.class}, tooltip, mouseX, mouseY)
                    && ext instanceof ICraftingCategoryExtension e) {
                List<Component> lines = e.getTooltipStrings(mouseX, mouseY);
                if (lines != null) tooltip.addAll(lines);
            }
        }

        @Override
        public List<Component> getTooltipStrings(RecipeHolder<CraftingRecipe> holder, double mouseX, double mouseY) {
            return List.of();   // answered through getTooltip above (JEI 19 asks that one)
        }

        @Override
        public void createRecipeExtras(RecipeHolder<CraftingRecipe> holder, IRecipeExtrasBuilder extras, ICraftingGridHelper grid, IFocusGroup focuses) {
            call(legacy(holder), "createRecipeExtras", new Class<?>[] {IRecipeExtrasBuilder.class, ICraftingGridHelper.class, IFocusGroup.class}, extras, grid, focuses);
        }

        @Override
        public boolean handleInput(RecipeHolder<CraftingRecipe> holder, double mouseX, double mouseY, InputConstants.Key key) {
            return legacy(holder) instanceof ICraftingCategoryExtension e && e.handleInput(mouseX, mouseY, key);
        }
    }

    /** Calls a public method the legacy extension declares (or inherits) by name and parameter types; false when it has none. */
    static boolean call(Object target, String name, Class<?>[] types, Object... args) {
        if (target == null) return false;
        Method m;
        try {
            m = target.getClass().getMethod(name, types);
        } catch (NoSuchMethodException e) {
            return false;
        }
        if (m.isDefault() && m.getDeclaringClass().getName().startsWith("mezz.jei.")) return false;   // JEI's own default: nothing of the mod's
        try {
            m.invoke(target, args);
            return true;
        } catch (ReflectiveOperationException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            if (cause instanceof RuntimeException re) throw re;
            if (cause instanceof Error err) throw err;
            throw new IllegalStateException(cause);
        }
    }
}
