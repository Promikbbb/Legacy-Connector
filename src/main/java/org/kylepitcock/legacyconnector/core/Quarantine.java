package org.kylepitcock.legacyconnector.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.ModLoadingIssue;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writer of the quarantine list the loader reads at the next start (loader class {@code Quarantine} documents the format and the reasons).
 * When the game ends with loading errors that name a translated 1.20.1 mod, that mod is listed, so the next launch leaves it out
 * and the rest of the pack starts. A shutdown hook does it because a loading error stops FML before any later event could.
 * Each row carries the jar's identity and the loader build from {@code loaded-1201.tsv}, so an update of the mod or of the layer retries it.
 */
public final class Quarantine {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Quarantine");

    private Quarantine() {}

    public static void install(Set<String> modIds) {
        if (modIds.isEmpty() || !LegacyConfig.quarantineEnabled()) return;
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                record(modIds, ModLoader.getLoadingIssues());
            } catch (Throwable t) {
                // a shutdown hook must not fail the shutdown
            }
        }, "LegacyConnector-quarantine"));
    }

    /** Writes one mod to the list at once (a handler of the mod threw during loading and was contained, see {@code LoadGuard1201}). */
    public static void recordNow(String modId, String reason) {
        if (!LegacyConfig.quarantineEnabled()) return;
        Path dir = FMLPaths.GAMEDIR.get().resolve(".legacyconnector");
        String jar = loaded(dir.resolve("loaded-1201.tsv")).get(modId);
        if (jar == null) return;
        try {
            Path file = dir.resolve("quarantine.tsv");
            List<String> lines = new ArrayList<>();
            if (Files.isRegularFile(file)) lines.addAll(Files.readAllLines(file, StandardCharsets.UTF_8));
            lines.removeIf(l -> l.startsWith(modId + "\t"));
            lines.add(modId + "\t" + jar + "\t" + clean(reason));
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.warn("Could not write the quarantine list: {}", e.toString());
        }
    }

    static void record(Set<String> modIds, List<ModLoadingIssue> issues) {
        Map<String, String> failed = new LinkedHashMap<>();
        for (ModLoadingIssue issue : issues) {
            if (issue.severity() != ModLoadingIssue.Severity.ERROR || issue.affectedMod() == null) continue;
            String id = issue.affectedMod().getModId();
            if (!modIds.contains(id) || failed.containsKey(id)) continue;
            String key = issue.translationKey() == null ? "" : issue.translationKey();
            // a missing or wrong dependency is the pack's to fix, not a defect of the mod: installing it must not leave the mod disabled
            if (key.contains("dependency") || key.contains("missing")) continue;
            failed.put(id, reason(issue));
        }
        write(failed);
    }

    /** Marks one translated mod as failed for the next launch (an attributed error outside the loading issues); no-op for a mod this launch did not load from a jar. */
    public static synchronized void mark(String modId, String reason) {
        if (modId == null || !LegacyConfig.quarantineEnabled()) return;
        String text = reason == null ? "" : reason.replaceAll("[\\t\\r\\n]+", " ");
        write(Map.of(modId, text));
    }

    private static synchronized void write(Map<String, String> failed) {
        if (failed.isEmpty()) return;
        Path dir = FMLPaths.GAMEDIR.get().resolve(".legacyconnector");
        Map<String, String> loaded = loaded(dir.resolve("loaded-1201.tsv"));
        List<String> lines = new ArrayList<>();
        try {
            Path file = dir.resolve("quarantine.tsv");
            if (Files.isRegularFile(file)) lines.addAll(Files.readAllLines(file, StandardCharsets.UTF_8));
            for (Map.Entry<String, String> e : failed.entrySet()) {
                String jar = loaded.get(e.getKey());
                if (jar == null) continue;
                lines.removeIf(l -> l.startsWith(e.getKey() + "\t"));
                lines.add(e.getKey() + "\t" + jar + "\t" + clean(e.getValue()));
                LOG.error("Legacy Connector will leave {} out on the next launch: {}", e.getKey(), e.getValue());
            }
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.warn("Could not write the quarantine list: {}", e.toString());
        }
    }

    /** Prefix of a reason that applies only on a dedicated server (the loader's {@code Quarantine.appliesHere}). */
    public static final String CLIENT_ONLY = "client-only: ";

    /**
     * The reason for a mod that a dedicated server refused because loading it needs a client class (its own code or a library's, in a constructor, a
     * static initializer or the verifier's type check), without the mod declaring itself client-only: a Forge server of its version refused it the same
     * way, and its players ran it on clients only. Null when {@code t} is not that, or this is not a dedicated server.
     */
    public static String clientOnlyReason(Throwable t) {
        if (t == null || !net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer()) return null;
        for (int i = 0; t != null && i < 16; i++, t = t.getCause() == t ? null : t.getCause()) {
            String m = t.getMessage();
            if (m == null) continue;
            java.util.regex.Matcher c = java.util.regex.Pattern.compile("load class (\\S+) for invalid dist DEDICATED_SERVER").matcher(m);
            if (c.find()) return CLIENT_ONLY + "loading it needs the client class " + c.group(1).replace('/', '.') + " on a dedicated server";
        }
        return null;
    }

    private static String reason(ModLoadingIssue issue) {
        Throwable c = issue.cause();
        String clientOnly = clientOnlyReason(c);
        if (clientOnly != null) return clientOnly;
        String text;
        if (c != null) {
            while (c.getCause() != null && c.getCause() != c) c = c.getCause();
            text = c.getClass().getSimpleName() + (c.getMessage() == null ? "" : ": " + c.getMessage());
        } else {
            text = String.valueOf(issue.translationKey());
        }
        text = text.replaceAll("\\s+", " ").trim();
        return text.length() > 160 ? text.substring(0, 160) + "..." : text;
    }

    private static String clean(String reason) {
        return reason == null ? "" : reason.replaceAll("[\\t\\r\\n]+", " ");
    }

    /**
     * Each mod id's jar identity as the loader wrote it (file name, size, modification time, loader build: every column after the id), copied into
     * the quarantine row so the loader can tell whether the jar or the layer changed since.
     */
    static Map<String, String> loaded(Path file) {
        Map<String, String> out = new LinkedHashMap<>();
        try {
            if (!Files.isRegularFile(file)) return out;
            for (String l : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                int tab = l.indexOf('\t');
                if (tab > 0 && tab < l.length() - 1) out.putIfAbsent(l.substring(0, tab), l.substring(tab + 1));
            }
        } catch (IOException ignored) {
            // nothing to stamp with: no entry is written
        }
        return out;
    }
}
