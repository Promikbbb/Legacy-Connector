package org.kylepitcock.legacyconnector.loader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mods that broke the previous launch. The run time (core/Quarantine) writes {@code .legacyconnector/quarantine.tsv} when a 1.20.1 mod
 * reported a loading error; this class reads it at the next start and the locator leaves those jars out, so a pack with one broken
 * mod starts instead of crashing on every launch.
 *
 * <p>Off by default ({@code quarantine.enabled=false}); set {@code quarantine.enabled=true} in {@code config/legacyconnector.properties}
 * to skip jars that failed the previous launch. Deleting the file, or leaving {@code quarantine.enabled=false}, tries everything again.
 *
 * <p>Format: {@code fmlId TAB jar file name TAB jar size TAB jar modified (ms) TAB loader build id TAB reason}. The run time copies the four
 * jar columns from {@link #LOADED_FILE}, which {@link #writeLoaded} writes at every start; this class is the reader of the same format.
 */
public final class Quarantine {
    public static final String FILE = "quarantine.tsv";
    public static final String LOADED_FILE = "loaded-1201.tsv";
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");

    public record Entry(String modId, String jarName, long jarSize, long jarModified, String build, String reason) {}

    private Quarantine() {}

    public static boolean enabled(Path modsDir) {
        return "true".equalsIgnoreCase(LibraryBridges.readConfig(modsDir).getProperty("quarantine.enabled", "false").trim());
    }

    /**
     * The entries written by this build ({@code build}, the loader build id). Rows of another build, or of an older format without one, get another
     * try: they are removed from the file, with one log line saying how many mods that frees.
     */
    public static Map<String, Entry> read(Path gameDir, String build) {
        Map<String, Entry> out = new HashMap<>();
        Path file = gameDir.resolve(".legacyconnector").resolve(FILE);
        if (!Files.isRegularFile(file)) return out;
        String current = build == null ? "" : build.trim();
        List<String> kept = new ArrayList<>();
        Set<String> stale = new LinkedHashSet<>();
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] p = line.split("\t", 6);
                if (p.length < 3 || p[0].isBlank() || p[0].startsWith("#")) {
                    kept.add(line);
                    continue;
                }
                Entry e = parse(p);
                if (e == null || !e.build().equals(current)) {
                    stale.add(p[0]);
                    continue;
                }
                out.put(e.modId(), e);
                kept.add(line);
            }
        } catch (IOException e) {
            return out; // an unreadable list quarantines nothing
        }
        if (!stale.isEmpty()) {
            LOG.info("Legacy Connector: {} quarantined mod(s) get another try with this Legacy Connector build: {}", stale.size(), String.join(", ", stale));
            try {
                if (kept.stream().allMatch(l -> l.isBlank() || l.startsWith("#"))) Files.deleteIfExists(file);
                else Files.write(file, kept, StandardCharsets.UTF_8);
            } catch (IOException e) {
                // the stale rows are ignored in memory either way
            }
        }
        return out;
    }

    /** Prefix of a reason written by a dedicated server for a mod that needs client classes to load (run time {@code Quarantine.clientOnlyReason}). */
    public static final String CLIENT_ONLY = "client-only: ";

    /** A client-only entry applies on a dedicated server only: a client in the same folder loads the mod. */
    public static boolean appliesHere(Entry e, String side) {
        return !e.reason().startsWith(CLIENT_ONLY) || "SERVER".equals(side);
    }

    /** The entry that applies to this jar (same mod id, file name, size and modification time) on this side, or null. */
    public static Entry matching(Map<String, Entry> entries, LegacyJar jar, String side) {
        Entry e = matching(entries, jar);
        return e != null && appliesHere(e, side) ? e : null;
    }

    /** A row of the current format, or null (an older format without the modification time and build, or a hand-edited line that does not parse). */
    private static Entry parse(String[] p) {
        if (p.length < 5) return null;
        try {
            return new Entry(p[0], p[1], Long.parseLong(p[2].trim()), Long.parseLong(p[3].trim()), p[4].trim(), p.length > 5 ? p[5] : "");
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The entry that applies to this jar (same mod id, file name, size and modification time), or null. */
    public static Entry matching(Map<String, Entry> entries, LegacyJar jar) {
        if (entries.isEmpty() || jar.version != LegacyVersion.V1_20_1 || jar.path == null) return null;
        long size, modified;
        try {
            size = Files.size(jar.path);
            modified = Files.getLastModifiedTime(jar.path).toMillis();
        } catch (IOException e) {
            return null;
        }
        for (LegacyModDecl mod : jar.mods) {
            Entry e = entries.get(mod.fmlId());
            if (e != null && e.jarName().equals(jar.path.getFileName().toString()) && e.jarSize() == size && e.jarModified() == modified) return e;
        }
        return null;
    }

    /**
     * Written at every start: which jar each 1.20.1 mod id came from, and the loader build, so the run time can stamp a failure with the jar's identity
     * and the build that saw it.
     */
    public static void writeLoaded(Path gameDir, List<LegacyJar> jars, String build) {
        String b = build == null ? "" : build.trim();
        List<String> lines = new ArrayList<>();
        for (LegacyJar jar : jars) {
            if (jar.version != LegacyVersion.V1_20_1 || jar.path == null) continue;
            try {
                long size = Files.size(jar.path);
                long modified = Files.getLastModifiedTime(jar.path).toMillis();
                for (LegacyModDecl mod : jar.mods) lines.add(mod.fmlId() + "\t" + jar.path.getFileName() + "\t" + size + "\t" + modified + "\t" + b);
            } catch (IOException ignored) {
                // no identity, no entry
            }
        }
        try {
            Path dir = gameDir.resolve(".legacyconnector");
            Files.createDirectories(dir);
            Files.write(dir.resolve(LOADED_FILE), lines, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // the quarantine just cannot record this launch's failures
        }
    }

    /** The message for a jar left out by an entry. */
    public static String leftOutText(Entry e) {
        return "it failed to load on the previous launch (" + e.reason() + "); it is tried again automatically after a Legacy Connector or mod update, "
                + "or when .legacyconnector/quarantine.tsv is deleted";
    }
}
