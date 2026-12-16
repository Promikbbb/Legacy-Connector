package org.kylepitcock.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Recognition of Forge 1.19.2 jars ({@link Mc1192Jars}): source version 1.19.2, hosted as 1.20.1. */
class Mc1192JarsTest {
    @TempDir
    Path dir;

    @AfterEach
    void clearSwitch() {
        System.clearProperty(LoaderFlags.MC1192.property());
    }

    private static String toml(String loaderVersion, String forgeRange, String mcRange) {
        StringBuilder sb = new StringBuilder();
        sb.append("modLoader=\"javafml\"\n");
        if (loaderVersion != null) sb.append("loaderVersion=\"").append(loaderVersion).append("\"\n");
        sb.append("license=\"MIT\"\n[[mods]]\nmodId=\"examplemod\"\nversion=\"1.0\"\ndisplayName=\"Example\"\n");
        if (forgeRange != null) sb.append("[[dependencies.examplemod]]\nmodId=\"forge\"\nmandatory=true\nversionRange=\"").append(forgeRange).append("\"\n");
        if (mcRange != null) sb.append("[[dependencies.examplemod]]\nmodId=\"minecraft\"\nmandatory=true\nversionRange=\"").append(mcRange).append("\"\n");
        return sb.toString();
    }

    private Path jar(String name, String toml, String classRef) throws IOException {
        Path p = dir.resolve(name);
        Files.createDirectories(p.getParent());
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(p))) {
            out.putNextEntry(new ZipEntry("META-INF/mods.toml"));
            out.write(toml.getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("example/Example.class"));
            // not a real class: the inspector only looks for names in the bytes (constant pool)
            out.write(("Êþº¾ " + (classRef == null ? "net/minecraft/world/item/Item" : classRef)).getBytes(StandardCharsets.ISO_8859_1));
            out.closeEntry();
        }
        return p;
    }

    private static LegacyJar inspect(Path p) throws IOException {
        try (ZipFile zip = new ZipFile(p.toFile())) {
            return LegacyJarInspector.inspectForge1201(zip, p);
        }
    }

    @Test
    void minecraftRangeOf1192IsA1192Jar() throws IOException {
        LegacyJar j = inspect(jar("a.jar", toml("[43,)", "[43,)", "[1.19.2,1.20)"), null));
        assertNotNull(j);
        assertEquals(LegacyVersion.V1_20_1, j.version);
        assertEquals(LegacyVersion.V1_19_2, j.sourceVersion);
        assertTrue(j.versionEvidence.startsWith("Minecraft 1.19.2, mods.toml depends on minecraft [1.19.2,1.20)"), j.versionEvidence);
    }

    @Test
    void exactPinAnd119RangeCount() throws IOException {
        assertEquals(LegacyVersion.V1_19_2, inspect(jar("b.jar", toml("[43,)", null, "[1.19.2]"), null)).sourceVersion);
        assertEquals(LegacyVersion.V1_19_2, inspect(jar("c.jar", toml("[41,)", null, "[1.19,1.20)"), null)).sourceVersion);
    }

    @Test
    void forge43WithoutMinecraftRangeIsA1192Jar() throws IOException {
        LegacyJar j = inspect(jar("d.jar", toml("[43,)", null, null), null));
        assertEquals(LegacyVersion.V1_19_2, j.sourceVersion);
        assertTrue(j.versionEvidence.contains("Forge 43"), j.versionEvidence);
        // the Forge dependency range speaks too when loaderVersion is a placeholder
        assertEquals(LegacyVersion.V1_19_2, inspect(jar("e.jar", toml("[1,)", "[43.1.7,)", null), null)).sourceVersion);
    }

    @Test
    void forge43WithoutMinecraftRangeButALaterNameOrApiIsNot() throws IOException {
        // a 1.20.1 jar that kept its template's Forge [43,) and names no Minecraft version (Baubley Heart Canisters 1.20.1)
        assertNull(inspect(jar("bhc-1.20.1-1.1.1.jar", toml("[43,)", "[43,)", null), null)).sourceVersion);
        // or one whose classes use API added in 1.19.3 (the creative tab builder)
        assertNull(inspect(jar("k.jar", toml("[43,)", "[43,)", null), "net/minecraft/world/item/CreativeModeTab$Builder")).sourceVersion);
    }

    @Test
    void the120JarsStay120Jars() throws IOException {
        LegacyJar j = inspect(jar("f.jar", toml("[47,)", "[47,)", "[1.20.1,1.21)"), null));
        assertEquals(LegacyVersion.V1_20_1, j.version);
        assertNull(j.sourceVersion);
        assertNull(inspect(jar("g.jar", toml("[46,)", null, null), null)).sourceVersion);
        // 1.19.3 and 1.19.4 (Forge 44, 45) are closer to 1.20.1: not stage C's
        assertNull(inspect(jar("h.jar", toml("[45,)", null, null), null)).sourceVersion);
    }

    @Test
    void rangeOverBothVersionsNeedsClassEvidence() throws IOException {
        // [1.19.2,) also names 1.20.1: by itself the jar is taken as 1.20.1 (AlienEvo's case, see LegacyJarInspectorForge1201Test)
        assertNull(inspect(jar("i.jar", toml("[43,)", null, "[1.19.2,)"), null)).sourceVersion);
        // its classes use com.mojang.math (JOML since 1.19.3): built against 1.19.2
        LegacyJar j = inspect(jar("j.jar", toml("[43,)", null, "[1.19.2,)"), "com/mojang/math/Vector3f"));
        assertEquals(LegacyVersion.V1_19_2, j.sourceVersion);
        assertTrue(j.versionEvidence.contains("com.mojang.math.Vector3f"), j.versionEvidence);
        // the Forge bound does not settle a range over both versions (a template left-over in 1.20.1 jars)
        assertNull(inspect(jar("i2.jar", toml("[41,)", "[41,)", "[1.19,)"), null)).sourceVersion);
        // "*" is no range at all: the Forge bound speaks
        assertEquals(LegacyVersion.V1_19_2, inspect(jar("i3.jar", toml("[43,)", "*", "*"), null)).sourceVersion);
    }

    /** ATM8 run 94: SmartBrainLib 1.19.2 says minecraft [1.19,) and Forge [40,); only its file name says 1.19.2. */
    @Test
    void rangeOverBothVersionsWithA119FileName() throws IOException {
        LegacyJar j = inspect(jar("SmartBrainLib-forge-1.19.2-1.9.jar", toml("[40,)", "[40,)", "[1.19,)"), null));
        assertEquals(LegacyVersion.V1_19_2, j.sourceVersion);
        assertEquals(LegacyVersion.V1_19_2, inspect(jar("lib-1.19-2.0.jar", toml("[40,)", "[40,)", "[1.19,)"), null)).sourceVersion);
        // 1.19.3 / 1.19.4, a later name beside it, a later API, or Forge 44+: not taken
        assertNull(inspect(jar("lib-1.19.4-1.0.jar", toml("[40,)", "[40,)", "[1.19,)"), null)).sourceVersion);
        assertNull(inspect(jar("lib-1.19.2-1.20.1-1.0.jar", toml("[40,)", "[40,)", "[1.19,)"), null)).sourceVersion);
        assertNull(inspect(jar("lib-1.19.2-1.0.jar", toml("[40,)", "[40,)", "[1.19,)"), "net/minecraft/core/registries/BuiltInRegistries")).sourceVersion);
        assertNull(inspect(jar("lib-1.19.2-2.0.jar", toml("[45,)", "[45,)", "[1.19,)"), null)).sourceVersion);
    }

    /** ATM8 (Iron Furnaces 1.19.2): every range is a build-template placeholder that was never filled in; it says nothing, the file name does. */
    @Test
    void unfilledTemplatePlaceholdersAreNoRange() throws IOException {
        LegacyJar j = inspect(jar("ironfurnaces-1.19.2-3.6.5.jar",
                toml("${loader_version_range}", "${forge_version_range}", "${minecraft_version_range}"), null));
        assertNotNull(j);
        assertEquals(LegacyVersion.V1_19_2, j.sourceVersion, String.valueOf(j.versionEvidence));
        // a placeholder jar with a later file name stays a 1.20.1 jar
        LegacyJar later = inspect(jar("furnaces-1.20.1-4.0.jar",
                toml("${loader_version_range}", "${forge_version_range}", "${minecraft_version_range}"), null));
        assertTrue(later == null || later.sourceVersion == null);
    }

    @Test
    void srgIdsOnlyOlderGameHasCount() throws IOException {
        var only = new java.util.TreeSet<>(org.kylepitcock.legacyconnector.loader.mapping.SrgMojangTable.onlyIn("1.19.2"));
        org.junit.jupiter.api.Assumptions.assumeTrue(only.size() >= 2, "1.19.2 and 1.20.1 SRG tables not on the test classpath");
        var it = only.iterator();
        String ids = " " + it.next() + " " + it.next() + " ";
        LegacyJar j = inspect(jar("s.jar", toml("[38,)", "*", "*"), ids));
        assertEquals(LegacyVersion.V1_19_2, j.sourceVersion);
        assertTrue(j.versionEvidence.contains("SRG ids only 1.19.2 has"), j.versionEvidence);
        // one id is not enough, and ids inside longer names do not count
        assertNull(inspect(jar("s1.jar", toml("[38,)", "*", "[1.19,)"), " " + only.first() + " ")).sourceVersion);
        assertNull(inspect(jar("s2.jar", toml("[38,)", "*", "[1.19,)"), " x" + only.first() + " y" + only.last() + " ")).sourceVersion);
    }

    private Path withPack(Path jar, int packFormat) throws IOException {
        Path p = dir.resolve("pack-" + jar.getFileName());
        try (ZipFile in = new ZipFile(jar.toFile()); ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(p))) {
            for (var en = in.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                out.putNextEntry(new ZipEntry(e.getName()));
                out.write(in.getInputStream(e).readAllBytes());
                out.closeEntry();
            }
            out.putNextEntry(new ZipEntry("pack.mcmeta"));
            out.write(("{\"pack\": {\"description\": \"x\", \"pack_format\": " + packFormat + "}}").getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        return Files.move(p, dir.resolve(jar.getFileName().toString().replace(".jar", "-p.jar")));
    }

    @Test
    void rangeOverBothVersionsWithThe119PackFormatAndNoNewerApi() throws IOException {
        // Thermal Integration: minecraft [1.19.2,), Forge [43.1.1,), pack_format 10, nothing of 1.19.3+ in the classes
        LegacyJar j = inspect(withPack(jar("ti.jar", toml("[43,)", "[43.1.1,)", "[1.19.2,)"), null), 10));
        assertEquals(LegacyVersion.V1_19_2, j.sourceVersion);
        assertTrue(j.versionEvidence.contains("pack_format 10"), j.versionEvidence);
        // the 1.20.1 data pack format, "1.20" in the name or a class that uses 1.19.3+ API keep it a 1.20.1 jar
        assertNull(inspect(withPack(jar("t15.jar", toml("[43,)", "[43,)", "[1.19.2,)"), null), 15)).sourceVersion);
        assertNull(inspect(withPack(jar("mod-1.20.1-1.0.jar", toml("[43,)", "[43,)", "[1.19.2,)"), null), 10)).sourceVersion);
        assertNull(inspect(withPack(jar("tn.jar", toml("[43,)", "[43,)", "[1.19.2,)"), "net/minecraft/core/registries/BuiltInRegistries"), 10)).sourceVersion);
        // a Forge bound of 1.19.3+ is not a template left-over
        assertNull(inspect(withPack(jar("t44.jar", toml("[44,)", "[44,)", "[1.19.2,)"), null), 10)).sourceVersion);
    }

    @Test
    void switchOffKeepsTheOldBehaviour() throws IOException {
        System.setProperty(LoaderFlags.MC1192.property(), "false");
        LegacyJar j = inspect(jar("k.jar", toml("[43,)", "[43,)", null), null));
        assertNotNull(j);
        assertNull(j.sourceVersion);
        assertEquals(LegacyVersion.V1_20_1, j.version);
        // with a 1.19.2-only range and the switch off the jar is not taken by the 1.20.1 detector either, as before
        assertNull(inspect(jar("l.jar", toml("[43,)", "[43,)", "[1.19.2,1.20)"), null)));
    }

    @Test
    void folderSpeaksWhenNothingIsDeclared() throws IOException {
        String bare = "modLoader=\"javafml\"\nlicense=\"MIT\"\n[[mods]]\nmodId=\"examplemod\"\nversion=\"1.0\"\n";
        assertEquals(LegacyVersion.V1_19_2, inspect(jar("1.19.2/m.jar", bare, null)).sourceVersion);
    }

    @Test
    void versionIsASourceVersionHostedBy1201() {
        assertEquals(LegacyVersion.V1_20_1, LegacyVersion.V1_19_2.forward());
        assertEquals(LegacyVersion.V1_20_1, LegacyVersion.V1_19_2.family());
        assertEquals("legacyconnector/v1_20_1/", LegacyVersion.V1_19_2.linkPrefix());
    }
}
