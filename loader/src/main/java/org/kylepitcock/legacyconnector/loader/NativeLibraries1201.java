package org.kylepitcock.legacyconnector.loader;

import org.kylepitcock.legacyconnector.loader.transform.ForwardStage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Libraries of Forge 1.20.1 mods that also exist as native NeoForge 1.21.1 mods under the same mod id (Architectury, Curios, GeckoLib, Patchouli,
 * Cloth Config, ...; table {@code forward/1.20.1/libraries.tsv}). With the 1.21.1 build in the mods folder the mod's 1.20.1 copy of the library is not
 * translated or loaded (two mods with one id cannot load; the translated mods link against the installed build, with the API changes handled by the
 * {@code lib-*.tsv} tables). Without it the 1.20.1 jar is translated as a fallback when the pack has it; when the pack has neither, the log says which
 * build to install.
 */
public final class NativeLibraries1201 {
    /** A library with a native 1.21.1 build. */
    public record Library(String modId, String name, String url, boolean preferSideBySide, boolean nativeOnly, String state) {
        public Library(String modId, String name, String url, boolean preferSideBySide, boolean nativeOnly) {
            this(modId, name, url, preferSideBySide, nativeOnly, "");
        }

        public Library(String modId, String name, String url, boolean preferSideBySide) {
            this(modId, name, url, preferSideBySide, false, "");
        }
    }

    private static volatile Map<String, Library> table;
    /** Library jars the planner loads next to the native build instead of skipping them. */
    private static volatile Set<LegacyJar> isolated = Set.of();

    static void setIsolated(Set<LegacyJar> jars) {
        isolated = jars;
    }

    private NativeLibraries1201() {}

    public static Map<String, Library> table() {
        Map<String, Library> t = table;
        if (t == null) {
            Map<String, Library> m = new LinkedHashMap<>();
            try (InputStream in = ForwardStage.D_1201.open("libraries.tsv")) {
                if (in != null) {
                    for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                        if (l.isBlank() || l.startsWith("#")) continue;
                        String[] a = l.strip().split("\t");
                        if (a.length >= 3) {
                            Set<String> flags = flags(a.length >= 4 ? a[3] : "");
                            m.put(a[0], new Library(a[0], a[1], a[2], flags.contains("sidebyside"), flags.contains("nativeonly"),
                                    flags.contains("codeonly") ? "codeonly" : flags.contains("stateful") ? "stateful" : ""));
                        }
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("Corrupt libraries.tsv", e);
            }
            table = t = Map.copyOf(m);
        }
        return t;
    }

    /** The flags of the 4th column of libraries.tsv: comma or space separated, lower case ({@code sideBySide}, {@code nativeOnly}, {@code codeOnly} / {@code stateful}: override of {@link LibraryState1201}). */
    static Set<String> flags(String column) {
        Set<String> out = new java.util.HashSet<>();
        for (String f : column.split("[,\\s]+")) if (!f.isBlank()) out.add(f.toLowerCase(Locale.ROOT));
        return out;
    }

    /**
     * Why the 1.20.1 copy of a library is NOT translated although no 1.21.1 build is installed: the library is marked {@code nativeOnly} in the table
     * (its translated copy cannot start, e.g. a mixin plugin that loads game classes before Mixin is ready), so only the native build works. The
     * mods that need it then fail as "missing mod" and the report names the build to install. Null for every other jar.
     */
    public static String refusedFallback(LegacyJar jar, Set<String> modernIds) {
        if (jar.version != LegacyVersion.V1_20_1 || jar.mods.isEmpty() || isolated.contains(jar)) return null;
        Library first = null;
        for (LegacyModDecl m : jar.mods) {
            Library lib = table().get(m.legacyId.toLowerCase(Locale.ROOT));
            if (lib == null || !lib.nativeOnly() || modernIds.contains(m.legacyId.toLowerCase(Locale.ROOT))) return null;
            if (first == null) first = lib;
        }
        return "not loaded: " + first.name() + " only works as its NeoForge 1.21.1 build, which is not installed; install " + first.url()
                + " (mods that need it will report it as missing)";
    }

    /** A 1.20.1 jar whose mandatory dependency is a native-only library whose 1.21.1 build is missing. */
    public record RefusedDep(String ownerName, String depId, String reason, String installHint) {}

    /**
     * The 1.20.1 jars that cannot load because a MANDATORY dependency is a {@code nativeOnly} library without its 1.21.1 build: skipped with the reason
     * and reported on NeoForge's missing-dependency screen.
     */
    public static Map<LegacyJar, String> dependentsOfRefused(List<LegacyJar> jars, Set<String> modernIds) {
        Map<LegacyJar, String> out = new java.util.IdentityHashMap<>();
        dependentsOfRefusedDetails(jars, modernIds).forEach((j, r) -> out.put(j, r.reason()));
        return out;
    }

    public static Map<LegacyJar, RefusedDep> dependentsOfRefusedDetails(List<LegacyJar> jars, Set<String> modernIds) {
        Map<String, Library> refused = new java.util.HashMap<>();
        for (LegacyJar j : jars) if (refusedFallback(j, modernIds) != null) {
            for (LegacyModDecl m : j.mods) refused.put(m.legacyId.toLowerCase(Locale.ROOT), table().get(m.legacyId.toLowerCase(Locale.ROOT)));
        }
        Map<LegacyJar, RefusedDep> out = new java.util.IdentityHashMap<>();
        if (refused.isEmpty()) return out;
        for (LegacyJar j : jars) {
            if (j.version != LegacyVersion.V1_20_1 || j.mods.isEmpty() || refusedFallback(j, modernIds) != null) continue;
            LegacyModDecl first = j.mods.get(0);
            String owner = first.name != null && !first.name.isBlank() ? first.name : first.legacyId;
            for (Map.Entry<String, Boolean> d : dependencies(j).entrySet()) {
                Library lib = refused.get(d.getKey());
                if (lib != null && d.getValue()) {
                    String hint = "Install the NeoForge 1.21.1 build of " + lib.name() + " (" + lib.url() + ")";
                    String reason = "not loaded: needs " + lib.name() + ", which only works as its NeoForge 1.21.1 build; install " + lib.url();
                    out.put(j, new RefusedDep(owner, d.getKey(), reason, hint));
                    break;
                }
            }
        }
        return out;
    }

    /**
     * Report notes per jar about the libraries it depends on, in plain words: bridged to the installed native build, running as the translated 1.20.1
     * copy (and where the native build is), not loaded for lack of the native build, or missing altogether. Only 1.20.1 jars with mods.
     */
    public static Map<LegacyJar, String> dependencyNotes(List<LegacyJar> jars, Set<String> modernIds) {
        Set<String> legacyIds = new java.util.HashSet<>();
        Set<String> refused = new java.util.HashSet<>();
        for (LegacyJar j : jars) if (j.version == LegacyVersion.V1_20_1) {
            boolean no = refusedFallback(j, modernIds) != null;
            for (LegacyModDecl m : j.mods) {
                String id = m.legacyId.toLowerCase(Locale.ROOT);
                if (no) refused.add(id); else legacyIds.add(id);
            }
            for (NestedLibrary n : nestedLibraries(j, modernIds)) legacyIds.addAll(n.modIds());
        }
        Map<LegacyJar, String> out = new java.util.IdentityHashMap<>();
        for (LegacyJar j : jars) {
            if (j.version != LegacyVersion.V1_20_1 || j.mods.isEmpty()) continue;
            StringBuilder sb = new StringBuilder();
            Set<String> own = new java.util.HashSet<>();
            for (LegacyModDecl m : j.mods) own.add(m.legacyId.toLowerCase(Locale.ROOT));
            for (Map.Entry<String, Boolean> d : dependencies(j).entrySet()) {
                String id = d.getKey();
                if (own.contains(id)) continue;
                Library lib = table().get(id);
                boolean required = d.getValue();
                if (modernIds.contains(id)) {
                    if (lib != null) sb.append("  note: library ").append(lib.name()).append(" is the installed NeoForge 1.21.1 build; this mod's calls into it are bridged to it\n");
                } else if (refused.contains(id)) {
                    sb.append("  note: ").append(required ? "NEEDS " : "optional ").append(lib == null ? id : lib.name()).append(", whose 1.20.1 copy cannot run translated: install the NeoForge 1.21.1 build")
                            .append(lib == null ? "" : " (" + lib.url() + ")").append('\n');
                } else if (legacyIds.contains(id)) {
                    if (lib != null) sb.append("  note: library ").append(lib.name()).append(" runs as its translated 1.20.1 copy; the NeoForge 1.21.1 build (").append(lib.url()).append(") is preferred when installed\n");
                } else if (required) {
                    sb.append("  note: MISSING dependency ").append(lib == null ? id : lib.name()).append(": install ").append(lib == null ? "the NeoForge 1.21.1 build (or the 1.20.1 jar) of mod id '" + id + "'" : "the NeoForge 1.21.1 build (" + lib.url() + ")").append('\n');
                }
            }
            if (sb.length() > 0) out.put(j, sb.toString());
        }
        return out;
    }

    /** Dependency mod id (lower case, without forge/minecraft/neoforge) to mandatory?, from the jar's mods.toml. */
    static Map<String, Boolean> dependencies(LegacyJar jar) {
        Map<String, Boolean> out = new java.util.LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
            ZipEntry e = zip.getEntry("META-INF/mods.toml");
            if (e == null) return out;
            parseDependencies(new String(zip.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8), out);
        } catch (IOException | RuntimeException ignored) {
            // unreadable: the translator reports it
        }
        return out;
    }

    static void parseDependencies(String toml, Map<String, Boolean> out) {
        ModsToml.dependencies(toml).forEach((id, mandatory) -> {
            if (!id.equals("forge") && !id.equals("minecraft") && !id.equals("neoforge")) out.merge(id, mandatory, (x, y) -> x || y);
        });
    }

    /**
     * The bridge a 1.20.1 library jar is skipped for: all of its mods are libraries of the table whose 1.21.1 build the pack has installed;
     * null for any other jar. Called with the modern mod ids of the mods folder.
     */
    public static LibraryBridges.Bridge replacing(LegacyJar jar, Set<String> modernIds) {
        if (isolated.contains(jar)) return null; // loaded side by side with the native build (SideBySidePlanner)
        if (jar.version != LegacyVersion.V1_20_1 || jar.mods.isEmpty()) return null;
        if (replacedByNative.contains(jar)) {   // a content mod whose native build is installed (SideBySidePlanner.nativeWins)
            String id = jar.mods.get(0).legacyId;
            return new LibraryBridges.Bridge(id, "", id.toLowerCase(Locale.ROOT), "native1201");
        }
        for (LegacyModDecl m : jar.mods) {
            String id = m.legacyId.toLowerCase(Locale.ROOT);
            if (!table().containsKey(id) || !modernIds.contains(id)) return null;
        }
        String id = jar.mods.get(0).legacyId;
        return new LibraryBridges.Bridge(id, "", id.toLowerCase(Locale.ROOT), "native1201");
    }

    /**
     * Package roots of the libraries of the table whose 1.20.1 jar this launch translates and loads as the fallback (no native 1.21.1 build installed,
     * not side by side): their own API is what the other translated jars link against ({@code Mc1201Tables.setFallbackRoots}).
     */
    public static Set<String> fallbackRoots(List<LegacyJar> jars, Set<String> modernIds) {
        Set<String> roots = new java.util.TreeSet<>();
        for (LegacyJar jar : jars) {
            if (jar.version != LegacyVersion.V1_20_1 || jar.mods.isEmpty() || isolated.contains(jar) || replacing(jar, modernIds) != null) continue;
            // a library the mod carries inside itself (META-INF/jarjar) is translated and loaded with it: its API is what the mod links against too
            for (NestedLibrary n : nestedLibraries(jar, modernIds)) roots.addAll(n.roots());
            boolean library = true;
            for (LegacyModDecl m : jar.mods) library &= table().containsKey(m.legacyId.toLowerCase(Locale.ROOT));
            if (!library) continue;
            // the first three package segments of every class (software/bernie/geckolib/, software/bernie/example/), and of every class of a jar the
            // library carries inside itself (its META-INF/jarjar: a math or parser library it was built against). The table's rows for callers of the
            // native library's copy of such a class must not rename the fallback's own copy (its overrides of the bundled class then override nothing).
            try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
                for (var en = zip.entries(); en.hasMoreElements();) {
                    ZipEntry ze = en.nextElement();
                    String n = ze.getName();
                    if (n.startsWith("META-INF/jarjar/") && n.endsWith(".jar")) {
                        roots.addAll(classRoots(zip, ze));
                        continue;
                    }
                    if (!n.endsWith(".class") || n.startsWith("META-INF/")) continue;
                    String[] parts = n.split("/");
                    if (parts.length >= 4) roots.add(parts[0] + "/" + parts[1] + "/" + parts[2] + "/");
                }
            } catch (IOException | RuntimeException e) {
                // an unreadable jar is FML's to report
            }
        }
        return roots;
    }

    /** The first three package segments of every class of a nested plain jar; none for a nested mod (mods.toml: a library of its own, loaded by FML). */
    static Set<String> classRoots(ZipFile zip, ZipEntry nested) throws IOException {
        Set<String> roots = new java.util.TreeSet<>();
        try (java.util.zip.ZipInputStream in = new java.util.zip.ZipInputStream(zip.getInputStream(nested))) {
            for (ZipEntry n; (n = in.getNextEntry()) != null;) {
                String name = n.getName();
                if (name.equals("META-INF/mods.toml") || name.equals("META-INF/neoforge.mods.toml")) return Set.of();
                if (!name.endsWith(".class") || name.startsWith("META-INF/")) continue;
                String[] parts = name.split("/");
                if (parts.length >= 4) roots.add(parts[0] + "/" + parts[1] + "/" + parts[2] + "/");
            }
        }
        return roots;
    }

    private static volatile Set<LegacyJar> replacedByNative = Set.of();

    /** The 1.20.1 content mods left out for their installed native build ({@code SideBySidePlanner.nativeWins}). */
    static void setReplacedByNative(Set<LegacyJar> jars) {
        Set<LegacyJar> s = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        s.addAll(jars);
        replacedByNative = s;
    }

    static boolean replacedByNative(LegacyJar jar) {
        return replacedByNative.contains(jar);
    }

    /** A table library nested in a mod jar: its mod ids and the package roots of its classes. */
    record NestedLibrary(Set<String> modIds, Set<String> roots) {}

    /** The Forge mods nested under {@code META-INF/jarjar/} whose ids are all libraries of the table that have no native 1.21.1 build installed. */
    static List<NestedLibrary> nestedLibraries(LegacyJar jar, Set<String> modernIds) {
        List<NestedLibrary> out = new ArrayList<>();
        try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
            for (var en = zip.entries(); en.hasMoreElements();) {
                ZipEntry ze = en.nextElement();
                if (!ze.getName().startsWith("META-INF/jarjar/") || !ze.getName().endsWith(".jar")) continue;
                Set<String> ids = new java.util.HashSet<>();
                Set<String> roots = new java.util.TreeSet<>();
                try (java.util.zip.ZipInputStream in = new java.util.zip.ZipInputStream(zip.getInputStream(ze))) {
                    for (ZipEntry n; (n = in.getNextEntry()) != null;) {
                        String name = n.getName();
                        if (name.equals("META-INF/mods.toml")) {
                            // only the [[mods]] blocks name the jar's own mods (the dependency blocks list other ids)
                            String toml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                            for (String id : ModsToml.modIds(toml)) ids.add(id.toLowerCase(Locale.ROOT));
                        } else if (name.endsWith(".class") && !name.startsWith("META-INF/")) {
                            String[] parts = name.split("/");
                            if (parts.length >= 4) roots.add(parts[0] + "/" + parts[1] + "/" + parts[2] + "/");
                        }
                    }
                }
                if (ids.isEmpty() || !table().keySet().containsAll(ids) || ids.stream().anyMatch(modernIds::contains)) continue;
                out.add(new NestedLibrary(ids, roots));
            }
        } catch (IOException | RuntimeException ignored) {
            // unreadable: FML reports it
        }
        return out;
    }


    /**
     * Messages for 1.20.1 mods that require a library of the table which the pack has neither as a 1.21.1 build nor as a 1.20.1 jar: FML would only say
     * "missing mod architectury".
     */
    public static List<String> missing(List<LegacyJar> jars, Set<String> modernIds) {
        Set<String> legacyIds = new java.util.HashSet<>();
        for (LegacyJar j : jars) if (j.version == LegacyVersion.V1_20_1) {
            for (LegacyModDecl m : j.mods) legacyIds.add(m.legacyId.toLowerCase(Locale.ROOT));
            for (NestedLibrary n : nestedLibraries(j, modernIds)) legacyIds.addAll(n.modIds());
        }
        List<String> out = new ArrayList<>();
        Set<String> reported = new java.util.HashSet<>();
        for (LegacyJar j : jars) {
            if (j.version != LegacyVersion.V1_20_1 || j.mods.isEmpty()) continue;
            for (String dep : requiredDependencies(j)) {
                Library lib = table().get(dep);
                if (lib == null || modernIds.contains(dep) || legacyIds.contains(dep) || !reported.add(j.fileName() + ":" + dep)) continue;
                out.add(j.fileName() + " needs " + lib.name() + ", which is not in the mods folder: install the NeoForge 1.21.1 build (" + lib.url() + ")");
            }
        }
        return out;
    }

    /** The mod ids a 1.20.1 jar's mods.toml marks as mandatory dependencies. */
    static List<String> requiredDependencies(LegacyJar jar) {
        List<String> out = new ArrayList<>();
        dependencies(jar).forEach((id, mandatory) -> { if (mandatory) out.add(id); });
        return out;
    }
}
