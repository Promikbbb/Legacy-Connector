package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import mezz.jei.api.helpers.IPlatformFluidHelper;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluid;

/** JEI 15 (1.20.1) calls against JEI 19 (1.21.1): fluids are holders with component patches, item NBT is the custom data component. */
public final class JeiCompat {
    private JeiCompat() {
    }

    /** {@code IPlatformFluidHelper.create(Fluid, long)} took the fluid; the new one takes its holder. */
    public static Object createFluid(IPlatformFluidHelper<?> helper, Fluid fluid, long amount) {
        return helper.create(fluid.builtInRegistryHolder(), amount);
    }

    /** The tag version: the NBT becomes the stack's custom data. */
    public static Object createFluid(IPlatformFluidHelper<?> helper, Fluid fluid, long amount, CompoundTag tag) {
        if (tag == null || tag.isEmpty()) return helper.create(fluid.builtInRegistryHolder(), amount);
        DataComponentPatch patch = DataComponentPatch.builder().set(DataComponents.CUSTOM_DATA, CustomData.of(tag.copy())).build();
        return helper.create(fluid.builtInRegistryHolder(), amount, patch);
    }

    /** {@code ISubtypeRegistration.useNbtForSubtypes(Item...)}: the subtype of these items is their NBT, i.e. the custom data component. */
    public static void useNbtForSubtypes(ISubtypeRegistration registration, Item[] items) {
        for (Item item : items) {
            registration.registerSubtypeInterpreter(item, new ISubtypeInterpreter<ItemStack>() {
                @Override
                public Object getSubtypeData(ItemStack stack, UidContext context) {
                    CustomData data = stack.get(DataComponents.CUSTOM_DATA);
                    return data == null || data.isEmpty() ? null : data;
                }

                @Override
                public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
                    CustomData data = stack.get(DataComponents.CUSTOM_DATA);
                    return data == null || data.isEmpty() ? "" : data.copyTag().toString();
                }
            });
        }
    }

    /**
     * JEI 19's vanilla recipe types (crafting, smelting, stonecutting, smithing...) hold {@code RecipeHolder}s; a 1.20.1 plugin passes the recipes
     * themselves, as JEI 15 took them, and JEI rejects the list ("RecipeType ... recipeClass ..."). Each recipe that is not a holder already becomes the
     * holder of its id: the one the recipe manager knows it by (one identity map per call, not a scan per recipe), else the id the layer knows, else a
     * stable id of its own (JEI uses the holder id as the recipe's uid; holders compare by id).
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static java.util.List<Object> holders(mezz.jei.api.recipe.RecipeType<?> type, java.util.Collection<?> recipes) {
        java.util.List<Object> out = new java.util.ArrayList<>(recipes.size());
        if (type.getRecipeClass() != net.minecraft.world.item.crafting.RecipeHolder.class) {
            out.addAll(recipes);
            return out;
        }
        java.util.Map<Object, net.minecraft.resources.ResourceLocation> known = null;
        int n = 0;
        for (Object o : recipes) {
            if (o instanceof net.minecraft.world.item.crafting.RecipeHolder<?> || !(o instanceof net.minecraft.world.item.crafting.Recipe<?> r)) {
                out.add(o);
                continue;
            }
            if (known == null) known = managerIds();
            net.minecraft.resources.ResourceLocation id = known.get(r);
            if (id == null) id = RecipeCompat.getId(r);
            if (id == null || RecipeCompat.isPlaceholder(id)) {
                id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector",
                        "jei/" + type.getUid().getNamespace() + "/" + type.getUid().getPath() + "/" + n++);
            }
            out.add(new net.minecraft.world.item.crafting.RecipeHolder(id, r));
        }
        return out;
    }

    private static java.util.Map<Object, net.minecraft.resources.ResourceLocation> managerIds() {
        java.util.Map<Object, net.minecraft.resources.ResourceLocation> ids = new java.util.IdentityHashMap<>();
        net.minecraft.world.item.crafting.RecipeManager manager = null;
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) manager = server.getRecipeManager();
        else if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) manager = ClientRecipes.manager();
        if (manager != null) for (var h : manager.getRecipes()) ids.put(h.value(), h.id());
        return ids;
    }

    /** Client side only: the connection's recipe manager. */
    private static final class ClientRecipes {
        static net.minecraft.world.item.crafting.RecipeManager manager() {
            var conn = net.minecraft.client.Minecraft.getInstance().getConnection();
            return conn == null ? null : conn.getRecipeManager();
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void addRecipes(mezz.jei.api.registration.IRecipeRegistration registration, mezz.jei.api.recipe.RecipeType type, java.util.List recipes) {
        registration.addRecipes(type, holders(type, recipes));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void addRecipes(mezz.jei.api.recipe.IRecipeManager manager, mezz.jei.api.recipe.RecipeType type, java.util.List recipes) {
        manager.addRecipes(type, holders(type, recipes));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void hideRecipes(mezz.jei.api.recipe.IRecipeManager manager, mezz.jei.api.recipe.RecipeType type, java.util.Collection recipes) {
        manager.hideRecipes(type, holders(type, recipes));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void unhideRecipes(mezz.jei.api.recipe.IRecipeManager manager, mezz.jei.api.recipe.RecipeType type, java.util.Collection recipes) {
        manager.unhideRecipes(type, holders(type, recipes));
    }

    /**
     * JEI 15's {@code Constants.RECIPE_GUI_VANILLA}, the recipe background sheet JEI 19 no longer has (its art moved to sprites; the field is gone, so
     * a category read null and JEI refused it, and the categories registered after it never were). LOSS: the sheet held copies of vanilla GUI art,
     * which the layer does not ship; this is a plain panel of the same size, so the category's background regions draw as that panel.
     */
    public static net.minecraft.resources.ResourceLocation recipeGuiVanilla() {
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "textures/jei/gui_vanilla.png");
    }

    /**
     * A 1.20.1 subtype interpreter, asked by JEI 19 also about stacks JEI 15 never showed it (the plain members of a tag in the tag-information pages,
     * with no data): a throw or null there is "no subtype", as for any stack the interpreter does not tell apart.
     */
    static <I> mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter<I> tolerant(mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter<I> f) {
        return (ingredient, context) -> {
            try {
                String s = f.apply(ingredient, context);
                return s == null ? mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter.NONE : s;
            } catch (RuntimeException e) {
                return mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter.NONE;
            }
        };
    }

    public static <B, I> void registerSubtypeInterpreter(mezz.jei.api.registration.ISubtypeRegistration r,
            mezz.jei.api.ingredients.IIngredientTypeWithSubtypes<B, I> type, B base, mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter<I> f) {
        r.registerSubtypeInterpreter(type, base, tolerant(f));
    }

    public static void registerSubtypeInterpreter(mezz.jei.api.registration.ISubtypeRegistration r, net.minecraft.world.item.Item item,
            mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter<net.minecraft.world.item.ItemStack> f) {
        r.registerSubtypeInterpreter(item, tolerant(f));
    }

    /**
     * {@code createFocusLink(acceptors...)}: JEI 19 drops empty ingredients from an acceptor (an entity without a spawn egg shown as air), which JEI 15
     * kept as placeholders, so the linked slots can differ in size and the link throws. The link only couples the slots' cycling: without it the
     * recipe still shows.
     */
    public static void createFocusLink(mezz.jei.api.gui.builder.IRecipeLayoutBuilder builder, mezz.jei.api.gui.builder.IIngredientAcceptor<?>... acceptors) {
        try {
            builder.createFocusLink(acceptors);
        } catch (IllegalArgumentException e) {
            // unequal slots: shown unlinked
        }
    }
}
