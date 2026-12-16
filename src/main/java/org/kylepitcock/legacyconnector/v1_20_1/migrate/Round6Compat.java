package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.Optional;
import net.minecraft.advancements.CriterionTriggerInstance;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ItemLike;

/**
 * Signature changes of Minecraft 1.20.1 to 1.21.1 found by the ATM 9 ranking of 2026-11-15, round 6 (see {@code mc-calls.tsv}).
 */
public final class Round6Compat {
    private Round6Compat() {}

    /**
     * {@code InventoryChangeTrigger.TriggerInstance.hasItems(ItemLike...)} returned the condition object; 1.21.1 returns a {@code Criterion} holding
     * it. The same condition is built directly (any slot counts, no player predicate).
     */
    public static InventoryChangeTrigger.TriggerInstance hasItems(ItemLike[] items) {
        ItemPredicate[] predicates = new ItemPredicate[items.length];
        for (int i = 0; i < items.length; i++) predicates[i] = ItemPredicate.Builder.item().of(items[i]).build();
        return hasItems(predicates);
    }

    /** {@code InventoryChangeTrigger.TriggerInstance.hasItems(ItemPredicate...)}. */
    public static InventoryChangeTrigger.TriggerInstance hasItems(ItemPredicate[] predicates) {
        return new InventoryChangeTrigger.TriggerInstance(Optional.empty(), InventoryChangeTrigger.TriggerInstance.Slots.ANY, List.of(predicates));
    }

    /**
     * Argument producer for {@code new RegionFileStorage(folder, sync)}: 1.21.1 also wants a {@code RegionStorageInfo} (level name, dimension, kind of
     * data) that only names the storage in log lines and error reports. Approximation: the folder name stands for the level, the dimension is the
     * overworld's key.
     */
    public static net.minecraft.world.level.chunk.storage.RegionStorageInfo regionInfo(java.nio.file.Path folder) {
        java.nio.file.Path name = folder.getFileName();
        return new net.minecraft.world.level.chunk.storage.RegionStorageInfo(name == null ? "legacy" : name.toString(), net.minecraft.world.level.Level.OVERWORLD, "chunk");
    }

    /**
     * {@code new Criterion(instance)}: 1.21.1's record also holds the trigger, which a condition no longer knows. Found through the id of a mod's own
     * condition ({@link LegacyCriterionInstance}) or, for an inventory condition, the vanilla trigger; other conditions are an error.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.advancements.Criterion<?> newCriterion(CriterionTriggerInstance instance) {
        net.minecraft.advancements.CriterionTrigger trigger = null;
        ResourceLocation id = criterionId(instance);
        if (id != null) trigger = org.kylepitcock.legacyconnector.core.host.HostRegistries.get(net.minecraft.core.registries.BuiltInRegistries.TRIGGER_TYPES, id);
        if (trigger == null) throw new IllegalArgumentException("No advancement trigger known for the condition " + instance);
        return new net.minecraft.advancements.Criterion(trigger, instance);
    }

    /** {@code WorldGenRegion.writeRadiusCutoff} (field read): the radius around the centre chunk blocks may be written in, now held by the generation step. */
    public static int writeRadius(net.minecraft.server.level.WorldGenRegion region) {
        return region.generatingStep.blockStateWriteRadius();
    }

    /** {@code ServerLevel.addDuringPortalTeleport(player)} / {@code addDuringCommandTeleport(player)}: one method for every teleport now. */
    public static void addDuringTeleport(net.minecraft.server.level.ServerLevel level, net.minecraft.server.level.ServerPlayer player) {
        level.addDuringTeleport(player);
    }

    /**
     * {@code CriterionTriggerInstance.getCriterion()}: the id of the trigger the condition belongs to. 1.21.1 conditions do not know their trigger; a
     * mod's own condition ({@link LegacyCriterionInstance}) carries the id it was built with, an inventory condition answers the vanilla trigger's id, the rest
     * answer null.
     */
    public static ResourceLocation criterionId(CriterionTriggerInstance instance) {
        if (instance instanceof LegacyCriterionInstance legacy) return legacy.getCriterion();
        if (instance instanceof InventoryChangeTrigger.TriggerInstance) return net.minecraft.core.registries.BuiltInRegistries.TRIGGER_TYPES.getKey(net.minecraft.advancements.CriteriaTriggers.INVENTORY_CHANGED);
        if (instance == null) return null;
        net.minecraft.advancements.CriterionTrigger<?> made = MADE_BY.get(instance);
        if (made != null) return net.minecraft.core.registries.BuiltInRegistries.TRIGGER_TYPES.getKey(made);
        // a vanilla condition is nested in its trigger's class: the one registered trigger of that class (several triggers share a class: no answer)
        Class<?> triggerClass = instance.getClass().getEnclosingClass();
        if (triggerClass == null) return null;
        ResourceLocation found = null;
        for (var e : net.minecraft.core.registries.BuiltInRegistries.TRIGGER_TYPES.entrySet()) {
            if (e.getValue().getClass() != triggerClass) continue;
            if (found != null) return null;
            found = e.getKey().location();
        }
        return found;
    }

    /** The trigger of each condition a 1.21.1 factory made as a {@code Criterion} that a legacy call got back as the bare condition ({@link #condition}). */
    private static final java.util.Map<CriterionTriggerInstance, net.minecraft.advancements.CriterionTrigger<?>> MADE_BY =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** A 1.21.1 factory's {@code Criterion} as the 1.20.1 factory's bare condition; its trigger is remembered for {@link #newCriterion}. */
    static <T extends CriterionTriggerInstance> T condition(net.minecraft.advancements.Criterion<T> criterion) {
        MADE_BY.put(criterion.triggerInstance(), criterion.trigger());
        return criterion.triggerInstance();
    }

    /**
     * The {@code =post} helper of the trigger factory rows ({@code mc-calls.tsv}): a 1.21.1 factory's {@code Criterion} as the condition the 1.20.1 factory
     * returned, its trigger remembered for {@link #newCriterion}.
     */
    public static Object conditionOf(net.minecraft.advancements.Criterion<?> criterion) {
        return condition(criterion);
    }

    /** {@code ConsumeItemTrigger.TriggerInstance.usedItem(ItemPredicate)}: 1.21.1 only has the builder and item forms; the same condition, any player. */
    public static net.minecraft.advancements.critereon.ConsumeItemTrigger.TriggerInstance usedItem(ItemPredicate item) {
        var condition = new net.minecraft.advancements.critereon.ConsumeItemTrigger.TriggerInstance(Optional.empty(), Optional.ofNullable(item));
        MADE_BY.put(condition, net.minecraft.advancements.CriteriaTriggers.CONSUME_ITEM);
        return condition;
    }

    /**
     * {@code LocationPredicate.inBiome(key)}: 1.21.1 builds it from a biome holder; the key is kept in a set resolved against the live registries when
     * tested (mods build advancement conditions before a world exists).
     */
    public static net.minecraft.advancements.critereon.LocationPredicate locationInBiome(
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> biome) {
        return net.minecraft.advancements.critereon.LocationPredicate.Builder.location()
                .setBiomes(new LiveKeyHolderSet<>(net.minecraft.core.registries.Registries.BIOME, java.util.List.of(biome))).build();
    }

    /** {@code PlayerTrigger.TriggerInstance.located(LocationPredicate)} (the location trigger): any player standing where the predicate matches. */
    public static net.minecraft.advancements.critereon.PlayerTrigger.TriggerInstance locatedAt(net.minecraft.advancements.critereon.LocationPredicate location) {
        Optional<net.minecraft.advancements.critereon.ContextAwarePredicate> player = Optional.empty();
        if (location != null) {
            EntityPredicate entity = new EntityPredicate(Optional.empty(), Optional.empty(), Optional.empty(),
                    new EntityPredicate.LocationWrapper(Optional.of(location), Optional.empty(), Optional.empty()), Optional.empty(), Optional.empty(),
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.empty(), Optional.empty());
            player = Optional.of(EntityPredicate.wrap(entity));
        }
        var condition = new net.minecraft.advancements.critereon.PlayerTrigger.TriggerInstance(player);
        MADE_BY.put(condition, net.minecraft.advancements.CriteriaTriggers.LOCATION);
        return condition;
    }

    /** {@code FilledBucketTrigger.TriggerInstance.filledBucket(ItemPredicate)}. */
    public static net.minecraft.advancements.critereon.FilledBucketTrigger.TriggerInstance filledBucket(ItemPredicate item) {
        var condition = new net.minecraft.advancements.critereon.FilledBucketTrigger.TriggerInstance(Optional.empty(), Optional.ofNullable(item));
        MADE_BY.put(condition, net.minecraft.advancements.CriteriaTriggers.FILLED_BUCKET);
        return condition;
    }

    /** {@code FishingRodHookedTrigger.TriggerInstance.fishedItem(rod, entity, item)}. */
    public static net.minecraft.advancements.critereon.FishingRodHookedTrigger.TriggerInstance fishedItem(ItemPredicate rod, EntityPredicate entity,
            ItemPredicate item) {
        var condition = new net.minecraft.advancements.critereon.FishingRodHookedTrigger.TriggerInstance(Optional.empty(), Optional.ofNullable(rod),
                Optional.ofNullable(entity).map(EntityPredicate::wrap), Optional.ofNullable(item));
        MADE_BY.put(condition, net.minecraft.advancements.CriteriaTriggers.FISHING_ROD_HOOKED);
        return condition;
    }

    /** {@code ItemUsedOnLocationTrigger.TriggerInstance.itemUsedOnBlock(location, tool)}: returned the condition in 1.20.1, a {@code Criterion} in 1.21.1. */
    public static net.minecraft.advancements.critereon.ItemUsedOnLocationTrigger.TriggerInstance itemUsedOnBlock(
            net.minecraft.advancements.critereon.LocationPredicate.Builder location, ItemPredicate.Builder tool) {
        return condition(net.minecraft.advancements.critereon.ItemUsedOnLocationTrigger.TriggerInstance.itemUsedOnBlock(location, tool));
    }

    /**
     * Argument producer for {@code new SimpleCookingSerializer(baker, time)} and {@code super(baker, time)} of a mod's own serializer class: the 1.21.1
     * factory has no recipe id; the 1.20.1 constructor gets {@link RoundCompat}'s unknown id.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.world.item.crafting.AbstractCookingRecipe.Factory cookingFactory(LegacyCookieBaker baker) {
        return (group, category, ingredient, result, xp, time) -> baker.create(RoundCompat.UNKNOWN_RECIPE, (String) group,
                (net.minecraft.world.item.crafting.CookingBookCategory) category, (net.minecraft.world.item.crafting.Ingredient) ingredient,
                (net.minecraft.world.item.ItemStack) result, (Float) xp, (Integer) time);
    }

    /** {@code GameProfile.isComplete()} (removed from authlib): an id and a name. */
    public static boolean profileIsComplete(com.mojang.authlib.GameProfile profile) {
        return profile.getId() != null && profile.getName() != null && !profile.getName().isBlank();
    }

    /** {@code UUIDUtil.getOrCreatePlayerUUID(profile)}: the profile's id, else the offline id of its name. */
    public static java.util.UUID playerUuid(com.mojang.authlib.GameProfile profile) {
        return profile.getId() != null ? profile.getId() : net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(profile.getName());
    }

    /** {@code builder.buildPatch(access, lookup)}: 1.21.1 also takes the cloner factory; the answer is the full lookup (patched registries on top of the given ones). */
    public static net.minecraft.core.HolderLookup.Provider buildPatch(net.minecraft.core.RegistrySetBuilder builder, net.minecraft.core.RegistryAccess access,
            net.minecraft.core.HolderLookup.Provider lookup) {
        return builder.buildPatch(access, lookup, new net.minecraft.core.Cloner.Factory()).full();
    }

    /**
     * {@code SuspiciousStewItem.saveMobEffect(stack, effect, ticks)}: adds the effect to the stew's effect component.
     */
    public static void saveStewEffect(net.minecraft.world.item.ItemStack stack, net.minecraft.world.effect.MobEffect effect, int ticks) {
        net.minecraft.world.item.component.SuspiciousStewEffects current = stack.getOrDefault(net.minecraft.core.component.DataComponents.SUSPICIOUS_STEW_EFFECTS,
                net.minecraft.world.item.component.SuspiciousStewEffects.EMPTY);
        stack.set(net.minecraft.core.component.DataComponents.SUSPICIOUS_STEW_EFFECTS, current.withEffectAdded(
                new net.minecraft.world.item.component.SuspiciousStewEffects.Entry(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect), ticks)));
    }

    /**
     * {@code Tier.getTag()} (Forge): the tag of blocks that need this tier. 1.21.1 only names the blocks a tier can NOT mine, which is no substitute, so
     * the answer is null ("no tag", which the Forge contract allows).
     */
    public static net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> tierTag(net.minecraft.world.item.Tier tier) {
        return null;
    }

    /** {@code ArmorTrim.innerTexture(material)} for a 1.20.1 armor material. */
    public static ResourceLocation trimInner(net.minecraft.world.item.armortrim.ArmorTrim trim, LegacyArmorMaterial material) {
        return trim.innerTexture(ArmorCompat.holder(material));
    }

    /** {@code ArmorTrim.outerTexture(material)} for a 1.20.1 armor material. */
    public static ResourceLocation trimOuter(net.minecraft.world.item.armortrim.ArmorTrim trim, LegacyArmorMaterial material) {
        return trim.outerTexture(ArmorCompat.holder(material));
    }

    /** {@code RecipeManager.recipes} (field read): recipes by type and id, the shape 1.20.1 kept, written through to the manager ({@link LegacyRecipeMaps}). */
    public static java.util.Map<net.minecraft.world.item.crafting.RecipeType<?>, java.util.Map<ResourceLocation, net.minecraft.world.item.crafting.Recipe<?>>> recipes(
            net.minecraft.world.item.crafting.RecipeManager manager) {
        return LegacyRecipeMaps.recipes(manager);
    }

    /**
     * {@code RecipeManager.recipes = map} (field write): the manager takes exactly these recipes. 1.20.1 kept the map as it was given, so an entry under a
     * null key (a recipe a mod keyed by a {@code getId()} that had no answer) sat there unused; 1.21.1's holders need an id, so such an entry is keyed by
     * the recipe's own id when it has one and otherwise left out with a warning, instead of failing the whole data load.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void setRecipes(net.minecraft.world.item.crafting.RecipeManager manager, java.util.Map map) {
        java.util.List<net.minecraft.world.item.crafting.RecipeHolder<?>> holders = new java.util.ArrayList<>();
        int dropped = 0;
        String first = null;
        for (Object byId : map.values()) {
            for (Object e : ((java.util.Map<ResourceLocation, net.minecraft.world.item.crafting.Recipe<?>>) byId).entrySet()) {
                java.util.Map.Entry<ResourceLocation, net.minecraft.world.item.crafting.Recipe<?>> entry = (java.util.Map.Entry) e;
                ResourceLocation id = entry.getKey();
                net.minecraft.world.item.crafting.Recipe<?> recipe = entry.getValue();
                if (id == null && recipe != null) id = RecipeCompat.getId(recipe);
                if (id == null || id == RecipeCompat.UNKNOWN_ID || recipe == null) {
                    // a recipe a mod put in without an id its getId() can answer: 1.21.1 cannot hold it; counted, the others still load
                    if (first == null) first = recipe == null ? "null" : recipe.getClass().getName();
                    dropped++;
                    org.kylepitcock.legacyconnector.core.problems.LegacyProblems.record(org.kylepitcock.legacyconnector.core.problems.LegacyProblems.Kind.DROPPED_RECIPE,
                            org.kylepitcock.legacyconnector.core.problems.LegacyProblems.OTHER, "recipe without id: " + (recipe == null ? "null" : recipe.getClass().getName()),
                            "a mod put a recipe into the recipe manager's map without an id; left out");
                    continue;
                }
                holders.add(new net.minecraft.world.item.crafting.RecipeHolder(id, recipe));
            }
        }
        if (dropped > 0) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Recipes").warn("{} recipe(s) handed to the recipe manager without an id were left out (first: {})", dropped, first);
        }
        manager.replaceRecipes(holders);
    }

    /**
     * {@code RecipeManager.fromJson(id, json)} (static): the recipe of a JSON file, through the recipe codec (every registered serializer, vanilla and
     * mod). A recipe nested in another one (Botania's gog_alternation) is still in the 1.20.1 form, so its result is read as the 1.21.1 stack first. Needs the running server's registries; throws {@code JsonParseException} on a bad file as before.
     */
    /** Forge's {@code RecipeManager.fromJson(id, json, context)} (Create's sequenced assembly reads its nested steps with it): the same as without the context. */
    public static net.minecraft.world.item.crafting.Recipe<?> recipeFromJson(ResourceLocation id, com.google.gson.JsonObject json,
            net.neoforged.neoforge.common.conditions.ICondition.IContext context) {
        return recipeFromJson(id, json);
    }

    public static net.minecraft.world.item.crafting.Recipe<?> recipeFromJson(ResourceLocation id, com.google.gson.JsonObject json) {
        // the server is not "current" yet while its first data load runs (a mod's nested recipe, Botania's gog_alternation, reads its base recipe then): the
        // registries the data load itself works with are the ones the migration context remembers
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        net.minecraft.core.HolderLookup.Provider registries = server != null ? server.registryAccess() : MigrateContext.provider();
        var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, registries);
        net.minecraft.world.item.crafting.Recipe<?> recipe = net.minecraft.world.item.crafting.Recipe.CODEC.parse(ops, RecipeSerializerCompat.legacyResult(json))
                .getOrThrow(msg -> new com.google.gson.JsonParseException(id + ": " + msg));
        // the recipe answers getId() with this id while the data load runs (a mod collecting recipes by id: KubeJS)
        RecipeCompat.rememberId(recipe, id);
        return recipe;
    }

    /** Argument producer for the cauldron constructors: 1.20.1 passed the plain item map, 1.21.1 a named interaction map. */
    public static net.minecraft.core.cauldron.CauldronInteraction.InteractionMap interactionMap(java.util.Map<net.minecraft.world.item.Item, net.minecraft.core.cauldron.CauldronInteraction> map) {
        return new net.minecraft.core.cauldron.CauldronInteraction.InteractionMap("legacy_" + Integer.toHexString(System.identityHashCode(map)), map);
    }

    /** Argument producer for {@code new LayeredCauldronBlock(props, fillPredicate, map)}: the kind of precipitation that fills it (the first the predicate accepts). */
    public static net.minecraft.world.level.biome.Biome.Precipitation fillingPrecipitation(java.util.function.Predicate<net.minecraft.world.level.biome.Biome.Precipitation> predicate) {
        if (predicate.test(net.minecraft.world.level.biome.Biome.Precipitation.RAIN)) return net.minecraft.world.level.biome.Biome.Precipitation.RAIN;
        if (predicate.test(net.minecraft.world.level.biome.Biome.Precipitation.SNOW)) return net.minecraft.world.level.biome.Biome.Precipitation.SNOW;
        return net.minecraft.world.level.biome.Biome.Precipitation.NONE;
    }

    private static net.minecraft.world.item.trading.ItemCost cost(net.minecraft.world.item.ItemStack s) {
        return new net.minecraft.world.item.trading.ItemCost(s.getItem(), Math.max(1, s.getCount()));
    }

    /** {@code new MerchantOffer(costA, costB, result, uses, maxUses, xp, priceMultiplier)}. */
    public static net.minecraft.world.item.trading.MerchantOffer newOffer(net.minecraft.world.item.ItemStack costA, net.minecraft.world.item.ItemStack costB,
            net.minecraft.world.item.ItemStack result, int uses, int maxUses, int xp, float priceMultiplier) {
        return newOffer(costA, costB, result, uses, maxUses, xp, priceMultiplier, 0);
    }

    /** {@code new MerchantOffer(costA, costB, result, uses, maxUses, xp, priceMultiplier, demand)}. */
    public static net.minecraft.world.item.trading.MerchantOffer newOffer(net.minecraft.world.item.ItemStack costA, net.minecraft.world.item.ItemStack costB,
            net.minecraft.world.item.ItemStack result, int uses, int maxUses, int xp, float priceMultiplier, int demand) {
        return new net.minecraft.world.item.trading.MerchantOffer(cost(costA), costB.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(cost(costB)), result,
                uses, maxUses, xp, priceMultiplier, demand);
    }

    /** {@code new MerchantOffers(tag)}: the offers of a compound with a {@code Recipes} list (empty offers for a tag that does not read). */
    public static net.minecraft.world.item.trading.MerchantOffers merchantOffersFromTag(net.minecraft.nbt.CompoundTag tag) {
        return net.minecraft.world.item.trading.MerchantOffers.CODEC.parse(MigrateContext.provider().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), tag)
                .result().orElseGet(net.minecraft.world.item.trading.MerchantOffers::new);
    }

    /** {@code zombieVillager.setTradeOffers(tag)}. */
    public static void zombieSetTradeOffers(net.minecraft.world.entity.monster.ZombieVillager zombie, net.minecraft.nbt.CompoundTag tag) {
        zombie.setTradeOffers(merchantOffersFromTag(tag));
    }

    /** {@code zombieVillager.tradeOffers} (field read): the offers as a compound, null without any. */
    public static net.minecraft.nbt.CompoundTag zombieTradeOffers(net.minecraft.world.entity.monster.ZombieVillager zombie) {
        return zombie.tradeOffers == null ? null : Round5Compat.merchantOffersTag(zombie.tradeOffers);
    }

    /** {@code zombieVillager.tradeOffers = tag} (field write). */
    public static void zombieSetTradeOffersField(net.minecraft.world.entity.monster.ZombieVillager zombie, net.minecraft.nbt.CompoundTag tag) {
        zombie.setTradeOffers(tag == null ? null : merchantOffersFromTag(tag));
    }

    /** Argument producer for the mob effect packet: 1.21.1 also says whether the client blends the effect in (no for an update sent by 1.20.1 code). */
    public static boolean noBlend(int ignored) {
        return false;
    }

    private static final net.minecraft.util.StringRepresentable.EnumCodec<net.minecraft.core.Direction> DIRECTION_CODEC =
            new net.minecraft.util.StringRepresentable.EnumCodec<>(net.minecraft.core.Direction.values(), name -> net.minecraft.core.Direction.byName(name == null ? null : name.toLowerCase(java.util.Locale.ROOT)));

    /**
     * {@code Direction.CODEC} as 1.20.1 data used it: the pack files of legacy mods name directions in capitals ({@code "direction": "DOWN"}), which
     * 1.21.1's enum codec rejects, and one bad file stops the whole registry load. Reads either case; writes the usual lower case.
     */
    public static net.minecraft.util.StringRepresentable.EnumCodec<net.minecraft.core.Direction> directionCodec() {
        return DIRECTION_CODEC;
    }

    /**
     * The mixin accessor {@code ShaderInstance.blend} (read by particle/effect libraries to apply a shader's blend state): the 1.20.1 blend entry of a
     * 1.20.1 mod's core shader ({@link Blend1201}); a shader without one has 1.20.1's default (no blending), as in 1.20.1.
     */
    public static com.mojang.blaze3d.shaders.BlendMode shaderInstanceBlend(Object shader) {
        Blend1201.Mode mode = shader instanceof Blend1201.Holder h ? h.legacyconnector$blend1201() : null;
        return mode != null ? mode.toBlendMode() : new com.mojang.blaze3d.shaders.BlendMode();
    }

    /** The mixin accessor {@code VertexFormat.offsets} (an IntList in 1.20.1, the int array {@code offsetsByElement} in 1.21.1). */
    public static it.unimi.dsi.fastutil.ints.IntList vertexFormatOffsets(Object format) {
        return new it.unimi.dsi.fastutil.ints.IntArrayList(((com.mojang.blaze3d.vertex.VertexFormat) format).getOffsetsByElement());
    }

    /** The mixin accessor {@code AreaEffectCloud.effects} (a List of MobEffectInstance in 1.20.1; 1.21.1 keeps them in the cloud's potion contents): a copy of the contents' effects. */
    public static java.util.List<net.minecraft.world.effect.MobEffectInstance> areaEffectCloudEffects(Object cloud) {
        java.util.List<net.minecraft.world.effect.MobEffectInstance> out = new java.util.ArrayList<>();
        for (net.minecraft.world.effect.MobEffectInstance e : GapCompat.cloudContents((net.minecraft.world.entity.AreaEffectCloud) cloud).getAllEffects()) out.add(e);
        return out;
    }

    /** {@code InventoryCarrier.writeInventoryToTag(CompoundTag)}: 1.21.1 takes the registry lookup too, the entity's own. */
    public static void writeInventoryToTag(net.minecraft.world.entity.npc.InventoryCarrier carrier, net.minecraft.nbt.CompoundTag tag) {
        carrier.writeInventoryToTag(tag, ((net.minecraft.world.entity.Entity) carrier).registryAccess());
    }

    /** {@code InventoryCarrier.readInventoryFromTag(CompoundTag)}, see {@link #writeInventoryToTag}. */
    public static void readInventoryFromTag(net.minecraft.world.entity.npc.InventoryCarrier carrier, net.minecraft.nbt.CompoundTag tag) {
        carrier.readInventoryFromTag(tag, ((net.minecraft.world.entity.Entity) carrier).registryAccess());
    }

    /** The mixin accessor {@code SynchedEntityData.itemsById} (an Int2ObjectMap in 1.20.1, the array indexed by data id in 1.21.1): a copy of the used slots. */
    public static it.unimi.dsi.fastutil.ints.Int2ObjectMap<net.minecraft.network.syncher.SynchedEntityData.DataItem<?>> synchedEntityDataItemsById(Object data) {
        it.unimi.dsi.fastutil.ints.Int2ObjectMap<net.minecraft.network.syncher.SynchedEntityData.DataItem<?>> out = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
        net.minecraft.network.syncher.SynchedEntityData.DataItem<?>[] items = ((net.minecraft.network.syncher.SynchedEntityData) data).itemsById;
        for (int i = 0; i < items.length; i++) if (items[i] != null) out.put(i, items[i]);
        return out;
    }

    private static final java.util.Map<Object, java.util.concurrent.locks.ReadWriteLock> DATA_LOCKS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** The mixin accessor {@code SynchedEntityData.lock} (1.21.1 dropped the lock): one lock per data object, which serialises the mod's own use of it. */
    public static java.util.concurrent.locks.ReadWriteLock synchedEntityDataLock(Object data) {
        return DATA_LOCKS.computeIfAbsent(data, k -> new java.util.concurrent.locks.ReentrantReadWriteLock());
    }

    /** The mixin accessor {@code WorldGenRegion.structureManager}: the field is gone, the structure manager of the region's level is the same object. */
    /**
     * The accessor of Forge's {@code StrictNBTIngredient.stack}: the stack of a 1.20.1 subclass (moved onto {@code LegacyStrictNBTIngredient}), else the first
     * item of the ingredient ({@code StrictNBTIngredient.of} makes a native data-component ingredient of one stack), else empty.
     */
    public static net.minecraft.world.item.ItemStack strictIngredientStack(Object ingredient) {
        if (ingredient instanceof legacyconnector.v1_20_1.net.minecraftforge.common.crafting.LegacyStrictNBTIngredient l) return l.stack;
        if (ingredient instanceof net.minecraft.world.item.crafting.Ingredient i) {
            net.minecraft.world.item.ItemStack[] items = i.getItems();
            if (items.length > 0) return items[0];
        }
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    /**
     * {@code x instanceof} a mod's accessor of Forge's {@code StrictNBTIngredient}: a 1.20.1 subclass (moved onto {@code LegacyStrictNBTIngredient}) or the
     * strict data-component ingredient that {@code StrictNBTIngredient.of} makes here. Forge's class maps onto Ingredient, which every ingredient is.
     */
    public static boolean isStrictIngredient(Object ingredient) {
        if (ingredient instanceof legacyconnector.v1_20_1.net.minecraftforge.common.crafting.LegacyStrictNBTIngredient) return true;
        return ingredient instanceof net.minecraft.world.item.crafting.Ingredient i
                && i.getCustomIngredient() instanceof net.neoforged.neoforge.common.crafting.DataComponentIngredient d && d.isStrict();
    }

    public static net.minecraft.world.level.StructureManager worldGenRegionStructureManager(Object region) {
        return ((net.minecraft.server.level.WorldGenRegion) region).getLevel().structureManager();
    }

    /** The mixin accessor {@code WorldGenRegion.cache} (a list of the chunks of the region, row by row; 1.21.1 keeps them in a StaticCache2D): the chunks the region holds around its center. */
    public static java.util.List<net.minecraft.world.level.chunk.ChunkAccess> worldGenRegionCache(Object region) {
        net.minecraft.server.level.WorldGenRegion r = (net.minecraft.server.level.WorldGenRegion) region;
        net.minecraft.world.level.ChunkPos c = r.getCenter();
        java.util.List<net.minecraft.world.level.chunk.ChunkAccess> out = new java.util.ArrayList<>();
        for (int dz = -16; dz <= 16; dz++) {
            for (int dx = -16; dx <= 16; dx++) {
                if (r.hasChunk(c.x + dx, c.z + dz)) out.add(r.getChunk(c.x + dx, c.z + dz));
            }
        }
        return out;
    }

    /** {@code CrossbowItem.setCharged(stack, charged)} (static): a crossbow is charged while it holds projectiles, so only discharging can be done here. */
    public static void setCrossbowCharged(net.minecraft.world.item.ItemStack stack, boolean charged) {
        if (!charged) stack.set(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES, net.minecraft.world.item.component.ChargedProjectiles.EMPTY);
    }

    /** {@code MobEffectInstance.getCurativeItems()} / {@code MobEffect.getCurativeItems()}: the effect is cured by milk unless it says otherwise (the cures are per instance now). */
    public static java.util.List<net.minecraft.world.item.ItemStack> curativeItems(Object effect) {
        if (effect instanceof net.minecraft.world.effect.MobEffectInstance instance && !instance.getCures().contains(net.neoforged.neoforge.common.EffectCures.MILK)) {
            return new java.util.ArrayList<>();
        }
        java.util.List<net.minecraft.world.item.ItemStack> out = new java.util.ArrayList<>();
        out.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.MILK_BUCKET));
        return out;
    }

    /** {@code Arrow.setEffectsFromItem(stack)}: the potion contents of the stack become the arrow's. */
    public static void arrowEffectsFromItem(net.minecraft.world.entity.projectile.Arrow arrow, net.minecraft.world.item.ItemStack stack) {
        net.minecraft.world.item.alchemy.PotionContents contents = stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        if (contents != null) arrow.setPotionContents(contents);
    }

    /** {@code ChiseledBookShelfBlock.getHitSlot(vec)} (static, 1.20.1's rule): two rows of three, the top row first. */
    public static int bookshelfHitSlot(net.minecraft.world.phys.Vec2 hit) {
        int row = hit.y >= 0.5F ? 0 : 1;
        int column = hit.x < 0.375F ? 0 : hit.x < 0.6875F ? 1 : 2;
        return column + row * 3;
    }

    /** {@code MobCategory.byName(name)} (static). */
    public static net.minecraft.world.entity.MobCategory mobCategoryByName(String name) {
        for (net.minecraft.world.entity.MobCategory c : net.minecraft.world.entity.MobCategory.values()) if (c.getName().equals(name)) return c;
        return null;
    }

    /** {@code FoodData.eat(item, stack)}: the food of the stack (nothing when it has none). */
    public static void eatStack(net.minecraft.world.food.FoodData data, net.minecraft.world.item.Item item, net.minecraft.world.item.ItemStack stack) {
        net.minecraft.world.food.FoodProperties food = stack.get(net.minecraft.core.component.DataComponents.FOOD);
        if (food != null) data.eat(food);
    }

    /** {@code ResourceLocation.of(string, separator)} (static): namespace and path split at the separator (minecraft without one). */
    public static ResourceLocation locationOf(String string, char separator) {
        int i = string.indexOf(separator);
        return i >= 0 ? ResourceLocation.fromNamespaceAndPath(string.substring(0, i), string.substring(i + 1)) : ResourceLocation.withDefaultNamespace(string);
    }

    /** {@code Horse.getArmor()}: the body armor (horse armor) item. */
    public static net.minecraft.world.item.ItemStack horseArmor(net.minecraft.world.entity.animal.horse.AbstractHorse horse) {
        return horse.getBodyArmorItem();
    }

    /** {@code Horse.getArmor()} (the call keeps the receiver type {@code Horse}). */
    public static net.minecraft.world.item.ItemStack horseArmor(net.minecraft.world.entity.animal.horse.Horse horse) {
        return horse.getBodyArmorItem();
    }

    /** {@code LayeredCauldronBlock.RAIN}: the precipitation test that lets rain fill a cauldron. */
    public static java.util.function.Predicate<net.minecraft.world.level.biome.Biome.Precipitation> cauldronRain() {
        return p -> p == net.minecraft.world.level.biome.Biome.Precipitation.RAIN;
    }

    /** {@code LayeredCauldronBlock.SNOW}: the precipitation test that lets snow fill a cauldron. */
    public static java.util.function.Predicate<net.minecraft.world.level.biome.Biome.Precipitation> cauldronSnow() {
        return p -> p == net.minecraft.world.level.biome.Biome.Precipitation.SNOW;
    }

    /** A fresh array in 1.20.1 enum order, excluding slots added in later versions. */
    public static net.minecraft.world.entity.EquipmentSlot[] legacyEquipmentSlots() {
        return new net.minecraft.world.entity.EquipmentSlot[] {
                net.minecraft.world.entity.EquipmentSlot.MAINHAND, net.minecraft.world.entity.EquipmentSlot.OFFHAND,
                net.minecraft.world.entity.EquipmentSlot.FEET, net.minecraft.world.entity.EquipmentSlot.LEGS,
                net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.HEAD
        };
    }

    /** {@code EquipmentSlot.byTypeAndIndex(type, index)} (static): the slot of that type with that index. */
    public static net.minecraft.world.entity.EquipmentSlot slotByTypeAndIndex(net.minecraft.world.entity.EquipmentSlot.Type type, int index) {
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            if (slot.getType() == type && slot.getIndex() == index) return slot;
        }
        throw new IllegalArgumentException("Invalid slot type " + type + " with index " + index);
    }

    /** {@code Util.isBlank(string)}: gone (use the JDK). */
    public static boolean isBlank(String string) {
        return string == null || string.isBlank();
    }

    /** {@code Painting.storeVariant(tag, variant)}: the variant's registry id under {@code "variant"}, as 1.20.1 wrote it. */
    public static void storePaintingVariant(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.Holder<net.minecraft.world.entity.decoration.PaintingVariant> variant) {
        variant.unwrapKey().ifPresent(key -> tag.putString("variant", key.location().toString()));
    }

    /** {@code Entity.portalEntrancePos} (field read): where the entity entered the portal it is in, null outside one. */
    public static net.minecraft.core.BlockPos portalEntrancePos(net.minecraft.world.entity.Entity entity) {
        return entity.portalProcess == null ? null : entity.portalProcess.getEntryPosition();
    }

    /**
     * {@code entity.portalEntrancePos = pos} (field write). Approximation: only an entity that is inside a portal this tick has a portal process to
     * update; the 1.20.1 code could also set the field ahead of the teleport, which has no 1.21.1 counterpart.
     */
    public static void setPortalEntrancePos(net.minecraft.world.entity.Entity entity, net.minecraft.core.BlockPos pos) {
        if (entity.portalProcess != null && pos != null) entity.portalProcess.updateEntryPosition(pos);
    }

    /** {@code ArmorItem.knockbackResistance} (protected field of 1.20.1): the material's value. */
    public static float armorKnockbackResistance(net.minecraft.world.item.ArmorItem item) {
        return item.getMaterial().value().knockbackResistance();
    }

    /** {@code LootPool.entries} (field read, an array in 1.20.1): a copy of the pool's entry list. */
    public static net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer[] poolEntries(net.minecraft.world.level.storage.loot.LootPool pool) {
        // a pool whose array legacy code wrote answers that array, so writes into a later read of the field reach the pool (PoolEntryArray1201)
        if (pool.entries instanceof PoolEntryArray1201 view) return view.array;
        return pool.entries.toArray(new net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer[0]);
    }

    /** {@code LootPool.entries = array} (field write): the pool draws from that array itself (it reads its list on every roll; later reads answer it). */
    public static void setPoolEntries(net.minecraft.world.level.storage.loot.LootPool pool, net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer[] entries) {
        pool.entries = new PoolEntryArray1201(entries);
    }

    /** The mixin accessor {@code LootPool.entries} (an array in 1.20.1, a List in 1.21.1): the entries as an array. */
    public static net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer[] lootPoolEntries(Object pool) {
        return poolEntries((net.minecraft.world.level.storage.loot.LootPool) pool);
    }

    /** The mixin accessor {@code RandomizableContainerBlockEntity.lootTable} (a resource location in 1.20.1, a resource key in 1.21.1). */
    public static net.minecraft.resources.ResourceLocation containerLootTableOf(Object be) {
        return Round11Compat.containerLootTable((net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity) be);
    }

    public static void setContainerLootTableOf(Object be, net.minecraft.resources.ResourceLocation id) {
        Round11Compat.setContainerLootTable((net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity) be, id);
    }

    /** The setter of the mixin accessor {@code LootPool.entries}. */
    public static void setLootPoolEntries(Object pool, net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer[] entries) {
        setPoolEntries((net.minecraft.world.level.storage.loot.LootPool) pool, entries);
    }

    /** {@code Block.appendHoverText(stack, level, tooltip, flag)} called on a block: the 1.21.1 method with an empty tooltip context. */
    public static void blockHover(net.minecraft.world.level.block.Block block, net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.BlockGetter level,
            java.util.List<net.minecraft.network.chat.Component> tooltip, net.minecraft.world.item.TooltipFlag flag) {
        block.appendHoverText(stack, net.minecraft.world.item.Item.TooltipContext.EMPTY, tooltip, flag);
    }

    /**
     * {@code new GameProfile(id, name)}: authlib of 1.20.1 took a null id (a profile known by its name only: Botania's "valid" marker profile) and a null name
     * of an id-only profile; 1.21.1's refuses both. The nil UUID and an empty name stand in.
     */
    public static com.mojang.authlib.GameProfile newGameProfile(java.util.UUID id, String name) {
        return new com.mojang.authlib.GameProfile(id != null ? id : new java.util.UUID(0L, 0L), name != null ? name : "");
    }
    /**
     * {@code ((ArmorItemAccessor) armor).getDefaultModifiers()}: 1.20.1 kept the armour's modifiers as a multimap field; 1.21.1 computes them as a component
     * ({@link net.minecraft.world.item.ArmorItem#getDefaultAttributeModifiers()}). A copy as the 1.20.1 multimap.
     */
    public static com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier> armorDefaultModifiers(
            Object armor) {
        com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier> out =
                com.google.common.collect.LinkedHashMultimap.create();
        for (var e : ((net.minecraft.world.item.ArmorItem) armor).getDefaultAttributeModifiers().modifiers()) out.put(e.attribute().value(), e.modifier());
        return out;
    }

    /**
     * {@code ((ArmorItemAccessor) armor).setDefaultModifiers(map)}, or a write to the widened field: the armour's modifiers become those of the map, for the
     * armour's own slot. 1.21.1 reads them from a supplier field of the armour item, which is replaced (by reflection: the field is private and final).
     * The component is built on first use: a mod sets the map in its item's constructor, before its own attributes are registered, and an attribute
     * wrapped then would be a direct holder that no entity's attribute map matches.
     */
    public static void setArmorDefaultModifiers(Object armor,
            com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier> map) {
        net.minecraft.world.item.ArmorItem item = (net.minecraft.world.item.ArmorItem) armor;
        net.minecraft.world.entity.EquipmentSlotGroup group = net.minecraft.world.entity.EquipmentSlotGroup.bySlot(item.getEquipmentSlot());
        java.util.List<java.util.Map.Entry<net.minecraft.world.entity.ai.attributes.Attribute, net.minecraft.world.entity.ai.attributes.AttributeModifier>> entries =
                java.util.List.copyOf(map.entries());
        java.util.function.Supplier<net.minecraft.world.item.component.ItemAttributeModifiers> modifiers = com.google.common.base.Suppliers.memoize(() -> {
            net.minecraft.world.item.component.ItemAttributeModifiers.Builder builder = net.minecraft.world.item.component.ItemAttributeModifiers.builder();
            for (var e : entries) builder.add(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(e.getKey()), e.getValue(), group);
            return builder.build();
        });
        try {
            java.lang.reflect.Field field = net.minecraft.world.item.ArmorItem.class.getDeclaredField("defaultModifiers");
            field.setAccessible(true);
            field.set(item, modifiers);
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Armor").warn("Could not set the default modifiers of {}: {}", item, e.toString());
        }
    }
}
