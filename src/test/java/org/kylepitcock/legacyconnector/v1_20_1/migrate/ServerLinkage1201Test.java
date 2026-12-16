package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The helper classes translated mods call run on dedicated servers too: a class used there must link without the client classes, which a server refuses to
 * load. The JVM verifier loads a class to check an assignment (a nested sprite subclass handed to a method that takes the sprite), so one client helper
 * in a common class failed every call into that class on a server. This loads each helper class in a loader that has no client classes and lists the
 * ones that fail. Classes that extend a client type, or whose name holds "Client", are client classes by nature and are left out; the rest must link or be in
 * {@link #CLIENT_ONLY}. (Before the split of {@code Round3ClientCompat}, {@code Round3Compat} failed here: its sprite subclass needed {@code TextureAtlasSprite}.)
 */
class ServerLinkage1201Test {
    private static final String PACKAGE = "org.kylepitcock.legacyconnector.v1_20_1.migrate.";

    /**
     * Stand-ins for classes that were client classes in 1.20.1 as well, so only client code reaches them (their names hold no "Client": classes whose names
     * do are client helpers by the package's convention and are not checked). A helper that common code calls must never be added here.
     */
    private static final Set<String> CLIENT_ONLY = Set.of(
            "ConnectionCompat", // Minecraft, ConnectScreen, ServerData, User calls
            "CuriosHumanoidRender", // Curios ICurioRenderer.HumanoidRender (client API)
            "LegacyBookAccess", // BookViewScreen.BookAccess (client screen API)
            "LegacyBookAccess$Wrapped",
            "LegacyMultipartBuilder", // MultipartModelData.Builder (client model data)
            "LegacySearchRegistry"); // client SearchRegistry

    private static boolean clientName(String name) {
        return name.startsWith("net.minecraft.client.") || name.startsWith("net.neoforged.neoforge.client.");
    }

    /** Loads the package's classes itself (so their links resolve here) and refuses the client packages; everything else comes from the test class path. */
    private static final class ServerLoader extends ClassLoader {
        ServerLoader(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (clientName(name)) throw new ClassNotFoundException(name + " (client class on a server)");
            if (!name.startsWith(PACKAGE)) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                if (c == null) {
                    try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                        if (in == null) throw new ClassNotFoundException(name);
                        byte[] b = in.readAllBytes();
                        c = defineClass(name, b, 0, b.length);
                    } catch (IOException e) {
                        throw new ClassNotFoundException(name, e);
                    }
                }
                if (resolve) resolveClass(c);
                return c;
            }
        }
    }

    /** Whether the class (as the normal loader has it) extends or implements a client type somewhere up its hierarchy, or is nested in such a class. */
    private static boolean clientByNature(Class<?> c) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) {
            if (clientName(k.getName())) return true;
            for (Class<?> i : k.getInterfaces()) if (clientName(i.getName()) || clientByNature(i)) return true;
        }
        Class<?> outer = c.getEnclosingClass();
        return outer != null && clientByNature(outer);
    }

    private static Throwable rootClientError(Throwable t) {
        for (Throwable k = t; k != null; k = k.getCause()) {
            if (k instanceof NoClassDefFoundError || k instanceof ClassNotFoundException) {
                String m = String.valueOf(k.getMessage()).replace('/', '.');
                if (m.contains("net.minecraft.client.") || m.contains("net.neoforged.neoforge.client.")) return k;
            }
        }
        return null;
    }

    /**
     * Initializing a helper initializes the Minecraft classes it reads (from the normal loader, shared with the other tests of this JVM): without the
     * bootstrap a static registry read failed their initialization for good ("Not bootstrapped"), and every later test of the JVM that used them failed.
     */
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        // as a game does it: FML's mod list exists before Minecraft's bootstrap (the block properties read it)
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void commonHelpersLinkWithoutClientClasses() throws Exception {
        URL dir = ServerLinkage1201Test.class.getClassLoader().getResource(PACKAGE.replace('.', '/') + "Round3Compat.class");
        Path folder = Paths.get(dir.toURI()).getParent();
        List<String> names = new ArrayList<>();
        try (Stream<Path> s = Files.list(folder)) {
            s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".class")).forEach(n -> names.add(PACKAGE + n.substring(0, n.length() - 6)));
        }
        TreeMap<String, String> failing = new TreeMap<>();
        ClassLoader normal = ServerLinkage1201Test.class.getClassLoader();
        for (String name : names) {
            if (name.substring(PACKAGE.length()).contains("Client")) continue;
            Class<?> plain;
            try {
                plain = Class.forName(name, false, normal);
                if (clientByNature(plain)) continue;
            } catch (Throwable t) {
                continue; // the normal loader cannot even see its hierarchy: not this test's business
            }
            ServerLoader server = new ServerLoader(normal);
            try {
                // initializing links the class first, and linking runs the verifier, which loads the classes an assignment check needs (reflection
                // over the methods would load every signature type, which the JVM does not do: that would report helpers that are fine)
                Class.forName(name, true, server);
            } catch (Throwable t) {
                Throwable client = rootClientError(t);
                if (client != null) failing.put(name.substring(PACKAGE.length()), client.getMessage());
            }
        }
        TreeSet<String> unexpected = new TreeSet<>(failing.keySet());
        unexpected.removeAll(CLIENT_ONLY);
        StringBuilder why = new StringBuilder();
        for (String n : unexpected) why.append(n).append(": ").append(failing.get(n)).append('\n');
        assertEquals("", why.toString(), "helper classes that do not link on a dedicated server");
    }
}
