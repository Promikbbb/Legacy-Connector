package org.kylepitcock.legacyconnector.loader.transform;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.jar.JarInputStream;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** A plain library nested in a Forge 1.20.1 jar is a game library, as Forge's jar-in-jar locator loaded it. */
class NestedGameLibrary1201Test {
    private static byte[] jar(String type, String... names) throws IOException {
        Manifest m = new Manifest();
        m.getMainAttributes().putValue("Manifest-Version", "1.0");
        if (type != null) m.getMainAttributes().putValue("FMLModType", type);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (JarOutputStream jos = new JarOutputStream(out, m)) {
            for (String n : names) {
                jos.putNextEntry(new ZipEntry(n));
                jos.write(new byte[] {1, 2, 3});
                jos.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static Manifest manifest(byte[] jar) throws IOException {
        try (JarInputStream in = new JarInputStream(new ByteArrayInputStream(jar))) {
            return in.getManifest();
        }
    }

    @Test
    void aPlainLibraryBecomesAGameLibraryWithoutItsSignature() throws IOException {
        byte[] lib = jar(null, "module-info.class", "org/lib/internal/Impl.class", "META-INF/LIB.SF", "META-INF/LIB.RSA");
        byte[] out = Forge1201Transformer.gameLibrary(lib, "META-INF/jarjar/lib.jar", new LegacyJarTransformer.Result());
        assertEquals("GAMELIBRARY", manifest(out).getMainAttributes().getValue("FMLModType"));
        try (JarInputStream in = new JarInputStream(new ByteArrayInputStream(out))) {
            int classes = 0;
            for (var e = in.getNextJarEntry(); e != null; e = in.getNextJarEntry()) {
                assertNull(e.getName().endsWith(".SF") || e.getName().endsWith(".RSA") ? e.getName() : null);
                if (e.getName().endsWith(".class")) classes++;
            }
            assertEquals(2, classes);
        }
    }

    @Test
    void aTypedJarAModAndAResourceJarAreKept() throws IOException {
        byte[] typed = jar("LIBRARY", "org/lib/A.class");
        assertArrayEquals(typed, Forge1201Transformer.gameLibrary(typed, "META-INF/jarjar/t.jar", new LegacyJarTransformer.Result()));
        byte[] mod = jar(null, "META-INF/mods.toml", "org/mod/A.class");
        assertArrayEquals(mod, Forge1201Transformer.gameLibrary(mod, "META-INF/jarjar/m.jar", new LegacyJarTransformer.Result()));
        byte[] resources = jar(null, "assets/x/lang/en_us.json");
        assertArrayEquals(resources, Forge1201Transformer.gameLibrary(resources, "META-INF/jarjar/r.jar", new LegacyJarTransformer.Result()));
    }
}
