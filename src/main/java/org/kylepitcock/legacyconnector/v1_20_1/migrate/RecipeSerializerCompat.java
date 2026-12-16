package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSyntaxException;
import com.mojang.serialization.JsonOps;
import java.util.Map;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleItemRecipe;

/**
 * The 1.20.1 JSON / network methods of the vanilla recipe serializers ({@code ShapedRecipe.Serializer.fromJson(id, json)} and so on), driven from the
 * 1.21.1 codec and stream codec of the same serializer, and the static JSON helpers of {@code ShapedRecipe} (see {@code mc-calls.tsv}). A mod serializer
 * that extends a vanilla one and overrides {@code fromJson} keeps its override: normal calls reach it through {@link RecipeCompat}, and a
 * {@code super.fromJson} call lands here and reads the vanilla form.
 */
public final class RecipeSerializerCompat {
    private RecipeSerializerCompat() {}

    // ------------------------------------------------------------------ the codec pair behind a serializer
    //
    // These methods are what a mod's super.fromJson / super.fromNetwork / super.toNetwork lands on, so the codec pair must be the VANILLA class's own,
    // never serializer.codec() / streamCodec(): on a mod subclass those are the translator's overrides (RecipeCompat.codec / streamCodec), which call
    // the mod's fromJson again, and that calls super.fromJson again, until a StackOverflowError (Dank Storage's upgrade, LaserIO's card clearing and
    // Corail Woodcutter's recipes were lost that way, at about half a second each on every data pack load).

    @SuppressWarnings({"unchecked", "rawtypes"})
    static Object readJson(com.mojang.serialization.MapCodec codec, JsonObject json) {
        com.mojang.serialization.DataResult<Object> r = codec.codec().parse(MigrateContext.registries().createSerializationContext(JsonOps.INSTANCE), legacyResult(json));
        return r.getOrThrow(msg -> new JsonParseException(String.valueOf(msg)));
    }

    /** The codec a {@code SingleItemRecipe.Serializer} built from its own recipe factory (an instance field of the vanilla class, not the virtual {@code codec()}). */
    private static com.mojang.serialization.MapCodec singleCodec(SingleItemRecipe.Serializer<?> s) {
        return vanillaField(s, com.mojang.serialization.MapCodec.class);
    }

    private static StreamCodec singleStreamCodec(SingleItemRecipe.Serializer<?> s) {
        return vanillaField(s, StreamCodec.class);
    }

    private static <T> T vanillaField(SingleItemRecipe.Serializer<?> s, Class<T> type) {
        for (java.lang.reflect.Field f : SingleItemRecipe.Serializer.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || !type.isAssignableFrom(f.getType())) continue;
            try {
                f.setAccessible(true);
                Object v = f.get(s);
                if (type.isInstance(v)) return type.cast(v);
            } catch (ReflectiveOperationException | RuntimeException e) {
                throw new IllegalStateException("SingleItemRecipe.Serializer has no readable " + type.getSimpleName() + " field", e);
            }
        }
        throw new IllegalStateException("SingleItemRecipe.Serializer has no " + type.getSimpleName() + " field");
    }

    /**
     * The 1.20.1 result forms read as the 1.21.1 item stack: {@code {"item": id, "count": n}} becomes {@code {"id": id, "count": n}}, and the bare item name
     * of a single-item recipe (with a sibling {@code "count"}) becomes the same object. NBT of a 1.20.1 result is carried as a custom data component.
     */
    public static JsonObject legacyResult(JsonObject json) {
        JsonElement result = json.get("result");
        if (result == null) return json;
        JsonObject copy = json.deepCopy();
        if (result.isJsonPrimitive()) {
            JsonObject stack = new JsonObject();
            stack.addProperty("id", result.getAsString());
            if (json.has("count")) stack.add("count", json.get("count"));
            copy.add("result", stack);
        } else if (result.isJsonObject() && result.getAsJsonObject().has("item") && !result.getAsJsonObject().has("id")) {
            JsonObject stack = result.getAsJsonObject().deepCopy();
            stack.add("id", stack.remove("item"));
            if (stack.has("nbt")) {
                JsonObject components = new JsonObject();
                JsonElement nbt = stack.remove("nbt");
                // SNBT text, or the NBT written as a JSON object (Forge read both)
                components.addProperty("minecraft:custom_data", nbt.isJsonPrimitive() ? nbt.getAsString()
                        : legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.getNBT(nbt).toString());
                stack.add("components", components);
            }
            copy.add("result", stack);
        }
        return copy;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static Object readNetwork(StreamCodec codec, FriendlyByteBuf buf) {
        RegistryFriendlyByteBuf reg = Round3Compat.registryBuffer(buf);
        int before = reg.readerIndex();
        Object recipe = codec.decode(reg);
        // the bytes were copied when the buffer was not registry-aware: the caller's buffer has to move on too
        if (reg != buf) buf.readerIndex(buf.readerIndex() + (reg.readerIndex() - before));
        return recipe;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void writeNetwork(StreamCodec codec, FriendlyByteBuf buf, Object recipe) {
        if (buf instanceof RegistryFriendlyByteBuf reg) {
            codec.encode(reg, recipe);
            return;
        }
        RegistryFriendlyByteBuf out = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), MigrateContext.registries());
        codec.encode(out, recipe);
        buf.writeBytes(out);
    }

    // ------------------------------------------------------------------ ShapedRecipe.Serializer (its codecs are constants: the registered instance's)

    public static ShapedRecipe shapedFromJson(ShapedRecipe.Serializer s, ResourceLocation id, JsonObject json) {
        return (ShapedRecipe) readJson(RecipeSerializer.SHAPED_RECIPE.codec(), json);
    }

    public static ShapedRecipe shapedFromNetwork(ShapedRecipe.Serializer s, ResourceLocation id, FriendlyByteBuf buf) {
        return (ShapedRecipe) readNetwork(RecipeSerializer.SHAPED_RECIPE.streamCodec(), buf);
    }

    public static void shapedToNetwork(ShapedRecipe.Serializer s, FriendlyByteBuf buf, ShapedRecipe recipe) {
        writeNetwork(RecipeSerializer.SHAPED_RECIPE.streamCodec(), buf, recipe);
    }

    // ------------------------------------------------------------------ ShapelessRecipe.Serializer (constants too)

    public static ShapelessRecipe shapelessFromJson(ShapelessRecipe.Serializer s, ResourceLocation id, JsonObject json) {
        return (ShapelessRecipe) readJson(RecipeSerializer.SHAPELESS_RECIPE.codec(), json);
    }

    public static ShapelessRecipe shapelessFromNetwork(ShapelessRecipe.Serializer s, ResourceLocation id, FriendlyByteBuf buf) {
        return (ShapelessRecipe) readNetwork(RecipeSerializer.SHAPELESS_RECIPE.streamCodec(), buf);
    }

    public static void shapelessToNetwork(ShapelessRecipe.Serializer s, FriendlyByteBuf buf, ShapelessRecipe recipe) {
        writeNetwork(RecipeSerializer.SHAPELESS_RECIPE.streamCodec(), buf, recipe);
    }

    // ------------------------------------------------------------------ SingleItemRecipe.Serializer (codecs built per instance from its factory)

    public static SingleItemRecipe singleFromJson(SingleItemRecipe.Serializer<?> s, ResourceLocation id, JsonObject json) {
        return (SingleItemRecipe) readJson(singleCodec(s), json);
    }

    public static SingleItemRecipe singleFromNetwork(SingleItemRecipe.Serializer<?> s, ResourceLocation id, FriendlyByteBuf buf) {
        return (SingleItemRecipe) readNetwork(singleStreamCodec(s), buf);
    }

    public static void singleToNetwork(SingleItemRecipe.Serializer<?> s, FriendlyByteBuf buf, SingleItemRecipe recipe) {
        writeNetwork(singleStreamCodec(s), buf, recipe);
    }

    // ------------------------------------------------------------------ the other vanilla serializers a mod may extend
    //
    // 1.20.1's SimpleCookingSerializer, SimpleCraftingRecipeSerializer and the two smithing serializers had fromJson / fromNetwork / toNetwork too; a mod's
    // super call names them with the erased return type (AbstractCookingRecipe, CraftingRecipe, ...), which no RecipeSerializer row matches. As above, a super
    // call reads with the codecs the vanilla class itself holds (instance fields of the cooking and crafting serializers, constants of the smithing ones), never
    // the virtual codec() that leads back into the mod's override. A call that is not a super call (a field typed with the vanilla class) dispatches as usual.

    /**
     * The codec of type {@code type} that the game class {@code vanilla} (or a game class above it) holds for {@code self}: an instance field first, else a
     * constant. Null when there is none.
     */
    static <T> T gameCodec(Class<?> vanilla, Object self, Class<T> type) {
        for (Class<?> c = vanilla; c != null && c.getName().startsWith("net.minecraft."); c = c.getSuperclass()) {
            for (boolean statics : new boolean[] {false, true}) {
                for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                    if (!type.isAssignableFrom(f.getType()) || java.lang.reflect.Modifier.isStatic(f.getModifiers()) != statics) continue;
                    if (!statics && !c.isInstance(self)) continue;
                    try {
                        f.setAccessible(true);
                        Object v = f.get(statics ? null : self);
                        if (type.isInstance(v)) return type.cast(v);
                    } catch (ReflectiveOperationException | RuntimeException ignored) {
                        // next field
                    }
                }
            }
        }
        return null;
    }

    /** The nearest superclass of {@code c} (or {@code c} itself) that is a game class, or null. */
    static Class<?> nearestGameClass(Class<?> c) {
        for (; c != null && c != Object.class; c = c.getSuperclass()) if (c.getName().startsWith("net.minecraft.")) return c;
        return null;
    }

    private static <T> T requireGameCodec(Class<?> vanilla, Object self, Class<T> type) {
        T codec = gameCodec(vanilla, self, type);
        if (codec == null) throw new IllegalStateException(vanilla.getName() + " holds no " + type.getSimpleName());
        return codec;
    }

    private static Object superJson(Class<?> vanilla, Object self, JsonObject json) {
        return readJson(requireGameCodec(vanilla, self, com.mojang.serialization.MapCodec.class), json);
    }

    private static Object superRead(Class<?> vanilla, Object self, FriendlyByteBuf buf) {
        return readNetwork(requireGameCodec(vanilla, self, StreamCodec.class), buf);
    }

    private static void superWrite(Class<?> vanilla, Object self, FriendlyByteBuf buf, Object recipe) {
        writeNetwork(requireGameCodec(vanilla, self, StreamCodec.class), buf, recipe);
    }

    public static net.minecraft.world.item.crafting.AbstractCookingRecipe cookingFromJson(net.minecraft.world.item.crafting.SimpleCookingSerializer<?> s, ResourceLocation id, JsonObject json) {
        return (net.minecraft.world.item.crafting.AbstractCookingRecipe) superJson(net.minecraft.world.item.crafting.SimpleCookingSerializer.class, s, json);
    }

    public static net.minecraft.world.item.crafting.AbstractCookingRecipe cookingFromNetwork(net.minecraft.world.item.crafting.SimpleCookingSerializer<?> s, ResourceLocation id, FriendlyByteBuf buf) {
        return (net.minecraft.world.item.crafting.AbstractCookingRecipe) superRead(net.minecraft.world.item.crafting.SimpleCookingSerializer.class, s, buf);
    }

    public static void cookingToNetwork(net.minecraft.world.item.crafting.SimpleCookingSerializer<?> s, FriendlyByteBuf buf, net.minecraft.world.item.crafting.AbstractCookingRecipe recipe) {
        superWrite(net.minecraft.world.item.crafting.SimpleCookingSerializer.class, s, buf, recipe);
    }

    public static net.minecraft.world.item.crafting.CraftingRecipe craftingFromJson(net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<?> s, ResourceLocation id, JsonObject json) {
        return (net.minecraft.world.item.crafting.CraftingRecipe) superJson(net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer.class, s, json);
    }

    public static net.minecraft.world.item.crafting.CraftingRecipe craftingFromNetwork(net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<?> s, ResourceLocation id, FriendlyByteBuf buf) {
        return (net.minecraft.world.item.crafting.CraftingRecipe) superRead(net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer.class, s, buf);
    }

    public static void craftingToNetwork(net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<?> s, FriendlyByteBuf buf, net.minecraft.world.item.crafting.CraftingRecipe recipe) {
        superWrite(net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer.class, s, buf, recipe);
    }

    public static net.minecraft.world.item.crafting.SmithingTransformRecipe smithingTransformFromJson(net.minecraft.world.item.crafting.SmithingTransformRecipe.Serializer s, ResourceLocation id, JsonObject json) {
        return (net.minecraft.world.item.crafting.SmithingTransformRecipe) superJson(net.minecraft.world.item.crafting.SmithingTransformRecipe.Serializer.class, s, json);
    }

    public static net.minecraft.world.item.crafting.SmithingTransformRecipe smithingTransformFromNetwork(net.minecraft.world.item.crafting.SmithingTransformRecipe.Serializer s, ResourceLocation id, FriendlyByteBuf buf) {
        return (net.minecraft.world.item.crafting.SmithingTransformRecipe) superRead(net.minecraft.world.item.crafting.SmithingTransformRecipe.Serializer.class, s, buf);
    }

    public static void smithingTransformToNetwork(net.minecraft.world.item.crafting.SmithingTransformRecipe.Serializer s, FriendlyByteBuf buf, net.minecraft.world.item.crafting.SmithingTransformRecipe recipe) {
        superWrite(net.minecraft.world.item.crafting.SmithingTransformRecipe.Serializer.class, s, buf, recipe);
    }

    public static net.minecraft.world.item.crafting.SmithingTrimRecipe smithingTrimFromJson(net.minecraft.world.item.crafting.SmithingTrimRecipe.Serializer s, ResourceLocation id, JsonObject json) {
        return (net.minecraft.world.item.crafting.SmithingTrimRecipe) superJson(net.minecraft.world.item.crafting.SmithingTrimRecipe.Serializer.class, s, json);
    }

    public static net.minecraft.world.item.crafting.SmithingTrimRecipe smithingTrimFromNetwork(net.minecraft.world.item.crafting.SmithingTrimRecipe.Serializer s, ResourceLocation id, FriendlyByteBuf buf) {
        return (net.minecraft.world.item.crafting.SmithingTrimRecipe) superRead(net.minecraft.world.item.crafting.SmithingTrimRecipe.Serializer.class, s, buf);
    }

    public static void smithingTrimToNetwork(net.minecraft.world.item.crafting.SmithingTrimRecipe.Serializer s, FriendlyByteBuf buf, net.minecraft.world.item.crafting.SmithingTrimRecipe recipe) {
        superWrite(net.minecraft.world.item.crafting.SmithingTrimRecipe.Serializer.class, s, buf, recipe);
    }

    // virtual calls through a field typed with one of these classes (not super calls): the object's own (legacy or modern) method, as RecipeCompat dispatches

    public static net.minecraft.world.item.crafting.AbstractCookingRecipe cookingFromJsonVirtual(net.minecraft.world.item.crafting.SimpleCookingSerializer<?> s, ResourceLocation id, JsonObject json) {
        return (net.minecraft.world.item.crafting.AbstractCookingRecipe) RecipeCompat.fromJson(s, id, json);
    }

    public static net.minecraft.world.item.crafting.AbstractCookingRecipe cookingFromNetworkVirtual(net.minecraft.world.item.crafting.SimpleCookingSerializer<?> s, ResourceLocation id, FriendlyByteBuf buf) {
        return (net.minecraft.world.item.crafting.AbstractCookingRecipe) RecipeCompat.fromNetwork(s, id, buf);
    }

    public static net.minecraft.world.item.crafting.CraftingRecipe craftingFromJsonVirtual(net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<?> s, ResourceLocation id, JsonObject json) {
        return (net.minecraft.world.item.crafting.CraftingRecipe) RecipeCompat.fromJson(s, id, json);
    }

    public static net.minecraft.world.item.crafting.CraftingRecipe craftingFromNetworkVirtual(net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<?> s, ResourceLocation id, FriendlyByteBuf buf) {
        return (net.minecraft.world.item.crafting.CraftingRecipe) RecipeCompat.fromNetwork(s, id, buf);
    }

    // ------------------------------------------------------------------ ShapedRecipe statics (1.20.1 JSON helpers, same rules as vanilla 1.20.1)

    /** {@code ShapedRecipe.setCraftingSize(width, height)}: moved to the pattern class. */
    public static void setCraftingSize(int width, int height) {
        ShapedRecipePattern.setCraftingSize(width, height);
    }

    /** {@code ShapedRecipe.itemFromJson(json)}: the item named by {@code "item"}. */
    public static Item itemFromJson(JsonObject json) {
        String name = GsonHelper.getAsString(json, "item");
        Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(name))
                .orElseThrow(() -> new JsonSyntaxException("Unknown item '" + name + "'"));
        if (item == net.minecraft.world.item.Items.AIR) throw new JsonSyntaxException("Invalid item: " + name);
        return item;
    }

    /** {@code ShapedRecipe.patternFromJson(array)}: the rows of the pattern, within the crafting grid size. */
    public static String[] patternFromJson(JsonArray array) {
        int maxW = ShapedRecipePattern.getMaxWidth();
        int maxH = ShapedRecipePattern.getMaxHeight();
        String[] rows = new String[array.size()];
        if (rows.length > maxH) throw new JsonSyntaxException("Invalid pattern: too many rows, " + maxH + " is maximum");
        if (rows.length == 0) throw new JsonSyntaxException("Invalid pattern: empty pattern not allowed");
        for (int i = 0; i < rows.length; i++) {
            String row = GsonHelper.convertToString(array.get(i), "pattern[" + i + "]");
            if (row.length() > maxW) throw new JsonSyntaxException("Invalid pattern: too many columns, " + maxW + " is maximum");
            if (i > 0 && rows[0].length() != row.length()) throw new JsonSyntaxException("Invalid pattern: each row must be the same width");
            rows[i] = row;
        }
        return rows;
    }

    /** {@code ShapedRecipe.keyFromJson(json)}: one ingredient per single-character key, a space meaning empty. */
    public static Map<String, Ingredient> keyFromJson(JsonObject json) {
        Map<String, Ingredient> map = new java.util.HashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            if (entry.getKey().length() != 1) throw new JsonSyntaxException("Invalid key entry: '" + entry.getKey() + "' is an invalid symbol (must be 1 character only).");
            if (" ".equals(entry.getKey())) throw new JsonSyntaxException("Invalid key entry: ' ' is a reserved symbol.");
            map.put(entry.getKey(), MiscCompat.ingredientFromJson(entry.getValue()));
        }
        map.put(" ", Ingredient.EMPTY);
        return map;
    }

    /** {@code ShapedRecipe.shrink(pattern)}: removes empty leading and trailing rows and columns. */
    public static String[] shrink(String... pattern) {
        int firstCol = Integer.MAX_VALUE;
        int lastCol = 0;
        int leading = 0;
        int trailing = 0;
        for (int i = 0; i < pattern.length; i++) {
            String row = pattern[i];
            firstCol = Math.min(firstCol, firstNonSpace(row));
            int last = lastNonSpace(row);
            lastCol = Math.max(lastCol, last);
            if (last < 0) {
                if (leading == i) leading++;
                trailing++;
            } else {
                trailing = 0;
            }
        }
        if (pattern.length == trailing) return new String[0];
        String[] out = new String[pattern.length - trailing - leading];
        for (int i = 0; i < out.length; i++) out[i] = pattern[i + leading].substring(firstCol, lastCol + 1);
        return out;
    }

    private static int firstNonSpace(String s) {
        int i = 0;
        while (i < s.length() && s.charAt(i) == ' ') i++;
        return i;
    }

    private static int lastNonSpace(String s) {
        int i = s.length() - 1;
        while (i >= 0 && s.charAt(i) == ' ') i--;
        return i;
    }

    /** {@code ShapedRecipe.dissolvePattern(pattern, keys, width, height)}: the ingredient grid of a pattern. */
    public static NonNullList<Ingredient> dissolvePattern(String[] pattern, Map<String, Ingredient> keys, int width, int height) {
        NonNullList<Ingredient> list = NonNullList.withSize(width * height, Ingredient.EMPTY);
        java.util.Set<String> unused = new java.util.HashSet<>(keys.keySet());
        unused.remove(" ");
        for (int y = 0; y < pattern.length; y++) {
            for (int x = 0; x < pattern[y].length(); x++) {
                String key = pattern[y].substring(x, x + 1);
                Ingredient ingredient = keys.get(key);
                if (ingredient == null) throw new JsonSyntaxException("Pattern references symbol '" + key + "' but it's not defined in the key");
                unused.remove(key);
                list.set(x + width * y, ingredient);
            }
        }
        if (!unused.isEmpty()) throw new JsonSyntaxException("Key defines symbols that aren't used in pattern: " + unused);
        return list;
    }
}
