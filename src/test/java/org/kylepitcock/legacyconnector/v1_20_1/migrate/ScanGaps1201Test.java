package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.annotation.ElementType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.MutableHashedLinkedMap;
import net.neoforged.neoforgespi.language.ModFileScanData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/** Rules from the run-27 scan: subscribers of mods without an entry class, durability(0), tab maps, tolerant JEI callbacks, removed factories. */
class ScanGaps1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static ModFileScanData scanWithModOn(String className) {
        ModFileScanData scan = new ModFileScanData();
        scan.getAnnotations().add(new ModFileScanData.AnnotationData(Type.getType(net.neoforged.fml.common.Mod.class), ElementType.TYPE,
                Type.getObjectType(className.replace('.', '/')), null, Map.of("value", "x")));
        return scan;
    }

    @Test
    void aModWithoutAnEntryClassKeepsItsSubscribersOnItsProvidersPath() {
        assertFalse(org.kylepitcock.legacyconnector.v1_20_1.AutoSubscribers1201.everyModHasAnEntry(scanWithModOn("a.ScalaObjectMod$")));
        assertTrue(org.kylepitcock.legacyconnector.v1_20_1.AutoSubscribers1201.everyModHasAnEntry(scanWithModOn("a.Main_LcModEntry")));
    }

    @Test
    void durabilityZeroIsNotDamageableAndStacksToOne() throws Exception {
        var zero = components(MiscCompat.durability(new Item.Properties().durability(20), 0));
        assertFalse(zero.has(DataComponents.MAX_DAMAGE));
        assertFalse(zero.has(DataComponents.DAMAGE));
        assertEquals(1, zero.get(DataComponents.MAX_STACK_SIZE));
        assertEquals(30, components(MiscCompat.durability(new Item.Properties(), 30)).get(DataComponents.MAX_DAMAGE));
    }

    private static net.minecraft.core.component.DataComponentMap components(Item.Properties p) throws Exception {
        var f = Item.Properties.class.getDeclaredField("components");
        f.setAccessible(true);
        return ((net.minecraft.core.component.DataComponentMap.Builder) f.get(p)).build();
    }

    @Test
    void aTabMapGetsBackWhatTheListenersLeftInTheSets() {
        MutableHashedLinkedMap<ItemStack, CreativeModeTab.TabVisibility> map = new MutableHashedLinkedMap<>(ItemStackLinkedSet.TYPE_AND_TAG);
        map.put(new ItemStack(Items.STICK), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        var parent = new net.neoforged.neoforge.common.util.InsertableLinkedOpenCustomHashSet<ItemStack>(ItemStackLinkedSet.TYPE_AND_TAG);
        parent.add(new ItemStack(Items.STICK));
        parent.add(new ItemStack(Items.STONE));
        var search = new net.neoforged.neoforge.common.util.InsertableLinkedOpenCustomHashSet<ItemStack>(ItemStackLinkedSet.TYPE_AND_TAG);
        search.add(new ItemStack(Items.STICK));
        search.add(new ItemStack(Items.DIRT));
        TabContentsEvents.copyBack(parent, search, map);
        List<String> got = new ArrayList<>();
        for (var e : map) got.add(e.getKey().getItem() + "=" + e.getValue());
        assertEquals(List.of("minecraft:stick=PARENT_AND_SEARCH_TABS", "minecraft:stone=PARENT_TAB_ONLY", "minecraft:dirt=SEARCH_TAB_ONLY"), got);
    }

    @Test
    @SuppressWarnings("removal")
    void aSubtypeInterpreterThatThrowsMeansNoSubtype() {
        IIngredientSubtypeInterpreter<ItemStack> f = JeiCompat.tolerant((stack, context) -> {
            throw new NullPointerException("no tag");
        });
        assertEquals(IIngredientSubtypeInterpreter.NONE, f.apply(new ItemStack(Items.STICK), null));
        assertEquals(IIngredientSubtypeInterpreter.NONE, JeiCompat.<ItemStack>tolerant((s, c) -> null).apply(ItemStack.EMPTY, null));
        assertEquals("a", JeiCompat.<ItemStack>tolerant((s, c) -> "a").apply(ItemStack.EMPTY, null));
    }

    @Test
    void removedAdvancementFactoriesBuildTheirConditions() {
        var location = Round6Compat.locationInBiome(net.minecraft.world.level.biome.Biomes.PLAINS);
        assertTrue(location.biomes().isPresent());
        var located = Round6Compat.locatedAt(location);
        assertTrue(located.player().isPresent());
        assertNotNull(Round6Compat.filledBucket(null));
        assertTrue(Round6Compat.fishedItem(null, null, null).entity().isEmpty());
    }

    @Test
    void aChangedConstructorLookedUpReflectivelyAnswersTheStandIn() throws Exception {
        var c = legacyconnector.v1_20_1.Early1201.classGetDeclaredConstructor(net.minecraft.client.resources.model.ModelBakery.ModelBakerImpl.class,
                net.minecraft.client.resources.model.ModelBakery.class, java.util.function.BiFunction.class, net.minecraft.resources.ResourceLocation.class);
        assertEquals(LegacyModelBakerImpl.class, c.getDeclaringClass());
    }

    @Test
    void wrappedVanillaEnchantmentsHaveTheir1201Category() {
        assertEquals(LegacyEnchantmentCategory.DIGGER, LegacyEnchantment.categoryOf(net.minecraft.resources.ResourceLocation.withDefaultNamespace("efficiency")));
        assertEquals(LegacyEnchantmentCategory.ARMOR_FEET, LegacyEnchantment.categoryOf(net.minecraft.resources.ResourceLocation.withDefaultNamespace("feather_falling")));
        assertEquals(LegacyEnchantmentCategory.BREAKABLE, LegacyEnchantment.categoryOf(net.minecraft.resources.ResourceLocation.withDefaultNamespace("mending")));
        assertEquals(LegacyEnchantmentCategory.BREAKABLE, LegacyEnchantment.categoryOf(net.minecraft.resources.ResourceLocation.withDefaultNamespace("density")));
        assertNotNull(LegacyEnchantment.ofId(net.minecraft.resources.ResourceLocation.withDefaultNamespace("sharpness")).category);
    }

    @Test
    void defaultDurabilityKeepsADurabilityAlreadySet() throws Exception {
        assertEquals(500, components(MiscCompat.defaultDurability(new Item.Properties().durability(500), 30)).get(DataComponents.MAX_DAMAGE));
        assertEquals(30, components(MiscCompat.defaultDurability(new Item.Properties(), 30)).get(DataComponents.MAX_DAMAGE));
        assertFalse(components(MiscCompat.defaultDurability(new Item.Properties(), 0)).has(DataComponents.MAX_DAMAGE));
    }

    @Test
    void aStrictIngredientCarriesOnlyTheStacksOwnComponents() {
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("x"));
        var ingredient = RoundCompat.strictIngredient(sword);
        assertTrue(ingredient.test(sword.copy()));
        assertFalse(ingredient.test(new ItemStack(Items.DIAMOND_SWORD)));
        var custom = (net.neoforged.neoforge.common.crafting.DataComponentIngredient) ingredient.getCustomIngredient();
        assertTrue(custom.components().asPatch().get(DataComponents.MAX_DAMAGE) == null);
    }

    @Test
    void recipeResultsAlsoAnswerThe1201Keys() {
        var recipe = com.google.gson.JsonParser.parseString(
                "{\"type\":\"minecraft:crafting_shaped\",\"result\":{\"id\":\"minecraft:stick\",\"count\":2,"
                        + "\"components\":{\"minecraft:custom_data\":{\"a\":1}}}}").getAsJsonObject();
        var files = new java.util.HashMap<net.minecraft.resources.ResourceLocation, com.google.gson.JsonElement>();
        files.put(net.minecraft.resources.ResourceLocation.withDefaultNamespace("r"), recipe);
        RecipeCompat.addLegacyResultKeys(files);
        var result = recipe.getAsJsonObject("result");
        assertEquals("minecraft:stick", result.get("item").getAsString());
        assertEquals("minecraft:stick", result.get("id").getAsString());
        assertEquals(1, result.getAsJsonObject("nbt").get("a").getAsInt());
    }

    @Test
    void vanillaEnchantmentIdsAnswerBeforeAWorldExists() {
        var registry = HolderCompat.enchantmentRegistry();
        var unbreaking = net.minecraft.resources.ResourceLocation.withDefaultNamespace("unbreaking");
        Object found = registry.get(unbreaking);
        assertNotNull(found, "1.20.1 had vanilla enchantments from the start");
        assertEquals(unbreaking, ((LegacyEnchantment) found).wrappedId());
        assertTrue(registry.containsKey(unbreaking));
        assertNull(registry.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace("no_such_enchantment")));
    }

    @Test
    void theLegacyDataFixerIsStillADataFixerUpper() {
        var fixer = LegacyDataVersion.dataFixer();
        assertTrue(fixer instanceof com.mojang.datafixers.DataFixerUpper, "mods tell the vanilla fixer by its type");
        assertNotNull(fixer.getSchema(com.mojang.datafixers.DataFixUtils.makeKey(3465)));
    }

    /** A mod's painting variant (a static registry in 1.20.1, data-driven in 1.21.1) becomes a data file of the generated pack. */
    @Test
    void deferredEntriesOfADataDrivenRegistryBecomeDataFiles() {
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("paintmod", "sunset");
        DataDrivenEntries1201.record(net.minecraft.core.registries.Registries.PAINTING_VARIANT, id,
                () -> new net.minecraft.world.entity.decoration.PaintingVariant(2, 1, id));
        DataDrivenEntries1201.record(net.minecraft.core.registries.Registries.ITEM, id, () -> null);
        var out = new java.util.HashMap<String, java.util.function.Supplier<byte[]>>();
        DataDrivenEntries1201.contribute(net.minecraft.server.packs.PackType.SERVER_DATA, out);
        var file = out.get("data/paintmod/painting_variant/sunset.json");
        assertNotNull(file, "the painting variant is a data file");
        var json = com.google.gson.JsonParser.parseString(new String(file.get(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals("paintmod:sunset", json.get("asset_id").getAsString());
        assertEquals(2, json.get("width").getAsInt());
        assertTrue(out.keySet().stream().noneMatch(k -> k.contains("/item/")), "a built-in registry's entries are not data");
    }

    /** 1.20.1's minecraft:sweeping is minecraft:sweeping_edge in 1.21.1: an id from a mod's config still finds it. */
    @Test
    void theOldSweepingIdNamesSweepingEdge() {
        assertEquals(net.minecraft.resources.ResourceLocation.withDefaultNamespace("sweeping_edge"),
                HolderCompat.renamedEnchantmentId(net.minecraft.resources.ResourceLocation.withDefaultNamespace("sweeping")));
        var other = net.minecraft.resources.ResourceLocation.withDefaultNamespace("sharpness");
        assertSame(other, HolderCompat.renamedEnchantmentId(other));
    }

    /** A mod's own 1.20.1-signature getAllEnchantments override answers a call made through its interface (IItemExtension has no such method). */
    public static final class OwnEnchantments {
        static final java.util.Map<LegacyEnchantment, Integer> MAP = new java.util.HashMap<>();

        public java.util.Map<LegacyEnchantment, Integer> getAllEnchantments(net.minecraft.world.item.ItemStack stack) {
            return MAP;
        }
    }

    @Test
    void anInterfaceCallReachesTheModsOwnGetAllEnchantments() {
        assertSame(OwnEnchantments.MAP, Round17Compat.extensionAllEnchantments(new OwnEnchantments(), null));
    }
}
