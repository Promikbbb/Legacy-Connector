package org.kylepitcock.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class QuarantineTest {
    private static final String BUILD = "83d73ac87b7e5717";

    private static LegacyJar jar(Path file) {
        LegacyJar jar = new LegacyJar(file);
        jar.version = LegacyVersion.V1_20_1;
        LegacyModDecl mod = new LegacyModDecl();
        mod.legacyId = "tcon";
        jar.mods.add(mod);
        return jar;
    }

    private static Path quarantine(Path dir) {
        return dir.resolve(".legacyconnector").resolve(Quarantine.FILE);
    }

    /** The row the run time writes: the loaded-file columns of the jar, then the reason. */
    private static void quarantineAsRunTime(Path dir, LegacyJar jar, String build) throws Exception {
        Quarantine.writeLoaded(dir, List.of(jar), build);
        String loaded = Files.readString(dir.resolve(".legacyconnector").resolve(Quarantine.LOADED_FILE)).trim();
        Files.writeString(quarantine(dir), loaded + "\tIllegalStateException: boom\nbad line\n# note\n");
    }

    @Test
    void entryOfTheCurrentBuildAppliesToItsJar(@TempDir Path dir) throws Exception {
        Path jarFile = Files.write(Files.createDirectories(dir.resolve("mods")).resolve("tc.jar"), new byte[] {1, 2, 3});
        LegacyJar jar = jar(jarFile);
        quarantineAsRunTime(dir, jar, BUILD);
        Map<String, Quarantine.Entry> entries = Quarantine.read(dir, BUILD);
        assertEquals(1, entries.size());
        assertNotNull(Quarantine.matching(entries, jar));
        assertTrue(Files.readString(quarantine(dir)).startsWith("tcon\t"), "a current entry stays in the file");
    }

    @Test
    void aChangedJarGetsAnotherTry(@TempDir Path dir) throws Exception {
        Path jarFile = Files.write(Files.createDirectories(dir.resolve("mods")).resolve("tc.jar"), new byte[] {1, 2, 3});
        LegacyJar jar = jar(jarFile);
        quarantineAsRunTime(dir, jar, BUILD);
        Map<String, Quarantine.Entry> entries = Quarantine.read(dir, BUILD);
        Files.write(jarFile, new byte[] {1, 2, 3, 4}); // a new version of the mod, other size
        assertNull(Quarantine.matching(entries, jar));
        Files.write(jarFile, new byte[] {5, 6, 7}); // same size, newer file
        Files.setLastModifiedTime(jarFile, FileTime.fromMillis(Files.getLastModifiedTime(jarFile).toMillis() + 60_000));
        assertNull(Quarantine.matching(entries, jar));
    }

    @Test
    void clientOnlyEntryAppliesOnADedicatedServerOnly(@TempDir Path dir) throws Exception {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        Path jarFile = mods.resolve("tips.jar");
        Files.write(jarFile, new byte[] {1, 2, 3});
        LegacyJar jar = new LegacyJar(jarFile);
        jar.version = LegacyVersion.V1_20_1;
        LegacyModDecl mod = new LegacyModDecl();
        mod.legacyId = "tips";
        jar.mods.add(mod);
        Quarantine.writeLoaded(dir, List.of(jar), BUILD);
        String loaded = Files.readString(dir.resolve(".legacyconnector").resolve(Quarantine.LOADED_FILE)).trim();
        Files.writeString(quarantine(dir),
                loaded + "\t" + Quarantine.CLIENT_ONLY + "loading it needs the client class net.minecraft.client.player.LocalPlayer on a dedicated server\n");
        Map<String, Quarantine.Entry> entries = Quarantine.read(dir, BUILD);
        assertNotNull(Quarantine.matching(entries, jar, "SERVER"));
        assertNull(Quarantine.matching(entries, jar, "CLIENT")); // a client in the same folder still loads it
    }

    @Test
    void anotherBuildsEntriesAreRetriedAndRemoved(@TempDir Path dir) throws Exception {
        Path jarFile = Files.write(Files.createDirectories(dir.resolve("mods")).resolve("tc.jar"), new byte[] {1, 2, 3});
        LegacyJar jar = jar(jarFile);
        quarantineAsRunTime(dir, jar, "0000older");
        Map<String, Quarantine.Entry> entries = Quarantine.read(dir, BUILD);
        assertTrue(entries.isEmpty());
        assertNull(Quarantine.matching(entries, jar));
        assertFalse(Files.readString(quarantine(dir)).contains("tcon\t"), "the stale row is gone from the file");
    }

    @Test
    void rowsOfTheOldFormatAreStale(@TempDir Path dir) throws Exception {
        Files.createDirectories(dir.resolve(".legacyconnector"));
        Files.writeString(quarantine(dir), "tcon\ttc.jar\t3\tIllegalStateException: boom\n");
        assertTrue(Quarantine.read(dir, BUILD).isEmpty());
        assertFalse(Files.exists(quarantine(dir)), "a file left with nothing is deleted");
    }

    @Test
    void disabledByDefaultAndOptInThroughConfig(@TempDir Path dir) throws Exception {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        assertFalse(Quarantine.enabled(mods), "auto-quarantine must default to off");
        Path config = Files.createDirectories(dir.resolve("config")).resolve("legacyconnector.properties");
        Files.writeString(config, "quarantine.enabled = true\n");
        assertTrue(Quarantine.enabled(mods));
        Files.writeString(config, "quarantine.enabled = false\n");
        assertFalse(Quarantine.enabled(mods));
    }
}
