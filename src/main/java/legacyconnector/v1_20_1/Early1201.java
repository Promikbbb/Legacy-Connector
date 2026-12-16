package legacyconnector.v1_20_1;

/**
 * Helpers for the Forge 1.20.1 calls a mod makes before the game classes may load: in a mixin config plugin ({@code onLoad}, {@code shouldApplyMixin}), a
 * mixin connector or a coremod (reflection, FML's loading list). They name no Minecraft or NeoForge game class in their signatures and none is loaded with
 * this class: {@link ForgeApi1201} and {@link ForgeApiTail1201} name hundreds, and loading either from a plugin loaded game classes before every mixin config
 * was prepared ({@code Holder} for one; the mixins of every other mod that target them then fail with "loaded too early"). The rows of
 * {@code forge-call-rewrites.tsv} with the prefix {@code Early.} point here.
 */
public final class Early1201 {
    private Early1201() {}

    private static final String LOOT_POOL = "net.minecraft.world.level.storage.loot.LootPool";
    private static final String FLUID_STACK = "net.neoforged.neoforge.fluids.FluidStack";
    private static final String FLUID = "net.minecraft.world.level.material.Fluid";

    /** {@code Holder.value()} of a holder, reached reflectively (no game class is named here); any other value unchanged. */
    private static Object holderValue(Object value) {
        // Forge 1.18.2's IRegistryDelegate (a mod's own delegate object; the layer's RegistryDelegate1182 is a Supplier): the entry it stands for
        if (value instanceof java.util.function.Supplier<?> delegate) {
            try {
                return delegate.get();
            } catch (RuntimeException e) {
                return value;
            }
        }
        for (Class<?> c = value.getClass(); c != null; c = c.getSuperclass()) {
            for (Class<?> i : c.getInterfaces()) {
                if (!i.getName().equals("net.minecraft.core.Holder")) continue;
                try {
                    return i.getMethod("value").invoke(value);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return value;
                }
            }
        }
        return value;
    }

    /**
     * {@code Field.get} in mod code: the three lists of a {@code LootPool} (entries, conditions, functions) were arrays in 1.20.1 and mods add loot to a
     * table by reading them reflectively; a list is handed out as the array they cast it to.
     */
    /** {@code Item.maxDamage}/{@code maxStackSize} looked up by reflection (names only: this class runs in mixin config plugins). */
    private static final String REFLECTED_FIELDS_1165 = "org.kylepitcock.legacyconnector.v1_16_5.migrate.ReflectedFields1165";

    public static Object fieldGet(java.lang.reflect.Field field, Object target) throws IllegalAccessException {
        if (ComponentFields1201.isStandIn(field)) return org.kylepitcock.legacyconnector.v1_20_1.migrate.ItemComponentFields1201.get(field, target);
        if (field.getDeclaringClass().getName().equals(REFLECTED_FIELDS_1165)) {
            return org.kylepitcock.legacyconnector.v1_16_5.migrate.ReflectedFields1165.get(field, target);
        }
        if (field.getDeclaringClass().getName().equals(CONFIG_INTERNALS_1201)) {
            return org.kylepitcock.legacyconnector.v1_20_1.migrate.ForgeConfigInternals1201.childConfig(target);
        }
        Object value = field.get(target);
        if (value instanceof java.util.List<?> list && field.getDeclaringClass().getName().equals(LOOT_POOL)) return LootPoolArrays1201.toArray(field.getName(), list, value);
        if (field.getName().equals("delegate") && field.getDeclaringClass().getName().startsWith(GUAVA_MEMOIZER) && target != null) return memoizerDelegate(field, target, value);
        return value;
    }

    private static final String GUAVA_MEMOIZER = "com.google.common.base.Suppliers$";
    private static final String CONFIG_INTERNALS_1201 = "org.kylepitcock.legacyconnector.v1_20_1.migrate.ForgeConfigInternals1201";

    /**
     * The {@code delegate} of a Guava memoizing supplier, read by a mod that wraps it (it then sets its own delegate around the old one). Guava 31
     * (Forge 1.18.2 to 1.20.1) kept the original there; Guava 32 replaces it with a sentinel that throws once the value is computed, and calls a new
     * delegate again. A computed memoizer answers a supplier of its value, so the mod's wrapper adds to the value instead of failing.
     */
    private static Object memoizerDelegate(java.lang.reflect.Field field, Object target, Object value) {
        // the sentinel is a lambda of Guava's own class (Suppliers$NonSerializableMemoizingSupplier$$Lambda); an original delegate is the game's or a mod's
        if (value != null && value.getClass().getName().startsWith(GUAVA_MEMOIZER) && target instanceof com.google.common.base.Supplier<?> memoizer) {
            Object computed = memoizer.get();
            return (com.google.common.base.Supplier<Object>) () -> computed;
        }
        return value;
    }

    /** {@code Field.set} in mod code: the array a mod built for a {@code LootPool} list goes back as a list. */
    public static void fieldSet(java.lang.reflect.Field field, Object target, Object value) throws IllegalAccessException {
        if (ComponentFields1201.isStandIn(field)) {
            org.kylepitcock.legacyconnector.v1_20_1.migrate.ItemComponentFields1201.set(field, target, value);
            return;
        }
        if (field.getDeclaringClass().getName().equals(REFLECTED_FIELDS_1165)) {
            org.kylepitcock.legacyconnector.v1_16_5.migrate.ReflectedFields1165.set(field, target, value);
            return;
        }
        if (value instanceof Object[] array && field.getType() == java.util.List.class && field.getDeclaringClass().getName().equals(LOOT_POOL)) {
            value = java.util.List.of(array);
        }
        // Forge's FluidStack.fluidDelegate (a Holder.Reference) is NeoForge's FluidStack.fluid (the fluid itself): see classGetDeclaredField. Names only:
        // this runs in mixin config plugins, and resolving Holder here (an instanceof) loaded it before KubeJS's Holder mixin was prepared
        if (value != null && field.getName().equals("fluid") && field.getDeclaringClass().getName().equals(FLUID_STACK)
                && field.getType().getName().equals(FLUID) && !field.getType().isInstance(value)) {
            value = holderValue(value);
            // a holder not bound yet (a library's own Holder.Reference, bound to its fluid later, written before the stack's setFluid): Forge kept
            // the delegate apart from the fluid; NeoForge's stack has the fluid alone, which the mod sets right after, so there is nothing to write
            if (value == null || !field.getType().isInstance(value)) return;
        }
        field.set(target, value);
    }

    /** {@code Field.getInt} in mod code: a stand-in of an item field that became a data component ({@link ComponentFields1201}) reads the component. */
    public static int fieldGetInt(java.lang.reflect.Field field, Object target) throws IllegalAccessException {
        if (ComponentFields1201.isStandIn(field)) return org.kylepitcock.legacyconnector.v1_20_1.migrate.ItemComponentFields1201.getInt(field, target);
        return field.getInt(target);
    }

    /** {@code Field.setInt} in mod code: a stand-in of an item field that became a data component writes the component. */
    public static void fieldSetInt(java.lang.reflect.Field field, Object target, int value) throws IllegalAccessException {
        if (ComponentFields1201.isStandIn(field)) {
            org.kylepitcock.legacyconnector.v1_20_1.migrate.ItemComponentFields1201.setInt(field, target, value);
            return;
        }
        field.setInt(target, value);
    }

    /**
     * {@code Method.invoke} in mod code: a method a reflective lookup answered with a stand-in of
     * {@link org.kylepitcock.legacyconnector.v1_20_1.migrate.ReflectiveAdapters1201} is static and takes the receiver as its first argument.
     */
    public static Object methodInvoke(java.lang.reflect.Method method, Object target, Object... args)
            throws IllegalAccessException, java.lang.reflect.InvocationTargetException {
        if (Reflect1201.isAdapter(method)) {
            String missing = org.kylepitcock.legacyconnector.v1_20_1.migrate.ReflectiveAdapters1201.missingSymbol(method);
            if (missing != null) {
                throw new java.lang.reflect.InvocationTargetException(org.kylepitcock.legacyconnector.v1_20_1.migrate.SoftLink1201Runtime.unresolved(missing));
            }
            Object[] all = new Object[(args == null ? 0 : args.length) + 1];
            all[0] = target;
            if (args != null) System.arraycopy(args, 0, all, 1, args.length);
            return method.invoke(null, all);
        }
        return method.invoke(target, args);
    }

    /**
     * {@code Class.getConstructor} in mod code: a Minecraft constructor that 1.20.1 had public and 1.21.1 made private ({@code ResourceLocation(String,
     * String)}, replaced by factories) is still handed out to reflective callers, made accessible, instead of a NoSuchMethodException.
     */
    /** Stand-in for Forge 1.20.1's {@code ItemStack.capNBT} (a stack's capability data): always null, as on a stack without capability data. */
    @SuppressWarnings("unused")
    private static Object forgeItemStackCapNBT;

    /**
     * {@code Class.getAnnotation} in mod code. The translator moves a mod's {@code @Mod} annotation from its main class to the generated
     * {@code <Main>_LcModEntry} FML constructs (ModConstructors1201); a library that reads the annotation of the mod class it was handed (LibX's
     * {@code ModX}: "Mod class has no @Mod annotation", and the mod registered nothing) gets the entry class's.
     */
    public static <A extends java.lang.annotation.Annotation> A classGetAnnotation(Class<?> owner, Class<A> type) {
        A found = owner.getAnnotation(type);
        if (found != null || !type.getName().equals("net.neoforged.fml.common.Mod")) return found;
        Class<?> entry = modEntryOf(owner);
        return entry == null ? null : entry.getAnnotation(type);
    }

    /** {@code Class.isAnnotationPresent}, the same way as {@link #classGetAnnotation}. */
    public static boolean classIsAnnotationPresent(Class<?> owner, Class<? extends java.lang.annotation.Annotation> type) {
        return classGetAnnotation(owner, type) != null;
    }

    private static Class<?> modEntryOf(Class<?> owner) {
        try {
            return Class.forName(owner.getName() + "_LcModEntry", false, owner.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    /**
     * {@code Class.getDeclaredField} in mod code. A field Forge 1.20.1 added to a game class that NeoForge 1.21.1 does not have (capabilities became data
     * components) is answered with a static stand-in holding null: an item stack key that reflects {@code ItemStack.capNBT} in its static initializer
     * failed on the first server tick and stopped the server.
     */
    public static java.lang.reflect.Field classGetDeclaredField(Class<?> owner, String name) throws NoSuchFieldException {
        try {
            return owner.getDeclaredField(name);
        } catch (NoSuchFieldException e) {
            if ("capNBT".equals(name) && owner.getName().equals("net.minecraft.world.item.ItemStack")) {
                java.lang.reflect.Field f = Early1201.class.getDeclaredField("forgeItemStackCapNBT");
                f.setAccessible(true);
                return f;
            }
            // Forge's FluidStack kept its fluid as a Holder.Reference "fluidDelegate"; NeoForge keeps the fluid in "fluid". A mod that rewrites a stack's
            // fluid through it (Phosphophyllite's fluid stack, in its static initializer) gets that field; fieldSet turns the holder it writes into its fluid
            if ("fluidDelegate".equals(name) && owner.getName().equals(FLUID_STACK)) return owner.getDeclaredField("fluid");
            // Forge's ForgeConfigSpec.childConfig (the loaded file): a stand-in that fieldGet answers with the NeoForge-loaded config as a file config
            if ("childConfig".equals(name) && org.kylepitcock.legacyconnector.v1_20_1.migrate.ForgeConfigInternals1201.isChildConfig(owner, name)) {
                return org.kylepitcock.legacyconnector.v1_20_1.migrate.ForgeConfigInternals1201.childConfigField();
            }
            // Item.maxDamage / maxStackSize are default data components now: a stand-in that fieldGet/fieldSet turn into the component
            java.lang.reflect.Field component = ComponentFields1201.find(owner, name);
            if (component != null) return component;
            throw e;
        }
    }

    /** Classes {@code ReflectiveAdapters1201} answers lookups on, by name: loading the adapters (and their game classes) for any other owner would be early. */
    private static final java.util.Set<String> ADAPTED_OWNERS = java.util.Set.of("net.neoforged.neoforge.registries.DeferredHolder", "net.neoforged.neoforge.registries.GameData",
            "net.neoforged.fml.config.ModConfig", "legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler");

    /**
     * {@code Class.getDeclaredMethod} in mod code: a Forge 1.20.1 method that NeoForge 1.21.1 does not have and that mods reach by reflection is answered
     * with its adapter ({@code ReflectiveAdapters1201}; {@code methodInvoke} passes the receiver). Registrate for 1.19 looks up
     * {@code RegistryObject.updateReference(IForgeRegistry)} this way in a static initializer, where the 1.20 build used
     * {@code ObfuscationReflectionHelper.findMethod}; without the adapter every block it registered failed.
     */
    public static java.lang.reflect.Method classGetDeclaredMethod(Class<?> owner, String name, Class<?>... params) throws NoSuchMethodException {
        try {
            return owner.getDeclaredMethod(name, params);
        } catch (NoSuchMethodException e) {
            if (ADAPTED_OWNERS.contains(owner.getName())) {
                java.lang.reflect.Method adapter = org.kylepitcock.legacyconnector.v1_20_1.migrate.ReflectiveAdapters1201.find(owner, name,
                        params == null ? new Class<?>[0] : params);
                if (adapter != null) return adapter;
            }
            throw e;
        }
    }

    public static java.lang.reflect.Constructor<?> classGetConstructor(Class<?> owner, Class<?>... types) throws NoSuchMethodException {
        try {
            return owner.getConstructor(types);
        } catch (NoSuchMethodException e) {
            if (owner.getName().startsWith("net.minecraft.")) {
                try {
                    java.lang.reflect.Constructor<?> declared = owner.getDeclaredConstructor(types);
                    declared.setAccessible(true);
                    return declared;
                } catch (NoSuchMethodException | RuntimeException ignored) {
                    // the constructor is gone, not hidden: the mod gets the failure for what it asked
                }
            }
            throw e;
        }
    }

    /**
     * Constructors whose 1.20.1 parameter list 1.21.1 changed, looked up reflectively by mods: owner and the old parameter types -> a layer subclass with
     * that constructor (its instances are the owner's type). Names only, so this class loads no game class.
     */
    private static final java.util.Map<String, String> CONSTRUCTOR_STAND_INS = java.util.Map.of(
            "net.minecraft.client.resources.model.ModelBakery$ModelBakerImpl(net.minecraft.client.resources.model.ModelBakery,java.util.function.BiFunction,net.minecraft.resources.ResourceLocation)",
            "org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyModelBakerImpl");

    /**
     * {@code Class.forName(name)}: a name the translation never saw (a script's string, a config value) is the 1.20.1 binary name. The loader maps class
     * names in the mods' own code; one that fails here is retried as the layer's facade of that Forge class (the class a reference in code links to).
     */
    public static Class<?> classForName(String name) throws ClassNotFoundException {
        ClassLoader loader = Early1201.class.getClassLoader();
        try {
            return Class.forName(name, true, loader);
        } catch (ClassNotFoundException missing) {
            // the caller's own loader is the game layer's, as this class's is; a thread's context loader is asked too, as a backstop
            ClassLoader context = Thread.currentThread().getContextClassLoader();
            if (context != null && context != loader) {
                try {
                    return Class.forName(name, true, context);
                } catch (ClassNotFoundException | LinkageError ignored) {
                    // not there either
                }
            }
            if (name != null && name.startsWith("net.minecraftforge.")) {
                try {
                    return Class.forName("legacyconnector.v1_20_1." + name, true, loader);
                } catch (ClassNotFoundException | LinkageError ignored) {
                    // the mod gets the failure for what it asked
                }
            }
            throw missing;
        }
    }

    /** {@code Class.getDeclaredConstructor(types)}: a constructor 1.21.1 changed answers a stand-in subclass's (Balm builds the model baker so). */
    public static java.lang.reflect.Constructor<?> classGetDeclaredConstructor(Class<?> owner, Class<?>... types) throws NoSuchMethodException {
        try {
            return owner.getDeclaredConstructor(types);
        } catch (NoSuchMethodException e) {
            String standIn = owner.getName().startsWith("net.minecraft.") ? CONSTRUCTOR_STAND_INS.get(constructorKey(owner, types)) : null;
            if (standIn != null) {
                try {
                    return Class.forName(standIn, true, Early1201.class.getClassLoader()).getDeclaredConstructor(types);
                } catch (ClassNotFoundException | NoSuchMethodException | LinkageError ignored) {
                    // fall through: the mod gets the failure for what it asked
                }
            }
            throw e;
        }
    }

    static String constructorKey(Class<?> owner, Class<?>... types) {
        StringBuilder b = new StringBuilder(owner.getName()).append('(');
        if (types != null) for (int i = 0; i < types.length; i++) b.append(i == 0 ? "" : ",").append(types[i] == null ? "null" : types[i].getName());
        return b.append(')').toString();
    }

    /** {@code LoadingModList.getModFileById}: Forge's own id is NeoForge's. */
    public static net.neoforged.fml.loading.moddiscovery.ModFileInfo loadingFileById(net.neoforged.fml.loading.LoadingModList list, String modId) {
        return list.getModFileById("forge".equals(modId) ? "neoforge" : modId);
    }

    /** {@code ModFileInfo.versionString()}: NeoForge's own file reports the Forge 1.20.1 version (mods gate on "47.x or higher"), any other file its own. */
    public static String modFileVersionString(net.neoforged.fml.loading.moddiscovery.ModFileInfo file) {
        for (var mod : file.getMods()) {
            if ("neoforge".equals(mod.getModId())) return legacyconnector.v1_20_1.net.minecraftforge.versions.forge.ForgeVersion.FORGE_VERSION;
        }
        return file.versionString();
    }

    /** {@code FMLLoader.getLaunchHandler()}: the field is private in FML 4. */
    public static net.neoforged.fml.loading.targets.CommonLaunchHandler launchHandler() {
        try {
            java.lang.reflect.Field f = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("commonLaunchHandler");
            f.setAccessible(true);
            return (net.neoforged.fml.loading.targets.CommonLaunchHandler) f.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * {@code FMLLoader.isProduction()} asked, or {@code FMLEnvironment.production} read, by a legacy mod: always true. A legacy jar is a release build; its "development" branch is for the mod's own
     * workspace (debug content, extra checks, unlocked tiers) and never what a player gets, also when the host game itself runs from a development
     * workspace (the layer's own test launches).
     */
    /** Forge 1.20.1 {@code FMLEnvironment.naming}: "srg" in a release game (what a legacy jar is built for, see {@link #isProduction()}). */
    public static String naming() {
        return isProduction() ? "srg" : "mcp";
    }

    public static boolean isProduction() {
        return true;
    }

    /** {@code LoadingModList.getErrors()}: FML 4 keeps issues of every severity. */
    public static java.util.List<net.neoforged.fml.ModLoadingIssue> loadingErrors(net.neoforged.fml.loading.LoadingModList list) {
        return list.getModLoadingIssues().stream().filter(i -> i.severity() == net.neoforged.fml.ModLoadingIssue.Severity.ERROR).toList();
    }
}
