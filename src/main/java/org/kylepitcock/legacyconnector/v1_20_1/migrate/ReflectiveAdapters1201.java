package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.ConfigFormat;
import com.electronwill.nightconfig.core.file.FileConfig;
import com.electronwill.nightconfig.core.io.WritingMode;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;

/**
 * Stand-ins for Forge 1.20.1 members that translated mods look up by REFLECTION ({@code ObfuscationReflectionHelper.findMethod}) and that NeoForge 1.21.1
 * no longer has. The lookup ({@link Round7Compat#findMethod}) hands out one of these static methods; the mod's {@code Method.invoke(receiver, args)} (routed
 * to {@code Reflect1201.methodInvoke}) calls it with the receiver as the first argument. Each stand-in takes the old receiver type first.
 *
 * <p>Known use: libraries that load their common config during mod construction, before FML 4 loads common configs ({@code ModConfig.setConfigData} and
 * {@code ConfigFileTypeHandler.setupConfigFile}, read reflectively by Zeta and similar config helpers).
 */
public final class ReflectiveAdapters1201 {
    private ReflectiveAdapters1201() {}

    /** The stand-in for a reflective lookup, or null when the member has none (the normal lookup runs). */
    public static Method find(Class<?> owner, String name, Class<?>... params) {
        try {
            if (owner == ModConfig.class && "setConfigData".equals(name) && params.length == 1 && params[0] == CommentedConfig.class)
                return ReflectiveAdapters1201.class.getMethod("setConfigData", ModConfig.class, CommentedConfig.class);
            // Forge's private ModConfig.fireEvent(IConfigEvent) (Configured fires a config's loading/reloading event through it)
            if (owner == ModConfig.class && "fireEvent".equals(name) && params.length == 1
                    && params[0] == legacyconnector.v1_20_1.net.minecraftforge.fml.config.IConfigEvent.class)
                return ReflectiveAdapters1201.class.getMethod("fireEvent", ModConfig.class, Object.class);
            if (owner == legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler.class && "setupConfigFile".equals(name) && params.length == 3
                    && params[0] == ModConfig.class && params[1] == Path.class && params[2] == ConfigFormat.class)
                return ReflectiveAdapters1201.class.getMethod("setupConfigFile", legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler.class,
                        ModConfig.class, Path.class, ConfigFormat.class);
            // Forge's RegistryObject is NeoForge's DeferredHolder: its private empty() and updateReference(registry | event) (Registrate reads all three in
            // RegistryEntry's static initializer; one missing lookup fails every Registrate mod)
            if (owner == net.neoforged.neoforge.registries.DeferredHolder.class && "empty".equals(name) && params.length == 0)
                return ReflectiveAdapters1201.class.getMethod("emptyHolder", Object.class);
            if (owner == net.neoforged.neoforge.registries.DeferredHolder.class && "updateReference".equals(name) && params.length == 1)
                return ReflectiveAdapters1201.class.getMethod("updateReference", net.neoforged.neoforge.registries.DeferredHolder.class, Object.class);
            // Forge 36's private GameData.makeRegistry(key, type, defaultKey), called by reflection to make a defaulted registry of a mod's own
            if (owner == net.neoforged.neoforge.registries.GameData.class && "makeRegistry".equals(name) && params.length == 3
                    && params[0] == net.minecraft.resources.ResourceKey.class && params[1] == Class.class && params[2] == String.class)
                return ReflectiveAdapters1201.class.getMethod("gameDataMakeRegistry", Object.class, net.minecraft.resources.ResourceKey.class, Class.class,
                        String.class);
            // 1.20.1's static JSON helpers of ShapedRecipe (keyFromJson, patternFromJson, shrink, dissolvePattern, itemFromJson, itemStackFromJson), looked
            // up by reflection by mods that parse a shaped pattern of their own; a direct call reaches the same stand-ins through mc-calls.tsv
            if (owner == net.minecraft.world.item.crafting.ShapedRecipe.class) {
                Method shaped = shapedStatic(name, params);
                if (shaped != null) return shaped;
            }
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
        return null;
    }

    private static Method shapedStatic(String name, Class<?>[] params) throws NoSuchMethodException {
        String key = name + java.util.Arrays.toString(params);
        return switch (key) {
            case "keyFromJson[class com.google.gson.JsonObject]" -> ReflectiveAdapters1201.class.getMethod("shapedKeyFromJson", Object.class, com.google.gson.JsonObject.class);
            case "patternFromJson[class com.google.gson.JsonArray]" -> ReflectiveAdapters1201.class.getMethod("shapedPatternFromJson", Object.class, com.google.gson.JsonArray.class);
            case "shrink[class [Ljava.lang.String;]" -> ReflectiveAdapters1201.class.getMethod("shapedShrink", Object.class, String[].class);
            case "dissolvePattern[class [Ljava.lang.String;, interface java.util.Map, int, int]" ->
                    ReflectiveAdapters1201.class.getMethod("shapedDissolvePattern", Object.class, String[].class, java.util.Map.class, int.class, int.class);
            case "itemFromJson[class com.google.gson.JsonObject]" -> ReflectiveAdapters1201.class.getMethod("shapedItemFromJson", Object.class, com.google.gson.JsonObject.class);
            case "itemStackFromJson[class com.google.gson.JsonObject]" ->
                    ReflectiveAdapters1201.class.getMethod("shapedItemStackFromJson", Object.class, com.google.gson.JsonObject.class);
            default -> null;
        };
    }

    // ShapedRecipe statics: the first argument is the null receiver of the static call

    public static java.util.Map<String, net.minecraft.world.item.crafting.Ingredient> shapedKeyFromJson(Object none, com.google.gson.JsonObject json) {
        return RecipeSerializerCompat.keyFromJson(json);
    }

    public static String[] shapedPatternFromJson(Object none, com.google.gson.JsonArray array) {
        return RecipeSerializerCompat.patternFromJson(array);
    }

    public static String[] shapedShrink(Object none, String[] pattern) {
        return RecipeSerializerCompat.shrink(pattern);
    }

    public static net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> shapedDissolvePattern(Object none, String[] pattern,
            java.util.Map<String, net.minecraft.world.item.crafting.Ingredient> keys, int width, int height) {
        return RecipeSerializerCompat.dissolvePattern(pattern, keys, width, height);
    }

    public static net.minecraft.world.item.Item shapedItemFromJson(Object none, com.google.gson.JsonObject json) {
        return RecipeSerializerCompat.itemFromJson(json);
    }

    public static net.minecraft.world.item.ItemStack shapedItemStackFromJson(Object none, com.google.gson.JsonObject json) {
        return legacyconnector.v1_20_1.ForgeApi1201.itemStackFromJson(json);
    }

    /**
     * {@code ModConfig.fireEvent(event)} (Forge 1.20.1, private): the config's loading, reloading or unloading event goes to the listeners of the mod that
     * owns the config, as {@code ModContainer.dispatchConfigEvent} does. Forge's {@code IConfigEvent} is unwrapped to the NeoForge event it stands for.
     */
    public static void fireEvent(ModConfig config, Object event) {
        if (config == null) return;
        net.neoforged.fml.ModList.get().getModContainerById(config.getModId()).ifPresent(c -> FacadeCompat.dispatchConfigEvent(c, event));
    }

    /** The members a marker handed out by {@link #missing} stands for (weak identity keys: each lookup gets its own copy of the marker). */
    private static final java.util.Map<Method, String> MISSING = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    private static final java.util.Set<String> MISSING_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The marker method: never called ({@code Early1201.methodInvoke} throws for it first). */
    public static void missingMember() {
        throw new IllegalStateException("missing member marker called directly");
    }

    /**
     * A reflective lookup of a Minecraft or NeoForge member 1.21.1 no longer has: like a direct call to such a member (soft-linked), the lookup
     * succeeds and the call fails. On Forge the lookup found the member; a mod that looks up several members in one static initializer (and calls
     * only some, guarded) failed whole on the first missing one. The answer is a marker; {@code Method.invoke} of it throws
     * {@link SoftLinkException} wrapped in an {@code InvocationTargetException}, as a failing call would.
     */
    public static Method missing(Class<?> owner, String name, Class<?>... params) {
        StringBuilder symbol = new StringBuilder(owner.getName()).append('.').append(name).append('(');
        for (int i = 0; params != null && i < params.length; i++) symbol.append(i == 0 ? "" : ",").append(params[i].getName());
        symbol.append(')');
        Method marker;
        try {
            marker = ReflectiveAdapters1201.class.getMethod("missingMember");
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
        String s = symbol.toString();
        MISSING.put(marker, s);
        if (MISSING_LOGGED.add(s)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/SoftLink").warn(
                "Reflective lookup of {}: missing in 1.21.1, the lookup succeeds and a call fails", s);
        return marker;
    }

    /** The member a marker from {@link #missing} stands for, or null when {@code m} is not one. */
    public static String missingSymbol(Method m) {
        return m.getDeclaringClass() == ReflectiveAdapters1201.class && m.getName().equals("missingMember") ? MISSING.getOrDefault(m, "?") : null;
    }

    /** Made on first use: a holder tries to bind when it is built, which reads the registries (this class also serves the early config lookups). */
    private static final class EmptyHolder {
        static final net.neoforged.neoforge.registries.DeferredHolder<Object, Object> INSTANCE = net.neoforged.neoforge.registries.DeferredHolder.create(
                net.minecraft.resources.ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "empty")),
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "empty"));
    }

    /**
     * {@code RegistryObject.empty()} (Forge 1.20.1, static): the one holder of nothing. It never binds (its registry does not exist), so as on Forge
     * {@code isPresent()} is false and {@code get()} throws. The receiver argument is the {@code null} of the static call.
     */
    public static net.neoforged.neoforge.registries.DeferredHolder<Object, Object> emptyHolder(Object staticReceiver) {
        return EmptyHolder.INSTANCE;
    }

    /**
     * {@code RegistryObject.updateReference(IForgeRegistry | RegisterEvent)} (Forge 1.20.1, package-private): Forge pushed the registered value into the
     * object. A {@code DeferredHolder} looks its value up itself when first read, so there is nothing to push.
     */
    public static void updateReference(net.neoforged.neoforge.registries.DeferredHolder<?, ?> holder, Object registryOrEvent) {
        // bound on access
    }

    /**
     * Forge 36's {@code GameData.makeRegistry(key, type, defaultKey)}: a builder with that name, type and default key (Forge also set the largest id
     * and the wrapper, which every NeoForge registry has). The mod creates it with {@code builder.create()} as usual.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object gameDataMakeRegistry(Object unused, net.minecraft.resources.ResourceKey<?> key, Class<?> type, String defaultKey) {
        return legacyconnector.v1_20_1.net.minecraftforge.registries.RegistryBuilder.of(key.location()).setType((Class) type)
                .setDefaultKey(net.minecraft.resources.ResourceLocation.parse(defaultKey));
    }

    /** Whether a method came from {@link #find}: it is called with the receiver as its first argument. */
    public static boolean isAdapter(Method method) {
        return method.getDeclaringClass() == ReflectiveAdapters1201.class;
    }

    /**
     * {@code ModConfig.setConfigData(CommentedConfig)} (Forge 1.20.1, package-private): the data a mod read itself becomes the spec's loaded config, so its
     * values can be read at once; FML 4 replaces it with its own copy when it loads the config type later. Values the spec does not accept are corrected
     * and saved, as Forge's {@code ModConfig.setConfigData} did through the spec.
     */
    public static void setConfigData(ModConfig config, CommentedConfig data) {
        if (config == null || data == null) return;
        setConfigData(config, data, data instanceof FileConfig file ? file.getNioPath()
                : net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve(config.getFileName()));
    }

    /** {@link #setConfigData(ModConfig, CommentedConfig)} with the file the data is saved to ({@code null}: saving only fires the reloading event). */
    public static void setConfigData(ModConfig config, CommentedConfig data, Path path) {
        if (config == null || data == null) return;
        IConfigSpec spec = config.getSpec();
        IConfigSpec.ILoadedConfig loaded;
        try {
            loaded = (IConfigSpec.ILoadedConfig) loadedConfig().invoke(data, path, config);
        } catch (Throwable t) {
            throw new IllegalStateException("Cannot hand the config data of " + config.getFileName() + " to its spec", t);
        }
        try {
            // Forge's setConfigData replaced the config's data: getConfigData()/getLoadedConfig() answer the new data, as with FML's own loading
            loadedConfigSetter().invoke(config, loaded);
        } catch (Throwable t) {
            throw new IllegalStateException("Cannot hand the config data of " + config.getFileName() + " to its config", t);
        }
        if (!spec.isCorrect(data)) {
            spec.correct(data);
            loaded.save();
        }
        spec.acceptConfig(loaded);
    }

    private static volatile java.lang.invoke.MethodHandle loadedConfig;
    private static volatile java.lang.invoke.MethodHandle loadedConfigSetter;

    /** FML 4's package-private {@code ModConfig.loadedConfig} field (set by its tracker when it loads a file). */
    private static java.lang.invoke.MethodHandle loadedConfigSetter() throws ReflectiveOperationException {
        java.lang.invoke.MethodHandle handle = loadedConfigSetter;
        if (handle != null) return handle;
        Class<?> type = Class.forName("net.neoforged.fml.config.LoadedConfig", false, ModConfig.class.getClassLoader());
        handle = trustedLookup().findSetter(ModConfig.class, "loadedConfig", type);
        loadedConfigSetter = handle;
        return handle;
    }

    @SuppressWarnings({"deprecation", "removal"})
    private static java.lang.invoke.MethodHandles.Lookup trustedLookup() throws ReflectiveOperationException {
        java.lang.reflect.Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
        java.lang.reflect.Field implField = java.lang.invoke.MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
        return (java.lang.invoke.MethodHandles.Lookup) unsafe.getObject(unsafe.staticFieldBase(implField), unsafe.staticFieldOffset(implField));
    }

    /** FML 4's {@code LoadedConfig(CommentedConfig, Path, ModConfig)} (package-private; the only {@code ILoadedConfig} a spec accepts: the interface is sealed). */
    private static java.lang.invoke.MethodHandle loadedConfig() throws ReflectiveOperationException {
        java.lang.invoke.MethodHandle handle = loadedConfig;
        if (handle != null) return handle;
        java.lang.invoke.MethodHandles.Lookup trusted = trustedLookup();
        Class<?> type = Class.forName("net.neoforged.fml.config.LoadedConfig", false, ModConfig.class.getClassLoader());
        handle = trusted.findConstructor(type, java.lang.invoke.MethodType.methodType(void.class, CommentedConfig.class, Path.class, ModConfig.class));
        loadedConfig = handle;
        return handle;
    }

    /**
     * {@code ConfigFileTypeHandler.setupConfigFile(ModConfig, Path, ConfigFormat)} (Forge 1.20.1, the file-not-found action of a config file): writes the
     * spec's defaults to the missing file and answers true (the file exists now).
     */
    public static boolean setupConfigFile(legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler handler, ModConfig config, Path file,
            ConfigFormat<?> format) throws java.io.IOException {
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        CommentedConfig defaults = (CommentedConfig) format.createConfig();
        config.getSpec().correct(defaults);
        format.createWriter().write(defaults, file, WritingMode.REPLACE);
        return true;
    }
}
