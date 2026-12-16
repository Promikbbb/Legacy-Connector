package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/** Helpers of 1.20.1 calls that 1.21.1 dropped (ATM 9 ranking round of 2026-11-08). */
public final class RoundCompat {
    private RoundCompat() {}

    /** {@code ItemStack.equals(ItemStack, boolean limitTags)}: same item, count and (components of) tags. */
    public static boolean stackEquals(ItemStack a, ItemStack b, boolean limitTags) {
        return ItemStack.matches(a, b);
    }

    /** {@code BuildCreativeModeTabContentsEvent.getEntries()}: the entries of the tab itself (the parent tab list), where mods put and reorder stacks. */
    public static net.neoforged.neoforge.common.util.MutableHashedLinkedMap<ItemStack, net.minecraft.world.item.CreativeModeTab.TabVisibility> tabEntries(
            BuildCreativeModeTabContentsEvent event) {
        return new LegacyTabEntries(event);
    }

    /** {@code IShearable.isShearable(ItemStack, Level, BlockPos)}: 1.21.1 also passes the shearing player (null: not known). */
    public static boolean isShearable(net.neoforged.neoforge.common.IShearable target, ItemStack stack, net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos) {
        return target.isShearable(null, stack, level, pos);
    }

    public static java.util.List<ItemStack> onSheared(net.neoforged.neoforge.common.IShearable target, net.minecraft.world.entity.player.Player player,
            ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, int fortune) {
        return target.onSheared(player, stack, level, pos);
    }

    /** The fortune level the 1.20.1 {@code onSheared} got as its last argument: read from the shears (the 1.21.1 method has no such argument). */
    public static int shearFortune(ItemStack shears) {
        return HolderCompat.stackEnchantmentLevel(shears, LegacyEnchantments.legacy(ench(Enchantments.FORTUNE)));
    }

    /** {@code BuiltInRegistries.POTION} / {@code PAINTING_VARIANT} were typed {@code DefaultedRegistry}; 1.21.1 types them {@code Registry} (the object still is one). */
    public static net.minecraft.core.DefaultedRegistry<?> defaulted(net.minecraft.core.Registry<?> registry) {
        if (registry instanceof net.minecraft.core.DefaultedRegistry<?> d) return d;
        // 1.21.1's potion and painting variant registries are plain registries (not "the object still is one"): the old defaulted type is a view that
        // delegates to the registry and knows the old default key
        return defaultedView(() -> registry, registry.key(), registry.key().location().getPath().equals("painting_variant") ? "kebab" : "empty");
    }

    /**
     * {@code IEnvironment.Keys.NAMING} (a supplier of the launcher key that names the mappings, "srg" or "mcp"): gone in the newer ModLauncher. A key nobody ever
     * sets is handed out, so a lookup finds no value (the mod then takes its non-development path), which is what a production game gives.
     */
    public static java.util.function.Supplier<?> launcherNamingKey() {
        return () -> {
            try {
                Class<?> launcher = Class.forName("cpw.mods.modlauncher.Launcher");
                Object board = launcher.getMethod("blackboard").invoke(launcher.getField("INSTANCE").get(null));
                Class<?> map = Class.forName("cpw.mods.modlauncher.api.TypesafeMap");
                return Class.forName("cpw.mods.modlauncher.api.TypesafeMap$Key").getMethod("getOrCreate", map, String.class, Class.class).invoke(null, board, "legacyconnector.naming", String.class);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        };
    }

    /** {@code BuiltInRegistries.PAINTING_VARIANT}: a data registry in 1.21.1 (no static field); read before a world exists, the view asks the registry on each call. */
    public static net.minecraft.core.DefaultedRegistry<?> paintingVariants() {
        return defaultedView(() -> MigrateContext.registryOrVanilla(net.minecraft.core.registries.Registries.PAINTING_VARIANT),
                net.minecraft.core.registries.Registries.PAINTING_VARIANT, "kebab");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static net.minecraft.core.DefaultedRegistry<?> defaultedView(java.util.function.Supplier<net.minecraft.core.Registry<?>> registry,
            net.minecraft.resources.ResourceKey<?> key, String defaultName) {
        net.minecraft.resources.ResourceLocation def = net.minecraft.resources.ResourceLocation.withDefaultNamespace(defaultName);
        return (net.minecraft.core.DefaultedRegistry<?>) java.lang.reflect.Proxy.newProxyInstance(net.minecraft.core.DefaultedRegistry.class.getClassLoader(),
                new Class<?>[] {net.minecraft.core.DefaultedRegistry.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getDefaultKey") && method.getParameterCount() == 0) return def;
                    if (method.getName().equals("key") && method.getParameterCount() == 0) return key;
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            default -> "registry view " + key.location();
                        };
                    }
                    net.minecraft.core.Registry<?> real = registry.get();
                    try {
                        if (method.getDeclaringClass().isInstance(real)) return method.invoke(real, args);
                        // a plain registry (the vanilla entries before a world exists): the same method of Registry, with the default entry for an unknown id
                        Object value = net.minecraft.core.Registry.class.getMethod(method.getName(), method.getParameterTypes()).invoke(real, args);
                        if (value == null && method.getName().equals("get") && method.getReturnType() == Object.class) return real.get(def);
                        return value;
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    /** A crafting grid in the 1.21.1 shape ({@code CraftingInput}) for the methods of {@code ShapedRecipe}/{@code ShapelessRecipe} that take one. */
    public static net.minecraft.world.item.crafting.CraftingInput craftInput(net.minecraft.world.Container container) {
        net.minecraft.world.item.crafting.RecipeInput in = BridgeHelpers.input(container);
        if (in instanceof net.minecraft.world.item.crafting.CraftingInput ci) return ci;
        int n = in.size();
        java.util.List<ItemStack> items = new java.util.ArrayList<>(n);
        for (int i = 0; i < n; i++) items.add(in.getItem(i));
        return net.minecraft.world.item.crafting.CraftingInput.of(n, 1, items);
    }

    /** Same, for a call whose argument is typed {@code CraftingContainer} (the descriptor of the rewritten call names that type). */
    public static net.minecraft.world.item.crafting.CraftingInput craftInput(net.minecraft.world.inventory.CraftingContainer container) {
        return craftInput((net.minecraft.world.Container) container);
    }

    /** The {@code CraftingContainer} a 1.20.1 recipe override expects, from the 1.21.1 grid. */
    public static net.minecraft.world.inventory.CraftingContainer craftingContainer(net.minecraft.world.item.crafting.CraftingInput input) {
        return (net.minecraft.world.inventory.CraftingContainer) BridgeHelpers.container(input);
    }

    /** The {@code scale} argument 1.21.1 added to {@code LivingEntityRenderer.setupRotations}: the 1.20.1 call had none, so it is 1. */
    public static float defaultScale(float partialTick) {
        return 1.0F;
    }

    /** {@code new ClientboundAddEntityPacket(Entity)}: 1.21.1 builds it from the entity's tracker entry; a detached one is enough for the packet data. */
    public static net.minecraft.network.protocol.game.ClientboundAddEntityPacket addEntityPacket(net.minecraft.world.entity.Entity entity) {
        net.minecraft.server.level.ServerEntity tracker = new net.minecraft.server.level.ServerEntity((net.minecraft.server.level.ServerLevel) entity.level(), entity,
                entity.getType().updateInterval(), entity.getType().trackDeltas(), p -> { });
        return new net.minecraft.network.protocol.game.ClientboundAddEntityPacket(entity, tracker);
    }

    /** {@code NbtUtils.writeGameProfile}: name, id and the properties (value and signature) in the 1.20.1 layout. */
    public static CompoundTag writeGameProfile(CompoundTag tag, com.mojang.authlib.GameProfile profile) {
        if (profile.getName() != null && !profile.getName().isEmpty()) tag.putString("Name", profile.getName());
        if (profile.getId() != null) tag.putUUID("Id", profile.getId());
        if (!profile.getProperties().isEmpty()) {
            CompoundTag props = new CompoundTag();
            for (String key : profile.getProperties().keySet()) {
                ListTag list = new ListTag();
                for (com.mojang.authlib.properties.Property p : profile.getProperties().get(key)) {
                    CompoundTag e = new CompoundTag();
                    e.putString("Value", p.value());
                    if (p.hasSignature()) e.putString("Signature", p.signature());
                    list.add(e);
                }
                props.put(key, list);
            }
            tag.put("Properties", props);
        }
        return tag;
    }

    /** {@code NbtUtils.readGameProfile}: null when the tag has neither name nor id. */
    public static com.mojang.authlib.GameProfile readGameProfile(CompoundTag tag) {
        String name = tag.contains("Name", 8) ? tag.getString("Name") : "";
        java.util.UUID id = tag.hasUUID("Id") ? tag.getUUID("Id") : net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(name);
        if (name.isEmpty() && !tag.hasUUID("Id")) return null;
        com.mojang.authlib.GameProfile profile = new com.mojang.authlib.GameProfile(id, name);
        if (tag.contains("Properties", 10)) {
            CompoundTag props = tag.getCompound("Properties");
            for (String key : props.getAllKeys()) {
                for (Tag t : props.getList(key, 10)) {
                    CompoundTag e = (CompoundTag) t;
                    profile.getProperties().put(key, e.contains("Signature", 8)
                            ? new com.mojang.authlib.properties.Property(key, e.getString("Value"), e.getString("Signature"))
                            : new com.mojang.authlib.properties.Property(key, e.getString("Value")));
                }
            }
        }
        return profile;
    }

    // ------------------------------------------------------------------ ingredients (1.21.1: Ingredient is final, NBT ingredients are data component ingredients)

    /** {@code StrictNBTIngredient.of(ItemStack)}: the item and all of its data (the NBT of 1.20.1 is the custom data component here). */
    public static net.minecraft.world.item.crafting.Ingredient strictIngredient(ItemStack stack) {
        // the stack's own components (what Forge's tag was), not the item's defaults: the ingredient rebuilds its stack from the item plus these, so it
        // matches the same stacks, and an item default no codec writes (max_damage 0) stays out of the recipe JSON
        net.minecraft.core.component.DataComponentMap.Builder own = net.minecraft.core.component.DataComponentMap.builder();
        for (var e : stack.getComponentsPatch().entrySet()) {
            if (e.getValue().isPresent()) own.set((net.minecraft.core.component.DataComponentType<Object>) e.getKey(), e.getValue().get());
        }
        return net.neoforged.neoforge.common.crafting.DataComponentIngredient.of(true, own.build(), stack.getItem());
    }

    /** Argument producer for {@code super(stack)} in a subclass of the strict NBT ingredient: the custom part of {@link #strictIngredient}. */
    public static net.neoforged.neoforge.common.crafting.ICustomIngredient strictCustom(ItemStack stack) {
        return strictIngredient(stack).getCustomIngredient();
    }

    /** {@code PartialNBTIngredient.of(Item, CompoundTag)}: the item whose NBT contains the given tag. */
    public static net.minecraft.world.item.crafting.Ingredient partialIngredient(net.minecraft.world.item.Item item, CompoundTag nbt) {
        return net.neoforged.neoforge.common.crafting.DataComponentIngredient.of(false, net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(nbt), item);
    }

    public static net.minecraft.world.item.crafting.Ingredient partialIngredient(CompoundTag nbt, net.minecraft.world.level.ItemLike... items) {
        return net.neoforged.neoforge.common.crafting.DataComponentIngredient.of(false, net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(nbt), items);
    }

    /**
     * Argument producer for a mod subclass's {@code super(items, nbt)} call to Forge's {@code PartialNBTIngredient} (renamed to Ingredient): the
     * NeoForge custom ingredient 1.21.1's {@code Ingredient(ICustomIngredient)} takes, matching those items whose data contains the tag.
     */
    public static net.neoforged.neoforge.common.crafting.ICustomIngredient partialCustom(java.util.Set<net.minecraft.world.item.Item> items, CompoundTag nbt) {
        net.minecraft.world.level.ItemLike[] like = items.toArray(net.minecraft.world.level.ItemLike[]::new);
        // no tag (a stack without data): Forge's partial match of an empty tag accepted any of the items
        if (nbt == null) return net.neoforged.neoforge.common.crafting.DataComponentIngredient.of(false, net.minecraft.core.component.DataComponentPredicate.EMPTY, like).getCustomIngredient();
        return partialIngredient(nbt, like).getCustomIngredient();
    }

    // ------------------------------------------------------------------ recipe holders (1.21.1 hands out RecipeHolder: id plus recipe)

    static final ResourceLocation UNKNOWN_RECIPE = ResourceLocation.fromNamespaceAndPath("legacyconnector", "unknown");

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static net.minecraft.world.item.crafting.RecipeHolder holderOf(net.minecraft.world.item.crafting.Recipe recipe) {
        if (recipe == null) return null;
        ResourceLocation id = RecipeCompat.getId(recipe);
        return new net.minecraft.world.item.crafting.RecipeHolder(id != null ? id : UNKNOWN_RECIPE, recipe);
    }

    /** {@code RecipeManager.byType(type)}: recipe id to recipe. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Map<ResourceLocation, net.minecraft.world.item.crafting.Recipe> byType(net.minecraft.world.item.crafting.RecipeManager manager,
            net.minecraft.world.item.crafting.RecipeType type) {
        Map<ResourceLocation, net.minecraft.world.item.crafting.Recipe> out = new LinkedHashMap<>();
        for (Object o : manager.getAllRecipesFor(type)) {
            net.minecraft.world.item.crafting.RecipeHolder h = (net.minecraft.world.item.crafting.RecipeHolder) o;
            out.put(h.id(), h.value());
        }
        return out;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static java.util.Optional cachedGetRecipeFor(net.minecraft.world.item.crafting.RecipeManager.CachedCheck check, net.minecraft.world.Container container,
            net.minecraft.world.level.Level level) {
        return ((java.util.Optional<net.minecraft.world.item.crafting.RecipeHolder>) check.getRecipeFor(BridgeHelpers.input(checkType(check), container), level))
                .map(net.minecraft.world.item.crafting.RecipeHolder::value);
    }

    private static final java.util.Map<Class<?>, java.util.Optional<java.lang.reflect.Field>> CHECK_TYPE = new java.util.concurrent.ConcurrentHashMap<>();

    /** The recipe type a cached check was made for ({@code createCheck(type)} keeps it in a field of the check), or null when it holds none. */
    private static net.minecraft.world.item.crafting.RecipeType<?> checkType(Object check) {
        java.util.Optional<java.lang.reflect.Field> f = CHECK_TYPE.computeIfAbsent(check.getClass(), c -> {
            for (java.lang.reflect.Field field : c.getDeclaredFields()) {
                if (!net.minecraft.world.item.crafting.RecipeType.class.isAssignableFrom(field.getType())) continue;
                try {
                    field.setAccessible(true);
                    return java.util.Optional.of(field);
                } catch (RuntimeException e) {
                    return java.util.Optional.empty();
                }
            }
            return java.util.Optional.empty();
        });
        try {
            return f.isPresent() ? (net.minecraft.world.item.crafting.RecipeType<?>) f.get().get(check) : null;
        } catch (IllegalAccessException | RuntimeException e) {
            return null;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static net.minecraft.core.NonNullList<ItemStack> getRemainingItemsFor(net.minecraft.world.item.crafting.RecipeManager manager,
            net.minecraft.world.item.crafting.RecipeType type, net.minecraft.world.Container container, net.minecraft.world.level.Level level) {
        return manager.getRemainingItemsFor(type, BridgeHelpers.input(type, container), level);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void setRecipeUsed(net.minecraft.world.inventory.RecipeCraftingHolder holder, net.minecraft.world.item.crafting.Recipe recipe) {
        holder.setRecipeUsed(holderOf(recipe));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static boolean setRecipeUsed(net.minecraft.world.inventory.RecipeCraftingHolder holder, net.minecraft.world.level.Level level,
            net.minecraft.server.level.ServerPlayer player, net.minecraft.world.item.crafting.Recipe recipe) {
        return holder.setRecipeUsed(level, player, holderOf(recipe));
    }

    public static net.minecraft.world.item.crafting.Recipe<?> getRecipeUsed(net.minecraft.world.inventory.RecipeCraftingHolder holder) {
        net.minecraft.world.item.crafting.RecipeHolder<?> h = holder.getRecipeUsed();
        return h == null ? null : h.value();
    }

    // ------------------------------------------------------------------ small signature changes

    /** {@code new Explosion(level, source, damageSource, calculator, x, y, z, radius, fire, interaction)}: 1.21.1 also takes the particles and the sound. */
    public static net.minecraft.world.level.Explosion newExplosion(net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity source,
            net.minecraft.world.damagesource.DamageSource damage, net.minecraft.world.level.ExplosionDamageCalculator calculator, double x, double y, double z,
            float radius, boolean fire, net.minecraft.world.level.Explosion.BlockInteraction interaction) {
        return new net.minecraft.world.level.Explosion(level, source, damage, calculator, x, y, z, radius, fire, interaction,
                net.minecraft.core.particles.ParticleTypes.EXPLOSION, net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER,
                net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE);
    }

    /** {@code new Explosion(level, source, x, y, z, radius, positions)}. */
    public static net.minecraft.world.level.Explosion newExplosion(net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity source,
            double x, double y, double z, float radius, java.util.List<net.minecraft.core.BlockPos> positions) {
        return new net.minecraft.world.level.Explosion(level, source, x, y, z, radius, false,
                net.minecraft.world.level.Explosion.BlockInteraction.DESTROY_WITH_DECAY, positions);
    }

    /** {@code ItemEntity.setThrower(UUID)}: 1.21.1 takes the entity (looked up when it is loaded). */
    public static void setThrower(net.minecraft.world.entity.item.ItemEntity item, java.util.UUID uuid) {
        if (uuid == null) {
            item.setThrower((net.minecraft.world.entity.Entity) null);
            return;
        }
        net.minecraft.world.level.Level level = item.level();
        net.minecraft.world.entity.Entity thrower = level instanceof net.minecraft.server.level.ServerLevel sl ? sl.getEntity(uuid) : level.getPlayerByUUID(uuid);
        if (thrower != null) item.setThrower(thrower);
    }

    /** {@code new BlockSetType(name, canOpenByHand, sounds...)}: the flags 1.21.1 added take the vanilla wooden defaults. */
    public static net.minecraft.world.level.block.state.properties.BlockSetType newBlockSetType(String name, boolean canOpenByHand,
            net.minecraft.world.level.block.SoundType soundType, net.minecraft.sounds.SoundEvent doorClose, net.minecraft.sounds.SoundEvent doorOpen,
            net.minecraft.sounds.SoundEvent trapdoorClose, net.minecraft.sounds.SoundEvent trapdoorOpen, net.minecraft.sounds.SoundEvent plateOff,
            net.minecraft.sounds.SoundEvent plateOn, net.minecraft.sounds.SoundEvent buttonOff, net.minecraft.sounds.SoundEvent buttonOn) {
        return new net.minecraft.world.level.block.state.properties.BlockSetType(name, canOpenByHand, canOpenByHand, true,
                net.minecraft.world.level.block.state.properties.BlockSetType.PressurePlateSensitivity.EVERYTHING, soundType, doorClose, doorOpen,
                trapdoorClose, trapdoorOpen, plateOff, plateOn, buttonOff, buttonOn);
    }

    /**
     * {@code new PaintingVariant(width, height)}: 1.20.1 drew {@code textures/painting/<id path>.png} of the registered id, which is 1.21.1's asset id. Made by a
     * deferred register's supplier, the id is that entry's; otherwise unknown, so the vanilla placeholder. The asset id also keeps variants apart: 1.21.1's
     * variant is a record compared by value, and every same-size placeholder was equal (a map keyed by the mod's variants failed with "Duplicate key").
     */
    public static net.minecraft.world.entity.decoration.PaintingVariant newPaintingVariant(int width, int height) {
        ResourceLocation id = legacyconnector.v1_20_1.ForgeApi1201.supplyingId(net.minecraft.core.registries.Registries.PAINTING_VARIANT);
        return new net.minecraft.world.entity.decoration.PaintingVariant(paintingBlocks(width), paintingBlocks(height),
                id != null ? id : ResourceLocation.withDefaultNamespace("kebab"));
    }

    /**
     * Until 1.20.4 a painting's size was in pixels (a 2x1 painting was 32 x 16); 1.21.1 counts blocks (1 to 16, checked when the variant is written as
     * data, which failed for every mod painting). A size that is no whole number of blocks rounds up.
     */
    static int paintingBlocks(int pixels) {
        return Math.max(1, Math.min(16, (pixels + 15) / 16));
    }

    /** {@code PaintingVariant.getWidth()}: in pixels, as the legacy renderer and placement code computed with it. */
    public static int paintingWidth(net.minecraft.world.entity.decoration.PaintingVariant variant) {
        return variant.width() * 16;
    }

    /** {@code PaintingVariant.getHeight()}: in pixels. */
    public static int paintingHeight(net.minecraft.world.entity.decoration.PaintingVariant variant) {
        return variant.height() * 16;
    }

    /** {@code new BannerPattern(hashname)}: the asset id is the hash name in the layer's namespace. */
    public static net.minecraft.world.level.block.entity.BannerPattern newBannerPattern(String hashName) {
        return new net.minecraft.world.level.block.entity.BannerPattern(ResourceLocation.fromNamespaceAndPath("legacyconnector", hashName),
                "block.legacyconnector.banner." + hashName);
    }

    /** The 1.20.1 names of the rarities declared to NeoForge's enum extender (their constant names there are {@code <MODID>_<NAME>}). */
    private static final java.util.Map<net.minecraft.world.item.Rarity, String> LEGACY_RARITY_NAMES = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * {@code Rarity.create(name, color)}: the constant the jar declared to NeoForge's enum extender (see {@link EnumBind}), given Forge's colour and
     * style (the text colour); a rarity whose name was not a constant falls back to the nearest vanilla one, reported.
     */
    public static net.minecraft.world.item.Rarity createRarity(String name, net.minecraft.ChatFormatting color) {
        net.minecraft.world.item.Rarity declared = EnumBind.declared(net.minecraft.world.item.Rarity.class, name);
        if (declared != null) {
            EnumBind.set(declared, "color", color);
            EnumBind.set(declared, "styleModifier", (java.util.function.UnaryOperator<net.minecraft.network.chat.Style>) style -> style.withColor(color));
            LEGACY_RARITY_NAMES.put(declared, name);
            return declared;
        }
        return EnumBind.undeclared(net.minecraft.world.item.Rarity.class, name, nearestRarity(color));
    }

    /** {@code rarity.name()} / {@code toString()}: a declared rarity answers its 1.20.1 name, which mods build registry names from. */
    public static String rarityName(net.minecraft.world.item.Rarity rarity) {
        String legacy = LEGACY_RARITY_NAMES.get(rarity);
        return legacy != null ? legacy : rarity.name();
    }

    private static net.minecraft.world.item.Rarity nearestRarity(net.minecraft.ChatFormatting color) {
        return switch (color) {
            case AQUA, BLUE, DARK_AQUA, DARK_BLUE -> net.minecraft.world.item.Rarity.RARE;
            case LIGHT_PURPLE, DARK_PURPLE, RED, DARK_RED -> net.minecraft.world.item.Rarity.EPIC;
            case YELLOW, GOLD, GREEN, DARK_GREEN -> net.minecraft.world.item.Rarity.UNCOMMON;
            default -> net.minecraft.world.item.Rarity.COMMON;
        };
    }

    /** {@code LootTableReference.lootTableReference(ResourceLocation)}: 1.21.1 names loot tables by resource key ({@code NestedLootTable}). */
    public static net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer.Builder<?> lootTableReference(ResourceLocation id) {
        return net.minecraft.world.level.storage.loot.entries.NestedLootTable.lootTableReference(
                net.minecraft.resources.ResourceKey.create(Registries.LOOT_TABLE, id));
    }

    /** Registration-time type constructors that took a {@code Codec} (trunk placers, tree decorators): 1.21.1 wants the map form. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static com.mojang.serialization.MapCodec mapCodec(com.mojang.serialization.Codec codec) {
        return com.mojang.serialization.MapCodec.assumeMapUnsafe(codec);
    }

    /** {@code Codec.dispatch*}'s subtype codec function: 1.20.1 returned a {@code Codec}, 1.21.1 wants the {@code MapCodec} (same erased descriptor). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static java.util.function.Function mapCodecs(java.util.function.Function codecs) {
        return k -> toMapCodec(codecs.apply(k));
    }

    /** {@code Codec.partialDispatch}'s subtype function: a {@code DataResult} of the subtype's codec, a {@code MapCodec} in 1.21.1 (same erased descriptor). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static java.util.function.Function mapCodecResults(java.util.function.Function codecs) {
        return k -> {
            Object r = codecs.apply(k);
            return r instanceof com.mojang.serialization.DataResult d ? d.map(RoundCompat::toMapCodec) : r;
        };
    }

    @SuppressWarnings({"rawtypes"})
    private static Object toMapCodec(Object c) {
        if (c instanceof com.mojang.serialization.MapCodec) return c;
        if (c instanceof com.mojang.serialization.MapCodec.MapCodecCodec<?> m) return m.codec();
        if (c instanceof com.mojang.serialization.Codec cc) return com.mojang.serialization.MapCodec.assumeMapUnsafe(cc);
        return c;
    }

    /** {@code new SmithingTemplateItem(5 components, 2 icon lists)}: 1.21.1 only adds the (empty) feature flag varargs. */
    public static net.minecraft.world.item.SmithingTemplateItem newSmithingTemplate(net.minecraft.network.chat.Component a, net.minecraft.network.chat.Component b,
            net.minecraft.network.chat.Component c, net.minecraft.network.chat.Component d, net.minecraft.network.chat.Component e,
            java.util.List<ResourceLocation> base, java.util.List<ResourceLocation> additions) {
        return new net.minecraft.world.item.SmithingTemplateItem(a, b, c, d, e, base, additions);
    }

    /** {@code new ServerGamePacketListenerImpl(server, connection, player)}: 1.21.1 also takes the listener cookie. */
    public static net.minecraft.server.network.ServerGamePacketListenerImpl newGameListener(net.minecraft.server.MinecraftServer server,
            net.minecraft.network.Connection connection, net.minecraft.server.level.ServerPlayer player) {
        return new net.minecraft.server.network.ServerGamePacketListenerImpl(server, connection, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false));
    }

    /**
     * {@code TextColor.parseColor(String)}: a {@code DataResult} now; null for text that is no colour, as before. 1.20.1 and older took any hex number
     * after {@code #} (a mod's data with {@code "#6238757"}, seven digits); 1.21.1 refuses one above {@code 0xFFFFFF}: such a value is taken as before.
     */
    public static net.minecraft.network.chat.TextColor parseColor(String text) {
        net.minecraft.network.chat.TextColor color = net.minecraft.network.chat.TextColor.parseColor(text).result().orElse(null);
        if (color == null && text != null && text.startsWith("#")) {
            try {
                color = net.minecraft.network.chat.TextColor.fromRgb(Integer.parseInt(text.substring(1), 16));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return color;
    }

    /** {@code EntityType.updateCustomEntityTag(level, player, entity, tag)}: the tag is custom data now. */
    public static void updateCustomEntityTag(net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.Entity entity, CompoundTag tag) {
        net.minecraft.world.entity.EntityType.updateCustomEntityTag(level, player, entity, net.minecraft.world.item.component.CustomData.of(tag));
    }

    /** {@code GoalSelector.getRunningGoals()}. */
    public static java.util.stream.Stream<net.minecraft.world.entity.ai.goal.WrappedGoal> getRunningGoals(net.minecraft.world.entity.ai.goal.GoalSelector selector) {
        return selector.getAvailableGoals().stream().filter(net.minecraft.world.entity.ai.goal.WrappedGoal::isRunning);
    }

    /** {@code EnchantedBookItem.addEnchantment(book, instance)}: stored enchantments, keeping the higher level. */
    public static void addBookEnchantment(ItemStack book, EnchantmentInstance instance) {
        var stored = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                book.getOrDefault(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS, net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY));
        stored.upgrade(instance.enchantment, instance.level);
        book.set(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
    }

    /** {@code SkullBlockEntity.updateGameprofile(profile, callback)}: fetched through the profile cache by id, answering the given profile when none is found. */
    public static void updateGameprofile(com.mojang.authlib.GameProfile profile, java.util.function.Consumer<com.mojang.authlib.GameProfile> callback) {
        if (profile == null || profile.getId() == null) {
            callback.accept(profile);
            return;
        }
        net.minecraft.world.level.block.entity.SkullBlockEntity.fetchGameProfile(profile.getId())
                .thenAccept(found -> callback.accept(found.orElse(profile)));
    }

    // ---- loot, spawning, capabilities, arrows ----

    /** {@code LootContext.Builder.create(ResourceLocation)}: the random sequence is optional now. */
    public static net.minecraft.world.level.storage.loot.LootContext createLootContext(net.minecraft.world.level.storage.loot.LootContext.Builder builder, ResourceLocation sequence) {
        return builder.create(java.util.Optional.ofNullable(sequence));
    }

    /** {@code ItemStack.areCapsCompatible(provider)}: capabilities are not attached to stacks here, so two stacks always agree. */
    public static boolean areCapsCompatible(ItemStack stack, Object other) {
        return true;
    }

    /** {@code NaturalSpawner.isSpawnPositionOk(type, level, pos, entityType)}: a method of the placement type now. */
    public static boolean isSpawnPositionOk(net.minecraft.world.entity.SpawnPlacementType type, net.minecraft.world.level.LevelReader level,
            net.minecraft.core.BlockPos pos, net.minecraft.world.entity.EntityType<?> entityType) {
        return type.isSpawnPositionOk(level, pos, entityType);
    }

    /** {@code ForgeEventFactory.onFinalizeSpawn(mob, level, difficulty, reason, data, tag)}: the tag moved into the spawn data of the mob. */
    public static net.minecraft.world.entity.SpawnGroupData onFinalizeSpawn(net.minecraft.world.entity.Mob mob, net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty, net.minecraft.world.entity.MobSpawnType reason, net.minecraft.world.entity.SpawnGroupData data,
            CompoundTag tag) {
        return net.neoforged.neoforge.event.EventHooks.finalizeMobSpawn(mob, level, difficulty, reason, data);
    }

    public static ItemStack noStack(net.minecraft.world.entity.projectile.AbstractArrow arrow) {
        return ItemStack.EMPTY;
    }

    // ---- advancement predicates ----

    /** {@code MinMaxBounds.Doubles.fromJson(element)}: the codec decodes it now; no element is "any". */
    public static net.minecraft.advancements.critereon.MinMaxBounds.Doubles doublesFromJson(com.google.gson.JsonElement json) {
        if (json == null || json.isJsonNull()) return net.minecraft.advancements.critereon.MinMaxBounds.Doubles.ANY;
        return net.minecraft.advancements.critereon.MinMaxBounds.Doubles.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow(com.google.gson.JsonSyntaxException::new);
    }

    public static net.minecraft.advancements.critereon.MinMaxBounds.Ints intsFromJson(com.google.gson.JsonElement json) {
        if (json == null || json.isJsonNull()) return net.minecraft.advancements.critereon.MinMaxBounds.Ints.ANY;
        return net.minecraft.advancements.critereon.MinMaxBounds.Ints.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow(com.google.gson.JsonSyntaxException::new);
    }


    /** {@code new EnchantmentPredicate(enchantment, levels)}: a set of enchantments in 1.21.1. */
    public static net.minecraft.advancements.critereon.EnchantmentPredicate newEnchantmentPredicate(LegacyEnchantment enchantment,
            net.minecraft.advancements.critereon.MinMaxBounds.Ints levels) {
        // by key, resolved where the predicate is used: a predicate built while no world exists (a static of the mod) held a holder of no live registry
        net.minecraft.resources.ResourceLocation id = enchantment == null ? null : enchantment.wrappedId();
        if (id == null && enchantment != null) id = LegacyEnchantments.idOf(enchantment);
        if (id != null) {
            return new net.minecraft.advancements.critereon.EnchantmentPredicate(java.util.Optional.of(new LiveKeyHolderSet<>(
                    net.minecraft.core.registries.Registries.ENCHANTMENT,
                    java.util.List.of(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT, id)))), levels);
        }
        return new net.minecraft.advancements.critereon.EnchantmentPredicate(
                java.util.Optional.of(net.minecraft.core.HolderSet.direct(HolderCompat.holder(enchantment))), levels);
    }

    /** {@code ItemPredicate.Builder.hasEnchantment(predicate)}: a sub predicate on the item's enchantments. */
    public static net.minecraft.advancements.critereon.ItemPredicate.Builder hasEnchantment(net.minecraft.advancements.critereon.ItemPredicate.Builder builder,
            net.minecraft.advancements.critereon.EnchantmentPredicate predicate) {
        return builder.withSubPredicate(net.minecraft.advancements.critereon.ItemSubPredicates.ENCHANTMENTS,
                net.minecraft.advancements.critereon.ItemEnchantmentsPredicate.enchantments(java.util.List.of(predicate)));
    }

    /** {@code CraftingBookCategory.CODEC} is typed as the plain codec now (the object is still the enum codec). */
    @SuppressWarnings("rawtypes")
    public static net.minecraft.util.StringRepresentable.EnumCodec craftingCategoryCodec(com.mojang.serialization.Codec codec) {
        return (net.minecraft.util.StringRepresentable.EnumCodec) codec;
    }

    // ---- text, saved data, brewing, small queries ----

    @SuppressWarnings("unchecked")
    public static <T extends net.minecraft.world.level.saveddata.SavedData> T getSavedData(net.minecraft.world.level.storage.DimensionDataStorage storage,
            java.util.function.Function<CompoundTag, T> loader, String name) {
        return storage.get(new net.minecraft.world.level.saveddata.SavedData.Factory<>(() -> {
            throw new IllegalStateException("saved data " + name + " is only read here");
        }, (tag, provider) -> {
            MigrateContext.remember(provider);
            return loader.apply(tag);
        }, null), legacyconnector.v1_20_1.ForgeApi1201.isolatedSavedDataName(loader, name));
    }

    public static void saveSavedData(net.minecraft.world.level.saveddata.SavedData data, java.io.File file) {
        data.save(file, MigrateContext.provider());
    }

    public static net.minecraft.network.chat.MutableComponent fromJsonLenient(String json) {
        return net.minecraft.network.chat.Component.Serializer.fromJsonLenient(json, MigrateContext.provider());
    }

    public static String toStableJson(net.minecraft.network.chat.Component component) {
        return net.minecraft.network.chat.Component.Serializer.toJson(component, MigrateContext.provider());
    }

    public static com.google.gson.JsonElement toJsonTree(net.minecraft.network.chat.Component component) {
        return com.google.gson.JsonParser.parseString(net.minecraft.network.chat.Component.Serializer.toJson(component, MigrateContext.provider()));
    }

    /** {@code FoodProperties.isMeat()}: the flag is gone (wolves ask the item tag), so no food answers true here. */
    public static boolean isMeat(net.minecraft.world.food.FoodProperties food) {
        return false;
    }

    /** {@code PotionBrewing.addMix(from, ingredient, to)} (static in 1.20.1): kept by {@link LegacyBrewing} and replayed when NeoForge asks for brewing recipes. */
    public static void addPotionMix(net.minecraft.world.item.alchemy.Potion from, net.minecraft.world.item.Item ingredient, net.minecraft.world.item.alchemy.Potion to) {
        LegacyBrewing.addPotionMix(from, ingredient, to);
    }

    // ---- argument producers for in-place constructor rewrites (=args rows; usable in super(...) calls) ----

    public static net.minecraft.world.phys.Vec3 vec3(double x, double y, double z) {
        return new net.minecraft.world.phys.Vec3(x, y, z);
    }

    public static net.minecraft.util.ColorRGBA colorRgba(int color) {
        return new net.minecraft.util.ColorRGBA(color);
    }

    public static net.minecraft.core.particles.ParticleOptions explosionParticle(net.minecraft.world.level.Level level) {
        return net.minecraft.core.particles.ParticleTypes.EXPLOSION;
    }

    public static net.minecraft.core.particles.ParticleOptions emitterParticle(net.minecraft.world.level.Level level) {
        return net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER;
    }

    public static Holder<net.minecraft.sounds.SoundEvent> explodeSound(net.minecraft.world.level.Level level) {
        return net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE;
    }

    public static boolean noFire(net.minecraft.world.level.Level level) {
        return false;
    }

    public static net.minecraft.world.level.Explosion.BlockInteraction decay(net.minecraft.world.level.Level level) {
        return net.minecraft.world.level.Explosion.BlockInteraction.DESTROY_WITH_DECAY;
    }

    public static net.minecraft.server.network.CommonListenerCookie cookie(net.minecraft.server.level.ServerPlayer player) {
        return net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false);
    }

    /** {@code Rarity.create(name, styleModifier)}: the declared constant with the mod's style modifier (Forge's colour for it: black), as on Forge. */
    public static net.minecraft.world.item.Rarity createRarityStyled(String name, java.util.function.UnaryOperator<net.minecraft.network.chat.Style> modifier) {
        net.minecraft.world.item.Rarity declared = EnumBind.declared(net.minecraft.world.item.Rarity.class, name);
        if (declared != null) {
            EnumBind.set(declared, "color", net.minecraft.ChatFormatting.BLACK);
            EnumBind.set(declared, "styleModifier", modifier);
            return declared;
        }
        net.minecraft.network.chat.TextColor color = modifier.apply(net.minecraft.network.chat.Style.EMPTY).getColor();
        net.minecraft.ChatFormatting nearest = net.minecraft.ChatFormatting.WHITE;
        if (color != null) {
            int best = Integer.MAX_VALUE;
            for (net.minecraft.ChatFormatting f : net.minecraft.ChatFormatting.values()) {
                if (!f.isColor() || f.getColor() == null) continue;
                int d = Math.abs(((color.getValue() >> 16) & 255) - ((f.getColor() >> 16) & 255)) + Math.abs(((color.getValue() >> 8) & 255) - ((f.getColor() >> 8) & 255))
                        + Math.abs((color.getValue() & 255) - (f.getColor() & 255));
                if (d < best) {
                    best = d;
                    nearest = f;
                }
            }
        }
        return EnumBind.undeclared(net.minecraft.world.item.Rarity.class, name, nearestRarity(nearest));
    }

    // ---- Forge enum extension ({@code Enum.create(...)}): the constants the jar declared to NeoForge's enum extender, given the mod's arguments
    // (EnumBind); without a declaration (a computed name) the nearest vanilla constant stands in, reported as an error ----

    /** {@code MobCategory.create(name, key, max, friendly, persistent, despawn)}: the declared category with the mod's serialized name, cap and rules. */
    public static net.minecraft.world.entity.MobCategory createMobCategory(String name, String key, int max, boolean friendly, boolean persistent, int despawn) {
        net.minecraft.world.entity.MobCategory declared = EnumBind.declared(net.minecraft.world.entity.MobCategory.class, name);
        if (declared != null) {
            EnumBind.set(declared, "name", key);
            EnumBind.set(declared, "max", max);
            EnumBind.set(declared, "isFriendly", friendly);
            EnumBind.set(declared, "isPersistent", persistent);
            EnumBind.set(declared, "despawnDistance", despawn);
            return declared;
        }
        return EnumBind.undeclared(net.minecraft.world.entity.MobCategory.class, name,
                friendly ? (persistent ? net.minecraft.world.entity.MobCategory.CREATURE : net.minecraft.world.entity.MobCategory.AMBIENT)
                        : net.minecraft.world.entity.MobCategory.MONSTER);
    }

    /** {@code SpawnPlacements.Type}-style custom placement: a placement type that asks the predicate. */
    public static net.minecraft.world.entity.SpawnPlacementType createSpawnPlacementType(String name,
            net.neoforged.neoforge.common.util.TriPredicate<net.minecraft.world.level.LevelReader, net.minecraft.core.BlockPos, net.minecraft.world.entity.EntityType<?>> predicate) {
        net.minecraft.world.entity.SpawnPlacementType type = predicate::test;
        CUSTOM_PLACEMENTS.put(name, type);
        return type;
    }

    /** Placement types made with {@code SpawnPlacements.Type.create(name, ...)}: {@code Type.valueOf(name)} finds them again. */
    static final java.util.Map<String, net.minecraft.world.entity.SpawnPlacementType> CUSTOM_PLACEMENTS = new java.util.concurrent.ConcurrentHashMap<>();

    /** {@code Raid.RaiderType.create(name, type, waveCounts)}: the declared raider type with the mod's entity type and wave counts. */
    @SuppressWarnings("unchecked")
    public static net.minecraft.world.entity.raid.Raid.RaiderType createRaiderType(String name, net.minecraft.world.entity.EntityType<?> type, int[] counts) {
        net.minecraft.world.entity.raid.Raid.RaiderType declared = EnumBind.declared(net.minecraft.world.entity.raid.Raid.RaiderType.class, name);
        if (declared != null) {
            EnumBind.set(declared, "entityType", type);
            EnumBind.set(declared, "entityTypeSupplier", (java.util.function.Supplier<net.minecraft.world.entity.EntityType<?>>) () -> type);
            EnumBind.set(declared, "spawnsPerWaveBeforeBonus", counts);
            return declared;
        }
        return EnumBind.undeclared(net.minecraft.world.entity.raid.Raid.RaiderType.class, name, net.minecraft.world.entity.raid.Raid.RaiderType.VINDICATOR);
    }

    /** {@code PathType.create(name, malus)} ({@code BlockPathTypes} in 1.20.1): the declared path type with the mod's malus. */
    public static net.minecraft.world.level.pathfinder.PathType createPathType(String name, float malus) {
        // NeoForge 1.21.1 does not let PathType be extended (no enum extension, no other hook for a new path type): the vanilla type that stands for
        // "some other block" with the same default malus, so a mob without its own malus for it paths around it as the mod's type made it do
        net.minecraft.world.level.pathfinder.PathType standIn = PATH_STAND_INS.get(malus);
        if (standIn == null) {
            standIn = net.minecraft.world.level.pathfinder.PathType.OPEN;
            for (var t : net.minecraft.world.level.pathfinder.PathType.values()) {
                if (Math.abs(t.getMalus() - malus) < Math.abs(standIn.getMalus() - malus)) standIn = t;
            }
        }
        if (PATH_WARNED.add(name)) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.20.1").warn("Path type {} (malus {}) cannot be added in NeoForge 1.21.1; {} (malus {}) stands in for it",
                    name, malus, standIn, standIn.getMalus());
        }
        return standIn;
    }

    /** The vanilla path types that mean "another kind of block" for each default malus (BREACH, DAMAGE_FIRE: the only ones with theirs). */
    private static final java.util.Map<Float, net.minecraft.world.level.pathfinder.PathType> PATH_STAND_INS = java.util.Map.of(
            -1.0F, net.minecraft.world.level.pathfinder.PathType.DAMAGE_OTHER,
            0.0F, net.minecraft.world.level.pathfinder.PathType.OPEN,
            4.0F, net.minecraft.world.level.pathfinder.PathType.BREACH,
            8.0F, net.minecraft.world.level.pathfinder.PathType.DANGER_OTHER,
            16.0F, net.minecraft.world.level.pathfinder.PathType.DAMAGE_FIRE);
    private static final java.util.Set<String> PATH_WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * {@code GrassColorModifier.create(constantName, serializedName, modifier)}: the declared modifier with the mod's serialized name (biome files name it)
     * and its colour function, which {@code modifyColor} calls.
     */
    public static net.minecraft.world.level.biome.BiomeSpecialEffects.GrassColorModifier createGrassColorModifier(String name, String serializedName,
            net.minecraft.world.level.biome.BiomeSpecialEffects.GrassColorModifier.ColorModifier modifier) {
        var declared = EnumBind.declared(net.minecraft.world.level.biome.BiomeSpecialEffects.GrassColorModifier.class, name);
        if (declared != null) {
            EnumBind.set(declared, "name", serializedName);
            EnumBind.set(declared, "delegate", modifier);
            return declared;
        }
        return EnumBind.undeclared(net.minecraft.world.level.biome.BiomeSpecialEffects.GrassColorModifier.class, name,
                net.minecraft.world.level.biome.BiomeSpecialEffects.GrassColorModifier.NONE);
    }

    /** {@code ItemDisplayContext.create(name, serializedName, fallback)}: the declared context with the mod's id and fallback (models without it use the fallback's transform). */
    public static net.minecraft.world.item.ItemDisplayContext createDisplayContext(String name, ResourceLocation id, net.minecraft.world.item.ItemDisplayContext parent) {
        net.minecraft.world.item.ItemDisplayContext declared = EnumBind.declared(net.minecraft.world.item.ItemDisplayContext.class, name);
        if (declared != null) {
            EnumBind.set(declared, "name", id.toString());
            EnumBind.set(declared, "fallback", (java.util.function.Supplier<net.minecraft.world.item.ItemDisplayContext>) () -> parent);
            // Forge 1.20.1 listed a created context under its id (model transforms and data name it): the legacy registry lists it too
            legacyconnector.v1_20_1.net.minecraftforge.registries.DisplayContextRegistry1201.created(declared);
            return declared;
        }
        return EnumBind.undeclared(net.minecraft.world.item.ItemDisplayContext.class, name, parent != null ? parent : net.minecraft.world.item.ItemDisplayContext.NONE);
    }

    /** The (empty) feature flag varargs of a constructor 1.21.1 gave one (the constructor call keeps its other arguments). */
    public static net.minecraft.world.flag.FeatureFlag[] noFlagsOf(net.minecraft.network.chat.Component ignored) {
        return new net.minecraft.world.flag.FeatureFlag[0];
    }

    /** The (empty) feature flag varargs 1.21.1 added to {@code SmithingTemplateItem.createArmorTrimTemplate}. */
    public static net.minecraft.world.flag.FeatureFlag[] noFlags(ResourceLocation ignored) {
        return new net.minecraft.world.flag.FeatureFlag[0];
    }

    /** {@code new SimpleCookingSerializer(baker, cookingTime)}: the factory of 1.21.1 has no id; the recipe is made with the unknown id. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.world.item.crafting.SimpleCookingSerializer newCookingSerializer(LegacyCookieBaker baker, int cookingTime) {
        return new net.minecraft.world.item.crafting.SimpleCookingSerializer(
                (net.minecraft.world.item.crafting.AbstractCookingRecipe.Factory) (group, category, ingredient, result, xp, time) ->
                        baker.create(UNKNOWN_RECIPE, (String) group, (net.minecraft.world.item.crafting.CookingBookCategory) category,
                                (net.minecraft.world.item.crafting.Ingredient) ingredient, (ItemStack) result, (Float) xp, (Integer) time), cookingTime);
    }

    /** {@code BlockParticleOption.codec(type)}: a {@code MapCodec} now; the 1.20.1 form is the plain codec of it. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static com.mojang.serialization.Codec blockParticleCodec(net.minecraft.core.particles.ParticleType type) {
        return net.minecraft.core.particles.BlockParticleOption.codec(type).codec();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static com.mojang.serialization.Codec itemParticleCodec(net.minecraft.core.particles.ParticleType type) {
        return net.minecraft.core.particles.ItemParticleOption.codec(type).codec();
    }

    /** {@code BlockParticleOption.DESERIALIZER}: the field is gone; particle types drop their deserializer on construction anyway. */
    public static LegacyParticleDeserializer noParticleDeserializer() {
        return null;
    }

    /** {@code Frog.getVariant()} is a holder now. */
    public static net.minecraft.world.entity.animal.FrogVariant frogVariant(net.minecraft.world.entity.animal.frog.Frog frog) {
        return frog.getVariant().value();
    }

    /** {@code AreaEffectCloud.setFixedColor(int)}: the colour is part of the potion contents. */
    public static void setFixedColor(net.minecraft.world.entity.AreaEffectCloud cloud, int color) {
        cloud.setPotionContents(new net.minecraft.world.item.alchemy.PotionContents(java.util.Optional.empty(), java.util.Optional.of(color), java.util.List.of()));
    }

    /** {@code new EntityDimensions(width, height, fixed)}: the constructor is private now, the factories make the same sizes. */
    public static net.minecraft.world.entity.EntityDimensions newEntityDimensions(float width, float height, boolean fixed) {
        return fixed ? net.minecraft.world.entity.EntityDimensions.fixed(width, height) : net.minecraft.world.entity.EntityDimensions.scalable(width, height);
    }

    /** {@code new SimpleCraftingRecipeSerializer(factory)}: the 1.21.1 factory takes the category only. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer newCraftingSerializer(LegacyCraftingFactory factory) {
        return new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer(
                (net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer.Factory) category ->
                        factory.create(UNKNOWN_RECIPE, (net.minecraft.world.item.crafting.CraftingBookCategory) category));
    }

    /** {@code LootItemConditions.orConditions(predicates)}: true when any predicate is. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.function.Predicate orConditions(java.util.function.Predicate[] predicates) {
        return t -> {
            for (java.util.function.Predicate p : predicates) if (p.test(t)) return true;
            return false;
        };
    }

    /** {@code LootItemConditions.andConditions(predicates)}: true when all predicates are. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static java.util.function.Predicate andConditions(java.util.function.Predicate[] predicates) {
        return t -> {
            for (java.util.function.Predicate p : predicates) if (!p.test(t)) return false;
            return true;
        };
    }

    // ---- food and tempt ingredients of animals (static fields in 1.20.1; tags and lists inside the entities now) ----

    private static net.minecraft.world.item.crafting.Ingredient ingredient(net.minecraft.world.level.ItemLike... items) {
        return net.minecraft.world.item.crafting.Ingredient.of(items);
    }

    public static net.minecraft.world.item.crafting.Ingredient chickenFood() {
        return ingredient(net.minecraft.world.item.Items.WHEAT_SEEDS, net.minecraft.world.item.Items.MELON_SEEDS, net.minecraft.world.item.Items.PUMPKIN_SEEDS,
                net.minecraft.world.item.Items.BEETROOT_SEEDS, net.minecraft.world.item.Items.TORCHFLOWER_SEEDS, net.minecraft.world.item.Items.PITCHER_POD);
    }

    /** {@code Parrot.TAME_FOOD}: a set mods add their seeds to; 1.21.1 reads the item tag instead, so additions have no effect. */
    public static java.util.Set<net.minecraft.world.item.Item> parrotTameFood() {
        return new java.util.HashSet<>(java.util.List.of(net.minecraft.world.item.Items.WHEAT_SEEDS, net.minecraft.world.item.Items.MELON_SEEDS,
                net.minecraft.world.item.Items.PUMPKIN_SEEDS, net.minecraft.world.item.Items.BEETROOT_SEEDS, net.minecraft.world.item.Items.TORCHFLOWER_SEEDS,
                net.minecraft.world.item.Items.PITCHER_POD));
    }

    public static net.minecraft.world.item.crafting.Ingredient catTempt() {
        return ingredient(net.minecraft.world.item.Items.COD, net.minecraft.world.item.Items.SALMON);
    }

    public static net.minecraft.world.item.crafting.Ingredient pigFood() {
        return ingredient(net.minecraft.world.item.Items.CARROT, net.minecraft.world.item.Items.POTATO, net.minecraft.world.item.Items.BEETROOT);
    }

    public static net.minecraft.world.item.crafting.Ingredient horseFood() {
        return ingredient(net.minecraft.world.item.Items.WHEAT, net.minecraft.world.item.Items.SUGAR, net.minecraft.world.level.block.Blocks.HAY_BLOCK,
                net.minecraft.world.item.Items.APPLE, net.minecraft.world.item.Items.GOLDEN_CARROT, net.minecraft.world.item.Items.GOLDEN_APPLE,
                net.minecraft.world.item.Items.ENCHANTED_GOLDEN_APPLE);
    }

    public static net.minecraft.world.item.crafting.Ingredient striderFood() {
        return ingredient(net.minecraft.world.item.Items.WARPED_FUNGUS);
    }

    public static net.minecraft.world.item.crafting.Ingredient striderTempt() {
        return ingredient(net.minecraft.world.item.Items.WARPED_FUNGUS, net.minecraft.world.item.Items.WARPED_FUNGUS_ON_A_STICK);
    }

    // ---- Architectury 9's interface-injected members of registry objects (added by its mixins to the 1.20.1 classes) ----

    public static ResourceLocation archRegistryName(net.minecraft.world.entity.EntityType<?> type) {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type);
    }

    public static ResourceLocation archRegistryName(net.minecraft.world.level.material.Fluid fluid) {
        return net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid);
    }

    public static ResourceLocation archRegistryName(net.minecraft.world.item.Item item) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
    }

    public static ResourceLocation archRegistryName(net.minecraft.world.level.block.Block block) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
    }

    public static net.minecraft.world.level.material.Fluid archGetFluid(net.minecraft.world.item.BucketItem bucket) {
        return bucket.content;
    }

    /** {@code Item.Properties.arch$tab(...)}: the creative tab is chosen by the tab's own contents event here; the properties are returned unchanged. */
    public static net.minecraft.world.item.Item.Properties archTab(net.minecraft.world.item.Item.Properties properties, Object tab) {
        return properties;
    }

    /** {@code SynchedEntityData.hasItem(accessor)} (gone in 1.21.1): whether the entity has data for the accessor. */
    public static boolean hasItem(net.minecraft.network.syncher.SynchedEntityData data, net.minecraft.network.syncher.EntityDataAccessor<?> accessor) {
        try {
            data.get(accessor);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** {@code EntityDataSerializer.simpleEnum(Class)}: an enum value written by ordinal. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.network.syncher.EntityDataSerializer simpleEnum(Class enumClass) {
        return net.minecraft.network.syncher.EntityDataSerializer.forValueType(net.minecraft.network.codec.StreamCodec.<net.minecraft.network.RegistryFriendlyByteBuf, Enum>of(
                (buf, value) -> buf.writeEnum(value), buf -> buf.readEnum(enumClass)));
    }

    /** {@code EntityDataSerializer.simple(writer, reader)}. */
    public static <T> net.minecraft.network.syncher.EntityDataSerializer<T> simpleSerializer(
            net.minecraft.network.codec.StreamEncoder<net.minecraft.network.FriendlyByteBuf, T> writer,
            net.minecraft.network.codec.StreamDecoder<net.minecraft.network.FriendlyByteBuf, T> reader) {
        return net.minecraft.network.syncher.EntityDataSerializer.forValueType(net.minecraft.network.codec.StreamCodec.<net.minecraft.network.RegistryFriendlyByteBuf, T>of(
                (buf, value) -> writer.encode(buf, value), buf -> reader.decode(buf)));
    }

    /** {@code EntityDataSerializer.optional(writer, reader)} of 1.20.1: an optional value written as a presence flag and the value. */
    public static <T> net.minecraft.network.syncher.EntityDataSerializer<java.util.Optional<T>> optionalSerializer(
            net.minecraft.network.codec.StreamEncoder<net.minecraft.network.FriendlyByteBuf, T> writer,
            net.minecraft.network.codec.StreamDecoder<net.minecraft.network.FriendlyByteBuf, T> reader) {
        return net.minecraft.network.syncher.EntityDataSerializer.forValueType(net.minecraft.network.codec.StreamCodec.<net.minecraft.network.RegistryFriendlyByteBuf, java.util.Optional<T>>of(
                (buf, value) -> {
                    buf.writeBoolean(value.isPresent());
                    value.ifPresent(v -> writer.encode(buf, v));
                }, buf -> buf.readBoolean() ? java.util.Optional.of(reader.decode(buf)) : java.util.Optional.empty()));
    }

    /** {@code ComponentContents.EMPTY} moved to {@code PlainTextContents.EMPTY}. */
    public static net.minecraft.network.chat.ComponentContents emptyContents() {
        return net.minecraft.network.chat.contents.PlainTextContents.EMPTY;
    }

    // ------------------------------------------------------------------ blocks and entities (signatures that lost or gained arguments)

    /** The constant {@code true}, as an argument built from an old one (1.21.1 methods that gained an {@code includeSideEffects} flag). */
    public static boolean yes(boolean ignored) {
        return true;
    }

    /** {@code TamableAnimal.setTame(boolean)}: 1.21.1 adds the side effects flag (the 1.20.1 method always applied them). */
    public static void setTame(net.minecraft.world.entity.TamableAnimal animal, boolean tame) {
        animal.setTame(tame, true);
    }

    /** {@code BlockState.isPathfindable(level, pos, type)}: the state alone decides in 1.21.1. */
    public static boolean isPathfindable(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter level,
            net.minecraft.core.BlockPos pos, net.minecraft.world.level.pathfinder.PathComputationType type) {
        return state.isPathfindable(type);
    }

    /** The plant a 1.20.1 {@code IPlantable} stands for, as 1.21.1 passes it. */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable plantable(net.minecraft.world.level.block.state.BlockState plant) {
        return new legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable() {
            @Override
            public net.minecraft.world.level.block.state.BlockState getPlant(net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
                return plant;
            }
        };
    }

    public static net.neoforged.neoforge.common.util.TriState triState(boolean value) {
        return value ? net.neoforged.neoforge.common.util.TriState.TRUE : net.neoforged.neoforge.common.util.TriState.FALSE;
    }

    /** {@code BlockState.canSustainPlant(level, pos, facing, plantable)}: asks the block; a block without an opinion lets the plant's own survival check decide. */
    public static boolean canSustainPlant(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter level,
            net.minecraft.core.BlockPos pos, net.minecraft.core.Direction facing, legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable plantable) {
        net.minecraft.world.level.block.state.BlockState plant = plantable.getPlant(level, pos.relative(facing));
        net.neoforged.neoforge.common.util.TriState r = state.canSustainPlant(level, pos, facing, plant);
        if (r != net.neoforged.neoforge.common.util.TriState.DEFAULT) return r.isTrue();
        return level instanceof net.minecraft.world.level.LevelReader reader && plant.canSurvive(reader, pos.relative(facing));
    }

    // ------------------------------------------------------------------ mob effects

    /** {@code MobEffect.getAttributeModifiers()}: attribute to the modifier at amplifier 0 (1.21.1 keeps templates private and builds modifiers per level). */
    public static Map<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier> getAttributeModifiers(
            net.minecraft.world.effect.MobEffect effect) {
        Map<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier> out = new LinkedHashMap<>();
        effect.createModifiers(0, (attribute, modifier) -> out.put(attribute.value(), modifier));
        return out;
    }

    /** {@code MobEffect.getAttributeModifierValue(amplifier, modifier)}: the amount scaled by the level. */
    public static double getAttributeModifierValue(net.minecraft.world.effect.MobEffect effect, int amplifier,
            net.minecraft.world.entity.ai.attributes.AttributeModifier modifier) {
        if (effect instanceof LegacyAttackDamageMobEffect a) return a.getAttributeModifierValue(amplifier, modifier);
        return modifier.amount() * (amplifier + 1);
    }

    // ------------------------------------------------------------------ mod configs (NeoForge's ModConfig constructor is not public: the tracker makes and tracks it)

    /** {@code new ModConfig(type, spec, container, fileName)}. */
    public static net.neoforged.fml.config.ModConfig newModConfig(net.neoforged.fml.config.ModConfig.Type type, net.neoforged.fml.config.IConfigSpec spec,
            net.neoforged.fml.ModContainer container, String fileName) {
        return net.neoforged.fml.config.ConfigTracker.INSTANCE.registerConfig(type, spec, container, fileName);
    }

    public static net.neoforged.fml.config.ModConfig newModConfig(net.neoforged.fml.config.ModConfig.Type type, net.neoforged.fml.config.IConfigSpec spec,
            net.neoforged.fml.ModContainer container) {
        return net.neoforged.fml.config.ConfigTracker.INSTANCE.registerConfig(type, spec, container);
    }

    /** {@code ModContainer.addConfig(ModConfig)}: the config is tracked already when it is made. */
    public static void addConfig(net.neoforged.fml.ModContainer container, net.neoforged.fml.config.ModConfig config) {
    }

    /**
     * {@code config.getConfigData()}. The receiver is an {@code Object}: the call may be made on a mod's own config subclass, which the loader moves to
     * {@code LegacyModConfig} (no {@code ModConfig}); its data is that of the FML config behind it.
     */
    public static com.electronwill.nightconfig.core.CommentedConfig getConfigData(Object config) {
        var loaded = loadedConfigOf(config);
        return loaded == null ? null : loaded.config();
    }

    /** {@code config.save()} (receiver: see {@link #getConfigData}). */
    public static void saveConfig(Object config) {
        var loaded = loadedConfigOf(config);
        if (loaded != null) loaded.save();
    }

    private static net.neoforged.fml.config.IConfigSpec.ILoadedConfig loadedConfigOf(Object config) {
        if (config instanceof net.neoforged.fml.config.ModConfig m) return m.getLoadedConfig();
        if (config instanceof legacyconnector.v1_20_1.net.minecraftforge.fml.config.LegacyModConfig l) return l.getLoadedConfig();
        return null;
    }

    // ------------------------------------------------------------------ packs

    private static net.minecraft.server.packs.PackLocationInfo packInfo(String id, net.minecraft.network.chat.Component title,
            net.minecraft.server.packs.repository.PackSource source) {
        return new net.minecraft.server.packs.PackLocationInfo(id, title, source, java.util.Optional.empty());
    }

    /** Adapts the 1.20.1 one-method supplier to the two-method 1.21.1 interface. */
    public static net.minecraft.server.packs.repository.Pack.ResourcesSupplier packSupplier(LegacyResourcesSupplier legacy) {
        return new net.minecraft.server.packs.repository.Pack.ResourcesSupplier() {
            @Override
            public net.minecraft.server.packs.PackResources openPrimary(net.minecraft.server.packs.PackLocationInfo info) {
                return legacy.open(info.id());
            }

            @Override
            public net.minecraft.server.packs.PackResources openFull(net.minecraft.server.packs.PackLocationInfo info,
                    net.minecraft.server.packs.repository.Pack.Metadata metadata) {
                return legacy.open(info.id());
            }
        };
    }

    /** {@code Pack.readMetaAndCreate(id, title, required, supplier, type, position, source)} of 1.20.1. */
    public static net.minecraft.server.packs.repository.Pack readMetaAndCreate(String id, net.minecraft.network.chat.Component title, boolean required,
            LegacyResourcesSupplier supplier, net.minecraft.server.packs.PackType type, net.minecraft.server.packs.repository.Pack.Position position,
            net.minecraft.server.packs.repository.PackSource source) {
        return net.minecraft.server.packs.repository.Pack.readMetaAndCreate(packInfo(id, title, source), packSupplier(supplier), type,
                new net.minecraft.server.packs.PackSelectionConfig(required, position, false));
    }

    /** {@code Pack.create(id, title, required, supplier, info, type, position, fixedPosition, source)} of 1.20.1: a pack with an already read description. */
    public static net.minecraft.server.packs.repository.Pack createPack(String id, net.minecraft.network.chat.Component title, boolean required,
            LegacyResourcesSupplier supplier, net.minecraft.server.packs.repository.Pack.Metadata metadata, net.minecraft.server.packs.PackType type,
            net.minecraft.server.packs.repository.Pack.Position position, boolean fixedPosition, net.minecraft.server.packs.repository.PackSource source) {
        return new net.minecraft.server.packs.repository.Pack(packInfo(id, title, source), packSupplier(supplier), metadata,
                new net.minecraft.server.packs.PackSelectionConfig(required, position, fixedPosition));
    }

    /** {@code Pack.readPackInfo(id, supplier)} of 1.20.1: the pack.mcmeta description (null when the pack has none) for the current pack format of data packs. */
    public static net.minecraft.server.packs.repository.Pack.Metadata readPackInfo(String id, LegacyResourcesSupplier supplier) {
        return net.minecraft.server.packs.repository.Pack.readPackMetadata(packInfo(id, net.minecraft.network.chat.Component.literal(id),
                net.minecraft.server.packs.repository.PackSource.DEFAULT), packSupplier(supplier),
                net.minecraft.SharedConstants.getCurrentVersion().getPackVersion(net.minecraft.server.packs.PackType.SERVER_DATA));
    }

    /** {@code new PathPackResources(String name, Path root, boolean isBuiltin)}. */
    public static net.minecraft.server.packs.PathPackResources newPathPack(String name, java.nio.file.Path root, boolean builtin) {
        return new net.minecraft.server.packs.PathPackResources(packInfo(name, net.minecraft.network.chat.Component.literal(name),
                builtin ? net.minecraft.server.packs.repository.PackSource.BUILT_IN : net.minecraft.server.packs.repository.PackSource.DEFAULT), root);
    }

    private static Holder<Enchantment> ench(ResourceKey<Enchantment> key) {
        return MigrateContext.provider().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    public static boolean hasFrostWalker(LivingEntity entity) {
        return EnchantmentHelper.getEnchantmentLevel(ench(Enchantments.FROST_WALKER), entity) > 0;
    }

    public static int getFireAspect(LivingEntity entity) {
        return EnchantmentHelper.getEnchantmentLevel(ench(Enchantments.FIRE_ASPECT), entity);
    }

    public static int getKnockbackBonus(LivingEntity entity) {
        return EnchantmentHelper.getEnchantmentLevel(ench(Enchantments.KNOCKBACK), entity);
    }

    public static boolean hasBindingCurse(ItemStack stack) {
        return EnchantmentHelper.getItemEnchantmentLevel(ench(Enchantments.BINDING_CURSE), stack) > 0;
    }

    public static boolean hasVanishingCurse(ItemStack stack) {
        return EnchantmentHelper.getItemEnchantmentLevel(ench(Enchantments.VANISHING_CURSE), stack) > 0;
    }

    /**
     * {@code EnchantmentHelper.getTagEnchantmentLevel(Enchantment, ItemStack)}: the level stored on the stack, read from the stack itself as 1.20.1 read its
     * NBT. Not through {@code ItemStack.getEnchantmentLevel}, which asks the item: an item whose own {@code getEnchantmentLevel} adds the stored level
     * through this method (Forge's documented pattern) called itself without end.
     */
    public static int getTagEnchantmentLevel(LegacyEnchantment e, ItemStack stack) {
        net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> h = HolderCompat.holderOrNullOf(e);
        return h == null ? 0 : EnchantmentHelper.getTagEnchantmentLevel(h, stack);
    }

    /** {@code EnchantmentInstance.enchantment} (a holder in 1.21.1). */
    public static LegacyEnchantment instanceEnchantment(EnchantmentInstance instance) {
        return LegacyEnchantments.legacy(instance.enchantment);
    }

    /** {@code EnchantmentHelper.deserializeEnchantments(ListTag)}: entries {@code {id:"ns:name", lvl:N}} as a map from enchantment to level. */
    public static Map<LegacyEnchantment, Integer> deserializeEnchantments(ListTag list) {
        Map<LegacyEnchantment, Integer> out = new LinkedHashMap<>();
        for (Tag t : list) {
            if (!(t instanceof CompoundTag c)) continue;
            ResourceLocation id = ResourceLocation.tryParse(c.getString("id"));
            if (id == null) continue;
            var holder = MigrateContext.registries().registryOrThrow(Registries.ENCHANTMENT).getHolder(ResourceKey.create(Registries.ENCHANTMENT, id));
            if (holder.isPresent()) out.put(LegacyEnchantments.legacy(holder.get()), (int) c.getShort("lvl"));
        }
        return out;
    }

    /** 1.20.1 {@code GravelBlock(Properties)}: 1.21.1 builds gravel as a {@code ColoredFallingBlock} with the dust colour 0xFF807C7B (arg: the properties, unused). */
    public static net.minecraft.util.ColorRGBA gravelDust(net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
        return new net.minecraft.util.ColorRGBA(-8356741);
    }

    /**
     * 1.20.1 {@code WorldDimensions.dimensions()} returned the {@code Registry<LevelStem>}; 1.21.1 returns a {@code Map}. A frozen registry view of the map
     * (get, getOptional, keySet, entrySet, size, containsKey, stream/iteration work as before; it is a copy, so changes to it do not reach the dimensions).
     */
    public static net.minecraft.core.Registry<net.minecraft.world.level.dimension.LevelStem> worldDimensions(net.minecraft.world.level.levelgen.WorldDimensions dimensions) {
        net.minecraft.core.MappedRegistry<net.minecraft.world.level.dimension.LevelStem> view = new net.minecraft.core.MappedRegistry<>(
                net.minecraft.core.registries.Registries.LEVEL_STEM, com.mojang.serialization.Lifecycle.stable());
        for (Map.Entry<ResourceKey<net.minecraft.world.level.dimension.LevelStem>, net.minecraft.world.level.dimension.LevelStem> e : dimensions.dimensions().entrySet()) {
            view.register(e.getKey(), e.getValue(), net.minecraft.core.RegistrationInfo.BUILT_IN);
        }
        view.freeze();
        return view;
    }

    /** 1.20.1 {@code ForgeEventFactory.canEntityDespawn(Mob, ServerLevelAccessor)} returned the event's result; 1.21.1 posts a {@code MobDespawnEvent} inside {@code checkMobDespawn}. */
    public static legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result canEntityDespawn(net.minecraft.world.entity.Mob mob, net.minecraft.world.level.ServerLevelAccessor level) {
        net.neoforged.neoforge.event.entity.living.MobDespawnEvent event = new net.neoforged.neoforge.event.entity.living.MobDespawnEvent(mob, level);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return switch (event.getResult()) {
            case ALLOW -> legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.ALLOW;
            case DENY -> legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DENY;
            default -> legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DEFAULT;
        };
    }

    /** The executor argument 1.20.1 passed to {@code ChunkGenerator.fillFromNoise}, which 1.21.1 dropped: the game's background executor (arg: the generator, unused). */
    public static java.util.concurrent.Executor backgroundExecutor(Object generator) {
        return net.minecraft.Util.backgroundExecutor();
    }

    /** 1.20.1 {@code AdvancementTab.getAdvancement()}: the tab's root advancement; 1.21.1 keeps the root as an {@code AdvancementNode}. */
    public static net.minecraft.advancements.AdvancementHolder tabAdvancement(net.minecraft.client.gui.screens.advancements.AdvancementTab tab) {
        return tab.getRootNode().holder();
    }

    private static volatile java.lang.reflect.Field widgetNode;

    /** 1.20.1 field {@code AdvancementWidget.advancement}: 1.21.1 keeps the advancement node in the private field {@code advancementNode}. */
    public static net.minecraft.advancements.AdvancementHolder widgetAdvancement(net.minecraft.client.gui.screens.advancements.AdvancementWidget widget) {
        try {
            java.lang.reflect.Field f = widgetNode;
            if (f == null) {
                f = net.minecraft.client.gui.screens.advancements.AdvancementWidget.class.getDeclaredField("advancementNode");
                f.setAccessible(true);
                widgetNode = f;
            }
            return ((net.minecraft.advancements.AdvancementNode) f.get(widget)).holder();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("AdvancementWidget has no advancement node field", e);
        }
    }

    private static volatile java.lang.reflect.Field bucketType;

    /** Forge 1.20.1 {@code MobBucketItem.getFishType()} (protected hook); 1.21.1 keeps the entity type in the private field {@code type}. */
    public static net.minecraft.world.entity.EntityType<?> fishType(net.minecraft.world.item.MobBucketItem item) {
        if (item instanceof LegacyMobBucketItem legacy) return legacy.getFishType();
        try {
            java.lang.reflect.Field f = bucketType;
            if (f == null) {
                f = net.minecraft.world.item.MobBucketItem.class.getDeclaredField("type");
                f.setAccessible(true);
                bucketType = f;
            }
            return (net.minecraft.world.entity.EntityType<?>) f.get(item);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("MobBucketItem has no entity type field", e);
        }
    }

    /** A legacy {@code String} resource id ({@code mod:folder/}) as the {@code ResourceLocation} 1.21.1 libraries ask for (Citadel's book text folder). */
    public static net.minecraft.resources.ResourceLocation locationOf(String id) {
        return net.minecraft.resources.ResourceLocation.parse(id);
    }

    /** {@code new DragonFireball(level, owner, ax, ay, az)}: 1.21.1 takes the movement as one vector. */
    public static net.minecraft.world.entity.projectile.DragonFireball newDragonFireball(net.minecraft.world.level.Level level, net.minecraft.world.entity.LivingEntity owner,
            double x, double y, double z) {
        return new net.minecraft.world.entity.projectile.DragonFireball(level, owner, new net.minecraft.world.phys.Vec3(x, y, z));
    }

    /** The empty tag a bridged {@code save(CompoundTag)} override fills (see mc-bridges.tsv, MobEffectInstance.save). */
    public static net.minecraft.nbt.CompoundTag emptyTag(Object ignored) {
        return new net.minecraft.nbt.CompoundTag();
    }
}
