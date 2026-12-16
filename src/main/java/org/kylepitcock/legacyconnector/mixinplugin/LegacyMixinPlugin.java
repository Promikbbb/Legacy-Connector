package org.kylepitcock.legacyconnector.mixinplugin;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;

/**
 * Keeps unrelated mixins away from classes that come from translated legacy jars. A legacy mod and its modern port can
 * share binary class names, so an unrelated modern mixin must not be applied to a translated class. Mixins belonging to
 * another translated mod are also isolated unless that mod explicitly declares the target mod as a dependency.
 */
public final class LegacyMixinPlugin implements IMixinConfigPlugin {
    private static final String LEGACY_PREFIX = "legacyconnector.legacy.";
    private static final String ADDITIONS_SUFFIX = ".coremod-additions.json";
    private static final String PROVENANCE = "META-INF/legacyconnector/provenance.json";
    private static final String MIXIN_DROPPED = "META-INF/legacyconnector/mixin-dropped.txt";
    private static final String NEOFORGE_MODS = "META-INF/neoforge.mods.toml";
    private static final Pattern PROVENANCE_MODS = Pattern.compile("\"mods\"\\s*:\\s*\\[(.*?)]", Pattern.DOTALL);
    private static final Pattern PROVENANCE_MOD_ID = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern DEPENDENCY_TABLE = Pattern.compile(
            "(?ms)^\\s*\\[\\[dependencies\\.([^\\]]+)\\]\\]\\s*(.*?)(?=^\\s*\\[|\\z)");
    private static final Pattern DEPENDENCY_ID = Pattern.compile("(?m)^\\s*modId\\s*=\\s*\"([^\"]+)\"");
    private static volatile boolean installed;
    /** One plugin instance exists per config (legacyconnector.mixins.json and legacyconnector.compat.mixins.json share this class). */
    private String mixinPackage = "";

    /** A mixin of a translated mod (config in a legacy jar) on a class of a translated jar that declares no mod (a library): allowed. */
    static boolean libraryMixinAllowed(boolean mixinJarLegacy, boolean targetJarLegacy, boolean targetJarDeclaresMods) {
        return mixinJarLegacy && targetJarLegacy && !targetJarDeclaresMods;
    }

    @Override
    public void onLoad(String mixinPackage) {
        this.mixinPackage = mixinPackage;
        install();
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        install();
        String simple = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
        for (String[] r : UNLESS_DECLARED) {
            if (r[0].equals(simple) && targetDeclares(targetClassName, r[1], r[2])) {
                System.err.println("[LegacyConnector] mixin " + simple + " not applied: " + targetClassName + " declares " + r[1] + r[2] + " itself (the older API it restores is installed)");
                return false;
            }
        }
        return true;
    }

    /**
     * {mixin simple name, method name, descriptor prefix}: a mixin restoring an old method on a newer build of an API applies only when the target lacks
     * it. When the pack ships the older build itself (translated), the class declares the method, and an added overload would shadow it and fail.
     */
    static final String[][] UNLESS_DECLARED = {
        {"KubeJSItemBuilderLegacyGlowMixin", "glow", "(Z)"},
    };

    static boolean targetDeclares(String className, String method, String descPrefix) {
        try {
            org.objectweb.asm.tree.ClassNode node = org.spongepowered.asm.service.MixinService.getService().getBytecodeProvider().getClassNode(className.replace('.', '/'));
            for (org.objectweb.asm.tree.MethodNode m : node.methods) if (m.name.equals(method) && m.desc.startsWith(descPrefix)) return true;
            return false;
        } catch (Throwable t) {
            return false; // unreadable: keep the mixin's own behaviour
        }
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
        install();
    }

    @Override
    public List<String> getMixins() {
        install();
        // Only the main config owns the guarded mixins: they are relative to its package, and the compat config (package ...mixin.compat) would
        // otherwise look for them there and log "The specified mixin ... was not found" errors.
        if (mixinPackage != null && (mixinPackage.endsWith(".compat") || mixinPackage.endsWith(".mixinextras"))) return null;
        // Mixins whose target is a NeoForge class. Other mods (Sinytra Connector's updateModuleReads loads classes through the game layer very early) may have
        // loaded that class before Mixin prepares this config, and Mixin then throws MixinTargetAlreadyLoadedException, a critical error that stops the game.
        // They are therefore listed here, not in the json, and dropped with a warning when the target is already loaded.
        List<String> out = new ArrayList<>();
        for (String[] m : GUARDED) {
            if (isLoaded(m[1])) {
                System.err.println("[LegacyConnector] mixin " + m[0] + " skipped: its target " + m[1] + " was already loaded by another mod (feature degraded, game continues)");
            } else {
                out.add(m[0]);
            }
        }
        return out;
    }

    /** {mixin class (relative to the mixin package), target class}. */
    static final String[][] GUARDED = {
        {"ConfigValueUnloadedMixin", "net.neoforged.neoforge.common.ModConfigSpec$ConfigValue"},
        {"CreativeTabDuplicateMixin", "net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent"},
        {"ItemSupportsEnchantmentHookMixin", "net.neoforged.neoforge.common.extensions.IItemExtension"},
        {"BlockExplosionResistanceHook1122Mixin", "net.neoforged.neoforge.common.extensions.IBlockExtension"},
        {"ClientExtensionsDuplicateMixin", "net.neoforged.neoforge.client.extensions.common.ClientExtensionsManager"},
        {"AddReloadListenerEventGuardMixin", "net.neoforged.neoforge.event.AddReloadListenerEvent"},
    };

    static boolean isLoaded(String className) {
        try {
            Object tracker = org.spongepowered.asm.service.MixinService.getService().getClassTracker();
            if (tracker != null && ((org.spongepowered.asm.service.IClassTracker) tracker).isClassLoaded(className)) return true;
        } catch (Throwable ignored) {
            // fall through to the reflective probe
        }
        try {
            ClassLoader cl = LegacyMixinPlugin.class.getClassLoader();
            Method m = ClassLoader.class.getDeclaredMethod("findLoadedClass", String.class);
            m.setAccessible(true);
            return m.invoke(cl, className) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    private static synchronized void install() {
        if (installed) return;
        try {
            MixinEnvironment env = MixinEnvironment.getCurrentEnvironment();
            Object transformer = env.getActiveTransformer();
            if (transformer == null) return; // too early; a later plugin callback retries
            Extensions extensions = null;
            for (Class<?> c = transformer.getClass(); c != null && extensions == null; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Extensions.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        extensions = (Extensions) f.get(transformer);
                        break;
                    }
                }
            }
            installed = true;
            if (extensions == null) return;
            extensions.add(new Extension());
            extensions.select(env);
        } catch (Throwable t) {
            installed = true;
            System.err.println("[LegacyConnector] could not install the legacy-class mixin guard: " + t);
        }
    }

    /**
     * Parses dependency tables from generated NeoForge metadata. Only owners in this translated jar's provenance are
     * accepted; this avoids guessing the owner of a placeholder table in a multi-mod legacy jar.
     */
    static Map<String, Set<String>> parseDeclaredDependencies(String toml, Set<String> ownedModIds) {
        Map<String, Set<String>> result = new HashMap<>();
        Matcher tables = DEPENDENCY_TABLE.matcher(toml);
        while (tables.find()) {
            String owner = tables.group(1).trim().toLowerCase(java.util.Locale.ROOT);
            if (!ownedModIds.contains(owner)) continue;
            Matcher dependency = DEPENDENCY_ID.matcher(tables.group(2));
            if (dependency.find()) {
                result.computeIfAbsent(owner, ignored -> new HashSet<>())
                        .add(dependency.group(1).trim().toLowerCase(java.util.Locale.ROOT));
            }
        }
        Map<String, Set<String>> immutable = new HashMap<>();
        result.forEach((owner, dependencies) -> immutable.put(owner, Set.copyOf(dependencies)));
        return Map.copyOf(immutable);
    }

    /** True only when at least one mod owning the mixin config declares a dependency on a mod owning the target class. */
    static boolean declaresDependency(
            Set<String> mixinModIds,
            Set<String> targetModIds,
            Map<String, Set<String>> dependenciesByOwner) {
        for (String mixinModId : mixinModIds) {
            Set<String> dependencies = dependenciesByOwner.get(mixinModId);
            if (dependencies == null) continue;
            for (String targetModId : targetModIds) {
                if (dependencies.contains(targetModId)) return true;
            }
        }
        return false;
    }

    private static Set<String> provenanceModIds(String json) {
        Matcher mods = PROVENANCE_MODS.matcher(json);
        if (!mods.find()) return Set.of();
        Matcher ids = PROVENANCE_MOD_ID.matcher(mods.group(1));
        Set<String> result = new HashSet<>();
        while (ids.find()) result.add(ids.group(1).trim().toLowerCase(java.util.Locale.ROOT));
        return Set.copyOf(result);
    }

    private static String read(URL url) throws IOException {
        try (InputStream in = url.openStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String root(String url, String resource) {
        return url.endsWith(resource) ? url.substring(0, url.length() - resource.length()) : url;
    }

    private static ClassLoader contextClassLoader() {
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        return cl == null ? LegacyMixinPlugin.class.getClassLoader() : cl;
    }

    /**
     * The dropped entries of a {@code mixin-dropped.txt}: every line after the summary line, except the neutralised members (they still answer) and
     * the closing note about absent classes.
     */
    /** Dropped mixin injections found while the mixin transformer ran (owner, MIXIN_DROPPED text); recorded by {@link #recordDroppedInjections()}. */
    private static final java.util.Queue<String[]> PENDING_DROPS = new java.util.concurrent.ConcurrentLinkedQueue<>();

    /**
     * Records the queued dropped injections in the degraded-behaviour summary and the problems report. Called outside any class transform (the runtime
     * mod's constructor, and again later for anything a later scan found).
     */
    public static void recordDroppedInjections() {
        for (String[] drop; (drop = PENDING_DROPS.poll()) != null; ) {
            String owner = drop[0];
            String text = drop[1];
            int nl = text.indexOf((char) 10);
            org.kylepitcock.legacyconnector.core.degraded.Degraded.note(org.kylepitcock.legacyconnector.core.degraded.Degraded.Category.MIXIN, owner,
                    "mixin injections dropped at translation", nl < 0 ? text : text.substring(0, nl));
            // every dropped injection, injection point and mixin class is also a loss of that mod in the problems report (one place for all drops)
            for (String entry : droppedEntries(text))
                org.kylepitcock.legacyconnector.core.problems.LegacyProblems.record(org.kylepitcock.legacyconnector.core.problems.LegacyProblems.Kind.MIXIN_DROPPED,
                        owner, entry, "dropped at translation");
        }
    }

    static java.util.List<String> droppedEntries(String text) {
        java.util.List<String> out = new java.util.ArrayList<>();
        String[] lines = text.split("\\R");
        for (int i = 1; i < lines.length; i++) {
            String l = lines[i].trim();
            if (l.isEmpty() || l.startsWith("neutralised ") || l.matches("\\d+ member\\(s\\)/class\\(es\\) mention .*")) continue;
            out.add(l);
        }
        return out;
    }

    private static final class Extension implements IExtension {
        private final ConcurrentHashMap<String, Boolean> legacyRoots = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, List<String>> pendingChecks = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, Set<String>> modIdsByRoot = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, Map<String, Set<String>>> dependenciesByRoot = new ConcurrentHashMap<>();
        private volatile boolean rootsScanned;
        private java.lang.reflect.Field mixinsField;

        @Override
        public boolean checkActive(MixinEnvironment environment) {
            return true;
        }

        @Override
        public void preApply(ITargetClassContext context) {
            // the first mixin application: Mixin is in its DEFAULT phase, classes loaded from now on get their mixins
            org.kylepitcock.legacyconnector.core.perf.ClassPreloader.start(LegacyMixinPlugin.class);
            try {
                String name = context.getClassNode().name;
                boolean legacy = isLegacy(name);
                if (mixinsField == null) {
                    // TargetClassContext keeps the mixins to apply in its mixins set (no getter in this Mixin version)
                    for (Class<?> c = context.getClass(); c != null && mixinsField == null; c = c.getSuperclass()) {
                        try {
                            mixinsField = c.getDeclaredField("mixins");
                        } catch (NoSuchFieldException ignored) {
                            // next superclass
                        }
                    }
                    if (mixinsField == null) throw new NoSuchFieldException("mixins in " + context.getClass().getName());
                    mixinsField.setAccessible(true);
                }
                Collection<?> mixins = (Collection<?>) mixinsField.get(context);
                int before = mixins.size();
                int[] dependencyMixinsAllowed = {0};
                // Native mixins must not leak onto translated classes. A translated mod's own mixins are also isolated,
                // except when its generated NeoForge metadata explicitly declares the target mod as a dependency.
                mixins.removeIf(m -> {
                    String config = ((IMixinInfo) m).getConfig().getName();
                    // what a legacy coremod added to a Minecraft class (generated by the loader's CoremodAdditionMixins) belongs on the legacy API class
                    if (config.startsWith(LEGACY_PREFIX) && config.endsWith(ADDITIONS_SUFFIX) && name.startsWith("legacyconnector/v")) return false;
                    // a translated mod's mixin on a vanilla class (Wolf Armor and Storage on EntityWolf) targets the legacy API class that stands
                    // in for it; the loader keeps only those whose shadows and injection targets the API class has (LegacyMixinConfigs)
                    if (config.startsWith(LEGACY_PREFIX) && name.startsWith("legacyconnector/v")) return false;
                    if (config.startsWith(LEGACY_PREFIX)) return !legacy;
                    if (legacy && !config.startsWith("legacyconnector") && !sameJar(name, config)) {
                        if (declaredDependency(name, config) || legacyModOnLegacyLibrary(name, config)) {
                            dependencyMixinsAllowed[0]++;
                            return false;
                        }
                        return true;
                    }
                    return false;
                });
                for (Object entry : mixins) {
                    IMixinInfo mixin = (IMixinInfo) entry;
                    if (mixin.getConfig().getName().startsWith(LEGACY_PREFIX)) AsmMixinMetadata.prepare(mixin);
                }
                if (mixins.size() != before) {
                    System.out.println("[LegacyConnector] skipped " + (before - mixins.size()) + " unrelated mixin(s) on "
                            + (legacy ? "legacy" : "non-legacy") + " class " + name.replace('/', '.'));
                }
                if (dependencyMixinsAllowed[0] > 0) {
                    System.out.println("[LegacyConnector] allowed " + dependencyMixinsAllowed[0]
                            + " cross-mod mixin(s) on " + name.replace('/', '.') + " through declared mod dependencies");
                }
            } catch (Throwable t) {
                System.err.println("[LegacyConnector] legacy-class mixin guard failed: " + t);
            }
        }

        /**
         * A mod's mixin config targeting a class of its own jar is allowed. Otherwise, a cross-mod mixin is allowed
         * only when the config-owning legacy mod declares the class-owning legacy mod as a dependency.
         */
        private boolean declaredDependency(String internalName, String config) {
            try {
                ClassLoader cl = contextClassLoader();
                URL classUrl = cl.getResource(internalName + ".class");
                URL configUrl = cl.getResource(config);
                if (classUrl == null || configUrl == null) return false;
                String targetRoot = root(classUrl.toString(), internalName + ".class");
                String mixinRoot = root(configUrl.toString(), config);
                Set<String> targetIds = modIdsByRoot.get(targetRoot);
                Set<String> mixinIds = modIdsByRoot.get(mixinRoot);
                Map<String, Set<String>> dependencies = dependenciesByRoot.get(mixinRoot);
                return targetIds != null && mixinIds != null && dependencies != null
                        && LegacyMixinPlugin.declaresDependency(mixinIds, targetIds, dependencies);
            } catch (RuntimeException e) {
                return false;
            }
        }

        /**
         * A translated mod's mixin on a class of a translated LIBRARY jar (a jar-in-jar library that declares no mod, as Registrate): Forge 1.20.1 applied it,
         * and the mod cannot declare a library as a dependency (GTCEu's accessor of {@code RegistrateDataProvider.TYPES}). A native mod's mixin stays off.
         */
        private boolean legacyModOnLegacyLibrary(String internalName, String config) {
            try {
                ClassLoader cl = contextClassLoader();
                URL classUrl = cl.getResource(internalName + ".class");
                URL configUrl = cl.getResource(config);
                if (classUrl == null || configUrl == null) return false;
                String targetRoot = root(classUrl.toString(), internalName + ".class");
                String mixinRoot = root(configUrl.toString(), config);
                return LegacyMixinPlugin.libraryMixinAllowed(legacyRoots.containsKey(mixinRoot), legacyRoots.containsKey(targetRoot), modIdsByRoot.containsKey(targetRoot));
            } catch (RuntimeException e) {
                return false;
            }
        }

        private boolean sameJar(String internalName, String config) {
            try {
                ClassLoader cl = contextClassLoader();
                URL classUrl = cl.getResource(internalName + ".class");
                URL configUrl = cl.getResource(config);
                if (classUrl == null || configUrl == null) return false;
                return root(classUrl.toString(), internalName + ".class").equals(root(configUrl.toString(), config));
            } catch (RuntimeException e) {
                return false;
            }
        }

        private boolean isLegacy(String internalName) throws Exception {
            ClassLoader cl = contextClassLoader();
            URL url = cl.getResource(internalName + ".class");
            if (url == null) return false;
            String u = url.toString();
            if (!rootsScanned) scan(cl);
            for (String root : legacyRoots.keySet()) if (u.startsWith(root)) return true;
            return false;
        }

        /** A 1.20.1 mod whose mixin injections the translator dropped (target gone or reshaped in 1.21.1): one line per mod in the degraded-behaviour summary. */
        private void noteDroppedInjections(ClassLoader cl) {
            try {
                Enumeration<URL> dropped = cl.getResources(MIXIN_DROPPED);
                while (dropped.hasMoreElements()) {
                    URL url = dropped.nextElement();
                    String value = url.toString();
                    if (!value.endsWith(MIXIN_DROPPED)) continue;
                    Set<String> ids = modIdsByRoot.get(root(value, MIXIN_DROPPED));
                    String owner = ids == null || ids.isEmpty() ? value : new java.util.TreeSet<>(ids).first();
                    // queued, not recorded: this runs inside a mixin transform, and loading the report classes here re-enters the transformer
                    // (ReEntrantTransformerError, which failed the whole scan and with it the isolation guard on every later target)
                    PENDING_DROPS.add(new String[] {owner, read(url)});
                }
            } catch (IOException | RuntimeException | LinkageError ignored) {
                // diagnostics only
            }
        }

        private synchronized void scan(ClassLoader cl) throws Exception {
            if (rootsScanned) return;
            Enumeration<URL> provenance = cl.getResources(PROVENANCE);
            while (provenance.hasMoreElements()) {
                URL url = provenance.nextElement();
                String value = url.toString();
                if (!value.endsWith(PROVENANCE)) continue;
                String jarRoot = root(value, PROVENANCE);
                legacyRoots.put(jarRoot, Boolean.TRUE);
                try {
                    Set<String> ids = provenanceModIds(read(url));
                    if (!ids.isEmpty()) modIdsByRoot.put(jarRoot, ids);
                } catch (IOException ignored) {
                    // A missing provenance payload still marks the jar as legacy; it simply cannot authorize cross-mod mixins.
                }
            }

            noteDroppedInjections(cl);

            Enumeration<URL> metadata = cl.getResources(NEOFORGE_MODS);
            while (metadata.hasMoreElements()) {
                URL url = metadata.nextElement();
                String value = url.toString();
                if (!value.endsWith(NEOFORGE_MODS)) continue;
                String jarRoot = root(value, NEOFORGE_MODS);
                Set<String> ids = modIdsByRoot.get(jarRoot);
                if (ids == null || ids.isEmpty()) continue;
                try {
                    dependenciesByRoot.put(jarRoot, parseDeclaredDependencies(read(url), ids));
                } catch (IOException ignored) {
                    // Keep the isolation rule when metadata cannot be read.
                }
            }
            rootsScanned = true;
        }

        @Override
        public void postApply(ITargetClassContext context) {
            try {
                if (mixinsField == null) return;
                List<String> ours = null;
                for (Object m : (Collection<?>) mixinsField.get(context)) {
                    IMixinInfo info = (IMixinInfo) m;
                    if (MixinSelfCheck.CONFIGS.contains(info.getConfig().getName())) {
                        if (ours == null) ours = new ArrayList<>();
                        ours.add(info.getClassName().replace('.', '/'));
                    }
                }
                // MixinExtras applies WrapOperation/ModifyExpressionValue/WrapMethod injections in its own postApply, possibly after this one: the scan waits for export()
                if (ours != null) pendingChecks.put(context.getClassNode().name, ours);
            } catch (Throwable t) {
                // the self check must never disturb class loading
            }
            recomputeLegacyFrames(context);
        }

        /**
         * A shim class that a legacy mod's mixin changed gets its stack map frames computed again. A 1.12 mixin injects into the shim's code,
         * which is not the code the mixin was written against, and the frames the application left can disagree with the instructions
         * (a RETURN injection in World.getCollisionBoxes left a frame with the return value on the stack where the stack is empty: VerifyError).
         * The frames are computed from the instructions; when that fails the class is left as it was.
         */
        private void recomputeLegacyFrames(ITargetClassContext context) {
            try {
                org.objectweb.asm.tree.ClassNode node = context.getClassNode();
                if (node == null || !node.name.startsWith("legacyconnector/") || mixinsField == null) return;
                boolean legacyMixin = false;
                for (Object m : (Collection<?>) mixinsField.get(context)) {
                    if (isLegacy(((IMixinInfo) m).getClassName().replace('.', '/'))) {
                        legacyMixin = true;
                        break;
                    }
                }
                if (!legacyMixin) return;
                org.objectweb.asm.ClassWriter writer = new ResourceFramesWriter(contextClassLoader());
                node.accept(writer);
                org.objectweb.asm.tree.ClassNode fresh = new org.objectweb.asm.tree.ClassNode();
                new org.objectweb.asm.ClassReader(writer.toByteArray()).accept(fresh, org.objectweb.asm.ClassReader.EXPAND_FRAMES);
                java.util.Map<String, org.objectweb.asm.tree.MethodNode> byKey = new java.util.HashMap<>();
                for (var m : fresh.methods) byKey.put(m.name + m.desc, m);
                for (int i = 0; i < node.methods.size(); i++) {
                    var old = node.methods.get(i);
                    var recomputed = byKey.get(old.name + old.desc);
                    if (recomputed != null) node.methods.set(i, recomputed);
                }
            } catch (Throwable t) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Mixin").debug("Frames of {} kept as the mixins left them: {}",
                        context.getClassNode() == null ? "?" : context.getClassNode().name, t.toString());
            }
        }

        @Override
        public void export(MixinEnvironment env, String name, boolean force, ClassNode classNode) {
            try {
                List<String> ours = pendingChecks.remove(classNode.name);
                if (ours != null) MixinSelfCheck.record(classNode, ours);
            } catch (Throwable t) {
                // the self check must never disturb class loading
            }
        }
    }

    /**
     * Computes frames while classes are being transformed: the hierarchy is read from class files as resources (never by loading a class,
     * which could load the class being transformed); a type it cannot read merges to Object.
     */
    static final class ResourceFramesWriter extends org.objectweb.asm.ClassWriter {
        private final ClassLoader loader;
        private final java.util.Map<String, String[]> cache = new java.util.HashMap<>();

        ResourceFramesWriter(ClassLoader loader) {
            super(org.objectweb.asm.ClassWriter.COMPUTE_FRAMES | org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
            this.loader = loader;
        }

        /** {superName, "i" when an interface}, or null when the class file cannot be read. */
        private String[] info(String type) {
            return cache.computeIfAbsent(type, t -> {
                try (java.io.InputStream in = t.startsWith("java/") || t.startsWith("javax/") || t.startsWith("jdk/")
                        ? ClassLoader.getSystemResourceAsStream(t + ".class") : loader.getResourceAsStream(t + ".class")) {
                    if (in == null) return null;
                    org.objectweb.asm.ClassReader r = new org.objectweb.asm.ClassReader(in);
                    return new String[] {r.getSuperName(), (r.getAccess() & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0 ? "i" : ""};
                } catch (java.io.IOException | RuntimeException e) {
                    return null;
                }
            });
        }

        private java.util.List<String> chain(String type) {
            java.util.List<String> out = new ArrayList<>();
            for (String t = type; t != null && out.size() < 64; ) {
                out.add(t);
                String[] i = info(t);
                if (i == null) break;
                t = i[0];
            }
            return out;
        }

        @Override
        protected String getCommonSuperClass(String a, String b) {
            if (a.equals(b)) return a;
            String[] ia = info(a), ib = info(b);
            if (ia == null || ib == null || "i".equals(ia[1]) || "i".equals(ib[1])) return "java/lang/Object";
            java.util.List<String> ca = chain(a);
            for (String t : chain(b)) if (ca.contains(t)) return t;
            return "java/lang/Object";
        }
    }
}
