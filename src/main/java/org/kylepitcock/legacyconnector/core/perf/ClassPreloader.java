package org.kylepitcock.legacyconnector.core.perf;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;
import java.lang.module.ResolvedModule;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.kylepitcock.legacyconnector.core.flags.Flags;
import org.slf4j.LoggerFactory;

/**
 * Loads (without initializing) the classes of the translated legacy jars and of the legacy API shim on every spare core, ahead of the
 * mods' own code. The game layer's class loader defines thousands of legacy classes one at a time while the legacy lifecycle runs
 * (a third of the lifecycle thread's time was in {@code ClassLoader.defineClass1}, which a sampling profiler does not see); defined
 * here first, the lifecycle finds them loaded. {@code Class.forName(name, false, loader)} runs no static initializer, so what the mods
 * do and in which order does not change; only the parsing, transforming and defining moves off the critical path.
 *
 * <p>Started from the first mixin application ({@code LegacyMixinPlugin}): a class loaded before Mixin's DEFAULT phase would miss its
 * mixins, and a mixin is only applied in that phase. The classes are listed at once, but loading waits for the end of the vanilla
 * bootstrap: Mixin's transformer is one lock that every class load takes, and the bootstrap (thousands of vanilla classes, many with
 * mixins) took twice as long with the preload's threads queued on it. Mixin classes themselves are never loaded (the packages of every
 * mixin config in a jar are skipped). {@code -Dlegacyconnector.perf.classPreload=false} turns it off.
 */
public final class ClassPreloader {
    private static final AtomicBoolean STARTED = new AtomicBoolean();
    private static final Pattern MIXIN_PACKAGE = Pattern.compile("\"package\"\\s*:\\s*\"([^\"]+)\"");

    private ClassPreloader() {}

    /** Starts the preload once, in the background; {@code anchor} is a class of the game layer (its loader defines the legacy classes). */
    public static void start(Class<?> anchor) {
        if (!STARTED.compareAndSet(false, true)) return;
        if ("false".equals(Flags.CLASS_PRELOAD.get())) return;
        ClassLoader loader = anchor.getClassLoader();
        ModuleLayer layer = anchor.getModule().getLayer();
        if (loader == null || layer == null) return;
        Thread starter = new Thread(() -> run(loader, layer, anchor.getModule().getName()), "Legacy Connector class preload");
        starter.setDaemon(true);
        starter.setPriority(Thread.NORM_PRIORITY - 1);
        starter.start();
    }

    private static void run(ClassLoader loader, ModuleLayer layer, String ownModule) {
        long t0 = System.nanoTime();
        List<String> names = new ArrayList<>();
        int modules = 0;
        try {
            for (ResolvedModule module : layer.configuration().modules()) {
                boolean own = module.name().equals(ownModule);
                if (!own && !translated(module.reference().location().orElse(null))) continue;
                modules++;
                collect(module, own, names);
            }
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Perf").debug("class preload: could not list the legacy modules", e);
            return;
        }
        // a dedicated server refuses client classes (RuntimeDistCleaner: one ERROR line and a transform each, 6538 in an ATM8 run): the preload is only
        // a warm-up, so classes of client packages are left to load when the mod asks for them
        if (dedicatedServer()) names.removeIf(ClassPreloader::clientPackage);
        long listed = System.nanoTime();
        awaitBootstrap(loader);
        long waited = System.nanoTime();
        int threads = Math.max(2, Runtime.getRuntime().availableProcessors() - 2);
        AtomicInteger next = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        String[] queue = names.toArray(new String[0]);
        List<Thread> workers = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Thread worker = new Thread(() -> {
                for (int at; (at = next.getAndIncrement()) < queue.length; ) {
                    try {
                        Class.forName(queue[at], false, loader);
                    } catch (Throwable e) {
                        // a class of an absent optional dependency, or of the other side: the mod never loads it either
                        failed.incrementAndGet();
                    }
                }
            }, "Legacy Connector class preload " + i);
            worker.setDaemon(true);
            worker.setPriority(Thread.NORM_PRIORITY - 1);
            worker.start();
            workers.add(worker);
        }
        for (Thread worker : workers) {
            try {
                worker.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        LoggerFactory.getLogger("LegacyConnector/Perf").info(
                "[LegacyConnector/Perf] class preload: {} classes of {} modules in {} ms on {} threads ({} ms listing them, {} ms waiting for the vanilla bootstrap; {} not loadable)",
                queue.length, modules, (System.nanoTime() - waited) / 1_000_000, threads, (listed - t0) / 1_000_000, (waited - listed) / 1_000_000, failed.get());
    }

    /**
     * Waits (at most a minute) until the vanilla bootstrap has finished: {@code Bootstrap.bootstrapDuration} is set at its end
     * ({@code isBootstrapped} is set when it starts).
     */
    private static void awaitBootstrap(ClassLoader loader) {
        java.util.concurrent.atomic.AtomicLong duration;
        try {
            java.lang.reflect.Field f = Class.forName("net.minecraft.server.Bootstrap", false, loader).getDeclaredField("bootstrapDuration");
            f.setAccessible(true);
            duration = (java.util.concurrent.atomic.AtomicLong) f.get(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return; // another mapping: start at once
        }
        long until = System.nanoTime() + 60_000_000_000L;
        try {
            while (duration.get() < 0 && System.nanoTime() < until) Thread.sleep(25);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean dedicatedServer() {
        try {
            return net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** A class of a {@code client} package ({@code com.mod.client.ClientProxy}, {@code net.minecraft.client.*} stand-ins). */
    static boolean clientPackage(String name) {
        return name.contains(".client.");
    }

    /** A translated legacy jar ({@code .legacyconnector/cache/<name>.jar}, the synthesized API included). */
    private static boolean translated(URI location) {
        if (location == null) return false;
        String s = location.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
        int jar = s.lastIndexOf(".jar");
        return jar > 0 && s.substring(0, jar).contains("/.legacyconnector/cache/");
    }

    /**
     * The module's classes. The game layer's module readers ({@code securemodules}) do not list their contents, so the jar or folder
     * behind the module's {@code union:} location is read directly (its central directory; a development build's class folders).
     */
    private static void collect(ResolvedModule module, boolean own, List<String> out) {
        List<Path> roots = roots(module.reference().location().orElse(null));
        if (roots.isEmpty()) return;
        List<String> entries = new ArrayList<>();
        java.util.Map<String, Path> files = new java.util.HashMap<>();
        for (Path root : roots) {
            try {
                if (Files.isDirectory(root)) {
                    try (Stream<Path> walk = Files.walk(root)) {
                        walk.filter(Files::isRegularFile).forEach(f -> {
                            String entry = root.relativize(f).toString().replace('\\', '/');
                            entries.add(entry);
                            files.put(entry, f);
                        });
                    }
                } else if (Files.isRegularFile(root)) {
                    try (ZipFile zip = new ZipFile(root.toFile())) {
                        Set<String> mixinPackages = own ? Set.of() : mixinPackages(zip);
                        var it = zip.entries();
                        while (it.hasMoreElements()) {
                            String entry = it.nextElement().getName();
                            String name = className(entry, own);
                            if (name != null && !inAny(name, mixinPackages)) out.add(name);
                        }
                    }
                }
            } catch (IOException | RuntimeException e) {
                LoggerFactory.getLogger("LegacyConnector/Perf").debug("class preload: could not list {}", root, e);
            }
        }
        if (!entries.isEmpty()) {
            Set<String> mixinPackages = own ? Set.of() : mixinPackages(entries, files);
            for (String entry : entries) {
                String name = className(entry, own);
                if (name != null && !inAny(name, mixinPackages)) out.add(name);
            }
        }
    }

    private static boolean inAny(String name, Set<String> packages) {
        for (String p : packages) if (name.startsWith(p)) return true;
        return false;
    }

    /** The class an entry holds, or null when it is not one to preload. */
    private static String className(String entry, boolean own) {
        if (!entry.endsWith(".class") || entry.startsWith("META-INF/") || entry.endsWith("module-info.class") || entry.endsWith("package-info.class")) return null;
        // the layer's own module: only the legacy API shim (its mixins, bridges and compat classes load when they are used)
        if (own && !entry.startsWith("legacyconnector/")) return null;
        return entry.substring(0, entry.length() - 6).replace('/', '.');
    }

    /** The jar or folders of a module location: {@code union:/C:/path/x.jar%23316!/} (one or more {@code %23}-joined paths), or {@code file:}. */
    private static List<Path> roots(URI location) {
        if (location == null) return List.of();
        try {
            if ("file".equals(location.getScheme())) return List.of(Path.of(location));
            String s = location.getRawSchemeSpecificPart();
            int bang = s.indexOf("!/");
            if (bang >= 0) s = s.substring(0, bang);
            List<Path> roots = new ArrayList<>();
            for (String part : s.split("%23|#")) {
                if (part.isEmpty() || part.chars().allMatch(Character::isDigit)) continue;
                String decoded = java.net.URLDecoder.decode(part.replace("+", "%2B"), StandardCharsets.UTF_8);
                if (decoded.matches("/[A-Za-z]:/.*")) decoded = decoded.substring(1);
                roots.add(Path.of(decoded));
            }
            return roots;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private static boolean isMixinConfigName(String entry) {
        return entry.endsWith(".json") && (!entry.contains("/") || entry.toLowerCase(Locale.ROOT).contains("mixin"));
    }

    /** The packages of the jar's mixin configs (top-level JSON files that name a package): mixin classes must never be loaded. */
    private static Set<String> mixinPackages(ZipFile zip) throws IOException {
        Set<String> packages = new HashSet<>();
        var it = zip.entries();
        while (it.hasMoreElements()) {
            var entry = it.nextElement();
            if (!isMixinConfigName(entry.getName())) continue;
            try (InputStream in = zip.getInputStream(entry)) {
                addMixinPackage(new String(in.readNBytes(256 * 1024), StandardCharsets.UTF_8), packages);
            }
        }
        return packages;
    }

    private static Set<String> mixinPackages(List<String> entries, java.util.Map<String, Path> files) {
        Set<String> packages = new HashSet<>();
        for (String entry : entries) {
            if (!isMixinConfigName(entry)) continue;
            try (InputStream in = Files.newInputStream(files.get(entry))) {
                addMixinPackage(new String(in.readNBytes(256 * 1024), StandardCharsets.UTF_8), packages);
            } catch (IOException | RuntimeException e) {
                // not readable: no package from it
            }
        }
        return packages;
    }

    private static void addMixinPackage(String text, Set<String> packages) {
        if (!text.contains("\"mixins\"") && !text.contains("\"client\"") && !text.contains("\"server\"")) return;
        Matcher m = MIXIN_PACKAGE.matcher(text);
        if (m.find()) packages.add(m.group(1) + ".");
    }
}
