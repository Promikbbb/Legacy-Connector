package org.kylepitcock.legacyconnector.v1_20_1.compat;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/**
 * Farmer's Delight 1.20.1's {@code vectorwing.farmersdelight.common.tag.ForgeTags}, which its 1.21.1 build dropped (its tags are {@code CommonTags}
 * now): mods built against the 1.20.1 library read these fields (lib-classes.tsv renames the class here). Each {@code forge:} tag is the 1.21.1 tag
 * that holds the same things: Farmer's Delight's own {@code c:} tags (several renamed: {@code raw_beef} is {@code foods/raw_beef},
 * {@code tools/knives} is {@code tools/knife}, {@code salad_ingredients} is {@code foods/leafy_green}), NeoForge's convention tags
 * ({@code foods/berry}, {@code drinks/milk}, {@code foods/vegetable}...) or vanilla's ({@code minecraft:axes}); any other keeps the {@code c:}
 * spelling that converted data uses. Without an exact counterpart: {@code raw_fishes/tropical_fish} reads all raw fish, and {@code seeds/<crop>}
 * keeps its own (empty) tag, the 1.21.1 build putting its seeds in {@code c:seeds} only. Generated from the 1.20.1 class's paths.
 */
public final class FarmersDelightForgeTags {
    private FarmersDelightForgeTags() {}

    private static <T> TagKey<T> tag(ResourceKey<? extends Registry<T>> registry, String namespace, String path) {
        return TagKey.create(registry, ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    /** {@code forge:mineable/knife} */
    public static final TagKey<Block> MINEABLE_WITH_KNIFE = tag(Registries.BLOCK, "c", "mineable/knife");
    /** {@code forge:storage_blocks/carrot} */
    public static final TagKey<Block> STORAGE_BLOCKS_CARROT = tag(Registries.BLOCK, "c", "storage_blocks/carrot");
    /** {@code forge:storage_blocks/potato} */
    public static final TagKey<Block> STORAGE_BLOCKS_POTATO = tag(Registries.BLOCK, "c", "storage_blocks/potato");
    /** {@code forge:storage_blocks/beetroot} */
    public static final TagKey<Block> STORAGE_BLOCKS_BEETROOT = tag(Registries.BLOCK, "c", "storage_blocks/beetroot");
    /** {@code forge:storage_blocks/cabbage} */
    public static final TagKey<Block> STORAGE_BLOCKS_CABBAGE = tag(Registries.BLOCK, "c", "storage_blocks/cabbage");
    /** {@code forge:storage_blocks/tomato} */
    public static final TagKey<Block> STORAGE_BLOCKS_TOMATO = tag(Registries.BLOCK, "c", "storage_blocks/tomato");
    /** {@code forge:storage_blocks/onion} */
    public static final TagKey<Block> STORAGE_BLOCKS_ONION = tag(Registries.BLOCK, "c", "storage_blocks/onion");
    /** {@code forge:storage_blocks/rice} */
    public static final TagKey<Block> STORAGE_BLOCKS_RICE = tag(Registries.BLOCK, "c", "storage_blocks/rice");
    /** {@code forge:storage_blocks/rice_panicle} */
    public static final TagKey<Block> STORAGE_BLOCKS_RICE_PANICLE = tag(Registries.BLOCK, "c", "storage_blocks/rice_panicle");
    /** {@code forge:storage_blocks/straw} */
    public static final TagKey<Block> STORAGE_BLOCKS_STRAW = tag(Registries.BLOCK, "c", "storage_blocks/straw");
    /** {@code forge:berries} */
    public static final TagKey<Item> BERRIES = tag(Registries.ITEM, "c", "foods/berry");
    /** {@code forge:bread} */
    public static final TagKey<Item> BREAD = tag(Registries.ITEM, "c", "foods/bread");
    /** {@code forge:bread/wheat} */
    public static final TagKey<Item> BREAD_WHEAT = tag(Registries.ITEM, "c", "foods/bread");
    /** {@code forge:cooked_bacon} */
    public static final TagKey<Item> COOKED_BACON = tag(Registries.ITEM, "c", "foods/cooked_bacon");
    /** {@code forge:cooked_beef} */
    public static final TagKey<Item> COOKED_BEEF = tag(Registries.ITEM, "c", "foods/cooked_beef");
    /** {@code forge:cooked_chicken} */
    public static final TagKey<Item> COOKED_CHICKEN = tag(Registries.ITEM, "c", "foods/cooked_chicken");
    /** {@code forge:cooked_pork} */
    public static final TagKey<Item> COOKED_PORK = tag(Registries.ITEM, "c", "foods/cooked_pork");
    /** {@code forge:cooked_mutton} */
    public static final TagKey<Item> COOKED_MUTTON = tag(Registries.ITEM, "c", "foods/cooked_mutton");
    /** {@code forge:cooked_eggs} */
    public static final TagKey<Item> COOKED_EGGS = tag(Registries.ITEM, "c", "foods/cooked_egg");
    /** {@code forge:cooked_fishes} */
    public static final TagKey<Item> COOKED_FISHES = tag(Registries.ITEM, "c", "foods/cooked_fish");
    /** {@code forge:cooked_fishes/cod} */
    public static final TagKey<Item> COOKED_FISHES_COD = tag(Registries.ITEM, "c", "foods/cooked_cod");
    /** {@code forge:cooked_fishes/salmon} */
    public static final TagKey<Item> COOKED_FISHES_SALMON = tag(Registries.ITEM, "c", "foods/cooked_salmon");
    /** {@code forge:crops} */
    public static final TagKey<Item> CROPS = tag(Registries.ITEM, "c", "crops");
    /** {@code forge:crops/cabbage} */
    public static final TagKey<Item> CROPS_CABBAGE = tag(Registries.ITEM, "c", "crops/cabbage");
    /** {@code forge:crops/onion} */
    public static final TagKey<Item> CROPS_ONION = tag(Registries.ITEM, "c", "crops/onion");
    /** {@code forge:crops/rice} */
    public static final TagKey<Item> CROPS_RICE = tag(Registries.ITEM, "c", "crops/rice");
    /** {@code forge:crops/tomato} */
    public static final TagKey<Item> CROPS_TOMATO = tag(Registries.ITEM, "c", "crops/tomato");
    /** {@code forge:dough} */
    public static final TagKey<Item> DOUGH = tag(Registries.ITEM, "c", "foods/dough");
    /** {@code forge:dough/wheat} */
    public static final TagKey<Item> DOUGH_WHEAT = tag(Registries.ITEM, "c", "foods/dough/wheat");
    /** {@code forge:eggs} */
    public static final TagKey<Item> EGGS = tag(Registries.ITEM, "c", "eggs");
    /** {@code forge:grain} */
    public static final TagKey<Item> GRAIN = tag(Registries.ITEM, "c", "crops/grain");
    /** {@code forge:grain/wheat} */
    public static final TagKey<Item> GRAIN_WHEAT = tag(Registries.ITEM, "c", "crops/wheat");
    /** {@code forge:grain/rice} */
    public static final TagKey<Item> GRAIN_RICE = tag(Registries.ITEM, "c", "crops/rice");
    /** {@code forge:milk} */
    public static final TagKey<Item> MILK = tag(Registries.ITEM, "c", "drinks/milk");
    /** {@code forge:milk/milk} */
    public static final TagKey<Item> MILK_BUCKET = tag(Registries.ITEM, "c", "buckets/milk");
    /** {@code forge:milk/milk_bottle} */
    public static final TagKey<Item> MILK_BOTTLE = tag(Registries.ITEM, "c", "drinks/milk");
    /** {@code forge:pasta} */
    public static final TagKey<Item> PASTA = tag(Registries.ITEM, "c", "foods/pasta");
    /** {@code forge:pasta/raw_pasta} */
    public static final TagKey<Item> PASTA_RAW_PASTA = tag(Registries.ITEM, "c", "foods/pasta");
    /** {@code forge:raw_bacon} */
    public static final TagKey<Item> RAW_BACON = tag(Registries.ITEM, "c", "foods/raw_bacon");
    /** {@code forge:raw_beef} */
    public static final TagKey<Item> RAW_BEEF = tag(Registries.ITEM, "c", "foods/raw_beef");
    /** {@code forge:raw_chicken} */
    public static final TagKey<Item> RAW_CHICKEN = tag(Registries.ITEM, "c", "foods/raw_chicken");
    /** {@code forge:raw_pork} */
    public static final TagKey<Item> RAW_PORK = tag(Registries.ITEM, "c", "foods/raw_pork");
    /** {@code forge:raw_mutton} */
    public static final TagKey<Item> RAW_MUTTON = tag(Registries.ITEM, "c", "foods/raw_mutton");
    /** {@code forge:raw_fishes} */
    public static final TagKey<Item> RAW_FISHES = tag(Registries.ITEM, "c", "foods/raw_fish");
    /** {@code forge:raw_fishes/cod} */
    public static final TagKey<Item> RAW_FISHES_COD = tag(Registries.ITEM, "c", "foods/raw_cod");
    /** {@code forge:raw_fishes/salmon} */
    public static final TagKey<Item> RAW_FISHES_SALMON = tag(Registries.ITEM, "c", "foods/raw_salmon");
    /** {@code forge:raw_fishes/tropical_fish} */
    public static final TagKey<Item> RAW_FISHES_TROPICAL = tag(Registries.ITEM, "c", "foods/raw_fish");
    /** {@code forge:salad_ingredients} */
    public static final TagKey<Item> SALAD_INGREDIENTS = tag(Registries.ITEM, "c", "foods/leafy_green");
    /** {@code forge:salad_ingredients/cabbage} */
    public static final TagKey<Item> SALAD_INGREDIENTS_CABBAGE = tag(Registries.ITEM, "c", "foods/cabbage");
    /** {@code forge:seeds} */
    public static final TagKey<Item> SEEDS = tag(Registries.ITEM, "c", "seeds");
    /** {@code forge:seeds/cabbage} */
    public static final TagKey<Item> SEEDS_CABBAGE = tag(Registries.ITEM, "c", "seeds/cabbage");
    /** {@code forge:seeds/rice} */
    public static final TagKey<Item> SEEDS_RICE = tag(Registries.ITEM, "c", "seeds/rice");
    /** {@code forge:seeds/tomato} */
    public static final TagKey<Item> SEEDS_TOMATO = tag(Registries.ITEM, "c", "seeds/tomato");
    /** {@code forge:vegetables} */
    public static final TagKey<Item> VEGETABLES = tag(Registries.ITEM, "c", "foods/vegetable");
    /** {@code forge:vegetables/beetroot} */
    public static final TagKey<Item> VEGETABLES_BEETROOT = tag(Registries.ITEM, "c", "crops/beetroot");
    /** {@code forge:vegetables/carrot} */
    public static final TagKey<Item> VEGETABLES_CARROT = tag(Registries.ITEM, "c", "crops/carrot");
    /** {@code forge:vegetables/onion} */
    public static final TagKey<Item> VEGETABLES_ONION = tag(Registries.ITEM, "c", "foods/onion");
    /** {@code forge:vegetables/potato} */
    public static final TagKey<Item> VEGETABLES_POTATO = tag(Registries.ITEM, "c", "crops/potato");
    /** {@code forge:vegetables/tomato} */
    public static final TagKey<Item> VEGETABLES_TOMATO = tag(Registries.ITEM, "c", "foods/tomato");
    /** {@code forge:tools} */
    public static final TagKey<Item> TOOLS = tag(Registries.ITEM, "c", "tools");
    /** {@code forge:tools/axes} */
    public static final TagKey<Item> TOOLS_AXES = tag(Registries.ITEM, "minecraft", "axes");
    /** {@code forge:tools/knives} */
    public static final TagKey<Item> TOOLS_KNIVES = tag(Registries.ITEM, "c", "tools/knife");
    /** {@code forge:tools/pickaxes} */
    public static final TagKey<Item> TOOLS_PICKAXES = tag(Registries.ITEM, "minecraft", "pickaxes");
    /** {@code forge:tools/shovels} */
    public static final TagKey<Item> TOOLS_SHOVELS = tag(Registries.ITEM, "minecraft", "shovels");
    /** {@code forge:buckets/water} */
    public static final TagKey<Item> BUCKETS_WATER = tag(Registries.ITEM, "c", "buckets/water");
    /** {@code forge:storage_blocks/carrot} */
    public static final TagKey<Item> STORAGE_BLOCKS_ITEM_CARROT = tag(Registries.ITEM, "c", "storage_blocks/carrot");
    /** {@code forge:storage_blocks/potato} */
    public static final TagKey<Item> STORAGE_BLOCKS_ITEM_POTATO = tag(Registries.ITEM, "c", "storage_blocks/potato");
    /** {@code forge:storage_blocks/beetroot} */
    public static final TagKey<Item> STORAGE_BLOCKS_ITEM_BEETROOT = tag(Registries.ITEM, "c", "storage_blocks/beetroot");
    /** {@code forge:storage_blocks/cabbage} */
    public static final TagKey<Item> STORAGE_BLOCKS_ITEM_CABBAGE = tag(Registries.ITEM, "c", "storage_blocks/cabbage");
    /** {@code forge:storage_blocks/tomato} */
    public static final TagKey<Item> STORAGE_BLOCKS_ITEM_TOMATO = tag(Registries.ITEM, "c", "storage_blocks/tomato");
    /** {@code forge:storage_blocks/onion} */
    public static final TagKey<Item> STORAGE_BLOCKS_ITEM_ONION = tag(Registries.ITEM, "c", "storage_blocks/onion");
    /** {@code forge:storage_blocks/rice} */
    public static final TagKey<Item> STORAGE_BLOCKS_ITEM_RICE = tag(Registries.ITEM, "c", "storage_blocks/rice");
    /** {@code forge:storage_blocks/rice_panicle} */
    public static final TagKey<Item> STORAGE_BLOCKS_ITEM_RICE_PANICLE = tag(Registries.ITEM, "c", "storage_blocks/rice_panicle");
    /** {@code forge:storage_blocks/straw} */
    public static final TagKey<Item> STORAGE_BLOCKS_ITEM_STRAW = tag(Registries.ITEM, "c", "storage_blocks/straw");
}
