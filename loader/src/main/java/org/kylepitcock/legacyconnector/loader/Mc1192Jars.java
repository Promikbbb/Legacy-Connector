package org.kylepitcock.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Minecraft 1.19.2 (Forge 43.x) jars: recognised among the {@code mods.toml} jars the inspector takes for the in-place Forge chain, and marked
 * {@link LegacyJar#sourceVersion} = {@link LegacyVersion#V1_19_2}. The hosted version stays {@link LegacyVersion#V1_20_1} (same transformer, same
 * facades); the marker makes the transformer run forward stage C (1.19.2 to 1.20.1, tables in {@code legacyconnector/forward/1.19.2/}) before stage D
 * and use the 1.19.2 SRG names under the 1.20.1 ones. See docs/wiki/Legacy-1.19.2.md.
 *
 * <p>Switching it off ({@code versions.minecraft1192=false}) keeps the old behaviour: such jars are translated as if they were 1.20.1 jars.</p>
 */
public final class Mc1192Jars {
    /** The folder {@code mods/1.19.2/} holds 1.19.2 jars only. */
    public static final String FOLDER = "1.19.2";
    public static final String CONFIG_KEY = "versions.minecraft1192";

    private static volatile boolean configured = true;

    private Mc1192Jars() {}

    /** Reads the toggle from the layer's config (next to the mods folder); called once per startup by the locator. */
    public static void configure(Properties config) {
        String v = config.getProperty(CONFIG_KEY);
        configured = v == null || v.isBlank() || !v.trim().equalsIgnoreCase("false");
    }

    /** THE question "is 1.19.2 handling on": the system property when set, else the config key; default true. */
    public static boolean enabled() {
        String prop = LoaderFlags.MC1192.get();
        if (prop != null && !prop.isBlank()) return Boolean.parseBoolean(prop.trim());
        return configured;
    }

    /**
     * Why a {@code mods.toml} jar is a Minecraft 1.19.2 jar, or null. {@code toml} is the file's text with multi-line strings blanked, {@code mc} the
     * {@code minecraft} dependency range (null: none declared), {@code forgeMajor} the lower bound of the Forge (or loader) range (-1: none).
     * <ol>
     *   <li>a {@code minecraft} range that contains 1.19.2 and not 1.20.1 ({@code [1.19.2]}, {@code [1.19,1.20)}): 1.19.0 and 1.19.1 jars are taken too,
     *       their API is 1.19.2's but for a handful of members;</li>
     *   <li>no range ({@code *} or none): Forge (or {@code loaderVersion}) 41 to 43, the Forge of 1.19 to 1.19.2;</li>
     *   <li>a range that contains both ({@code [1.19,)}; the Forge bound is then often a template left-over), or no range and a Forge bound below 41 or
     *       none: classes that use API 1.19.3 removed ({@link #classEvidence}) or SRG ids that only 1.19.2 has ({@link #srgEvidence});</li>
     *   <li>nothing declared at all: also the file sitting in {@code mods/1.19.2/}.</li>
     * </ol>
     * Forge 44 and later (1.19.3 and up) is left as it is: its API is closer to 1.20.1 than to 1.19.2.
     */
    static String evidence(ZipFile zip, Path path, String mc, int forgeMajor) throws IOException {
        if (!enabled()) return null;
        // an unfilled build-template placeholder ("${minecraft_version_range}", Iron Furnaces 1.19.2) states no range either
        boolean wide = mc == null || mc.isBlank() || mc.strip().equals("*") || mc.contains("${");
        if (!wide) {
            boolean has1192 = LegacyJarInspector.rangeContains(mc, new int[] {1, 19, 2}) || mc.strip().matches("1\\.19(\\.[0-2])?");
            if (!has1192) return null;
            if (!LegacyJarInspector.rangeContains(mc, new int[] {1, 20, 1})) return "mods.toml depends on minecraft " + mc + corroboration(zip);
        }
        String declared = wide ? "" : "mods.toml depends on minecraft " + mc + " and ";
        // a stated range over both versions makes the Forge bound a template left-over (a 1.20.1 jar that still says Forge [43,) and minecraft [1.19.2,)):
        // only the classes speak then
        // a jar that names no Minecraft version and asks for Forge [43,) is often a later jar that kept its template's bound (Baubley Heart Canisters
        // 1.20.1): its file name or its use of API added in 1.19.3 or later says so
        if (wide && forgeMajor >= 41 && forgeMajor <= 43 && !laterJar(zip, path))
            return "mods.toml needs Forge " + forgeMajor + " (Minecraft 1.19 to 1.19.2)" + corroboration(zip);
        if (forgeMajor >= 44) return null;
        if (wide && forgeMajor < 0 && inFolder(path)) return "the file is in mods/" + FOLDER + "/";
        String classes = classEvidence(zip);
        if (classes == null) classes = srgEvidence(zip);
        if (classes == null && !wide && forgeMajor >= 41 && forgeMajor <= 43) classes = templateEvidence(zip, path, forgeMajor);
        if (classes == null) classes = nameEvidence(zip, path);
        return classes == null ? null : declared + classes;
    }

    /**
     * A range over both versions with every other sign of 1.19.2: Forge 41 to 43, the 1.19.x data pack format (9 or 10; 1.20.1 is 15), no "1.20" in the
     * file name and no class that uses API added in 1.19.3 or later (which a 1.19.2 jar cannot reference). Thermal Integration, LibX and many others of
     * ATM 8 declare {@code minecraft [1.19.2,)}: taken as 1.20.1 jars, their descriptors kept {@code CreativeModeTab} while the 1.19.2 jars calling them
     * had the stand-in, and neither linked to the other.
     */
    static String templateEvidence(ZipFile zip, Path path, int forgeMajor) throws IOException {
        if (laterName(path)) return null;
        ZipEntry pack = zip.getEntry("pack.mcmeta");
        if (pack == null) return null;
        String format;
        try (InputStream in = zip.getInputStream(pack)) {
            var f = java.util.regex.Pattern.compile("\"pack_format\"\\s*:\\s*(\\d+)").matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            if (!f.find() || !(f.group(1).equals("9") || f.group(1).equals("10"))) return null;
            format = f.group(1);
        }
        if (usesLaterApi(zip)) return null;
        return "Forge " + forgeMajor + " and pack.mcmeta pack_format " + format + ", no API of 1.19.3 or later in the classes";
    }

    /**
     * The last sign for a range over both versions (or none) whose classes say nothing either way: the file name names Minecraft 1.19 to 1.19.2
     * ({@code SmartBrainLib-forge-1.19.2-1.9.jar}, {@code minecraft [1.19,)} and Forge {@code [40,)}), names no later version, and no class uses API
     * added in 1.19.3 or later. Taken as 1.20.1 jars, such libraries kept 1.19.2 code that 1.19.4 broke (brain tasks typed {@code Behavior}).
     */
    static String nameEvidence(ZipFile zip, Path path) throws IOException {
        String name = path == null || path.getFileName() == null ? "" : path.getFileName().toString();
        if (!NAME_1192.matcher(name).find() || laterJar(zip, path)) return null;
        return "the file name names Minecraft 1.19 to 1.19.2, no API of 1.19.3 or later in the classes";
    }

    /** {@code 1.19}, {@code 1.19.0} to {@code 1.19.2} as a version in a file name (not 1.19.3, 1.19.4, 1.191 or 11.19). */
    private static final java.util.regex.Pattern NAME_1192 = java.util.regex.Pattern.compile("(?<![0-9.])1\\.19(?:\\.[0-2])?(?![0-9]|\\.[0-9])");

    /** A file name for Minecraft 1.20 or 1.21. */
    static boolean laterName(Path path) {
        String name = path == null || path.getFileName() == null ? "" : path.getFileName().toString();
        return name.contains("1.20") || name.contains("1.21");
    }

    /** A jar whose file name or classes say it was built for a version after 1.19.2. */
    static boolean laterJar(ZipFile zip, Path path) throws IOException {
        return laterName(path) || usesLaterApi(zip);
    }

    /** A class of the jar references API added in 1.19.3 or later. */
    static boolean usesLaterApi(ZipFile zip) throws IOException {
        for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
            ZipEntry e = en.nextElement();
            if (e.isDirectory() || !e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
            String bytes;
            try (InputStream in = zip.getInputStream(e)) {
                bytes = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
            }
            for (String marker : ADDED_IN_1193_OR_LATER) if (bytes.contains(marker)) return true;
        }
        return false;
    }

    /** Classes added in 1.19.3 or later: a jar that references one is not a 1.19.2 jar, whatever its metadata says. */
    private static final String[] ADDED_IN_1193_OR_LATER = {
            "net/minecraft/core/registries/BuiltInRegistries", "net/minecraft/core/registries/Registries", "net/minecraft/client/gui/GuiGraphics",
            "net/minecraft/world/item/CreativeModeTabs", "net/minecraft/world/item/CreativeModeTab$Builder", "net/minecraft/world/damagesource/DamageTypes",
            "net/minecraft/world/level/block/state/properties/BlockSetType", "org/joml/Vector3f"};

    /** Distinct SRG ids that only 1.19.2 has, referenced by the classes, before a jar counts as compiled against 1.19.2. */
    static final int SRG_EVIDENCE = 2;

    /**
     * SRG ids (the names Forge jars are compiled to) that 1.19.2's table has and 1.20.1's does not: a jar built against 1.20.1 cannot reference them.
     * Returns report text when at least {@link #SRG_EVIDENCE} distinct ones occur in the class files, else null (also when the tables are not built in).
     */
    static String srgEvidence(ZipFile zip) throws IOException {
        java.util.Set<String> only = org.kylepitcock.legacyconnector.loader.mapping.SrgMojangTable.onlyIn(FOLDER);
        if (only.isEmpty()) return null;
        java.util.Set<String> found = new java.util.TreeSet<>();
        java.util.regex.Pattern id = java.util.regex.Pattern.compile("(?<![A-Za-z0-9_$])[mf]_\\d+_(?![A-Za-z0-9_$])");
        for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
            ZipEntry e = en.nextElement();
            if (e.isDirectory() || !e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
            String bytes;
            try (InputStream in = zip.getInputStream(e)) {
                bytes = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
            }
            for (var m = id.matcher(bytes); m.find(); ) {
                if (only.contains(m.group())) found.add(m.group());
            }
            if (found.size() >= SRG_EVIDENCE) return "classes use SRG ids only 1.19.2 has (" + String.join(", ", found) + ")";
        }
        return null;
    }

    private static boolean inFolder(Path path) {
        return path != null && path.getParent() != null && path.getParent().getFileName() != null && path.getParent().getFileName().toString().equals(FOLDER);
    }

    /** A second sign for the report (never required): the data pack format of 1.19.x or classes that use API 1.19.3 removed. */
    private static String corroboration(ZipFile zip) throws IOException {
        ZipEntry pack = zip.getEntry("pack.mcmeta");
        if (pack != null) {
            try (InputStream in = zip.getInputStream(pack)) {
                var f = java.util.regex.Pattern.compile("\"pack_format\"\\s*:\\s*(\\d+)").matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                if (f.find() && (f.group(1).equals("9") || f.group(1).equals("10"))) return "; pack.mcmeta pack_format " + f.group(1);
            }
        }
        String classes = classEvidence(zip);
        return classes == null ? "" : "; " + classes;
    }

    /**
     * Class names that exist in 1.19.2 and not in 1.19.3 and later (the registry statics' holder {@code Registry} as a class with fields was split into
     * {@code BuiltInRegistries}/{@code Registries}; {@code com.mojang.math} vectors became JOML; {@code BuiltinRegistries}; chat preview): referenced in a
     * class file's constant pool. Returns the first one found as report text, or null.
     */
    static String classEvidence(ZipFile zip) throws IOException {
        for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
            ZipEntry e = en.nextElement();
            if (e.isDirectory() || !e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
            String bytes;
            try (InputStream in = zip.getInputStream(e)) {
                bytes = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
            }
            for (String marker : REMOVED_IN_1193) {
                if (bytes.contains(marker)) return "classes use " + marker.replace('/', '.') + " (removed in 1.19.3)";
            }
        }
        return null;
    }

    /**
     * Constant pool markers of 1.19.2-only API: full internal names of classes 1.19.3 removed (a mod cannot have a class of that name). The registry
     * statics themselves ({@code Registry.ITEM}) are no marker: {@code net/minecraft/core/Registry} still exists, as an interface.
     */
    private static final String[] REMOVED_IN_1193 = {
            "com/mojang/math/Vector3f", "com/mojang/math/Quaternion", "com/mojang/math/Matrix4f", "com/mojang/math/Matrix3f",
            "net/minecraft/data/BuiltinRegistries", "net/minecraft/network/chat/ChatSender", "net/minecraft/network/chat/ChatPreviewThrottler"};
}
