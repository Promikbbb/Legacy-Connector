package org.kylepitcock.legacyconnector.loader.transform;

import org.kylepitcock.legacyconnector.loader.LoaderFlags;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoBeamAbilityParticles1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoBoneAnchors1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoBufferingGlowConsumer1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoColoredProjectileRenderer1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoDynamicColorParticleRenderType1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoForgeEvents1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoGeckoException1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoGeckoMixins1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoGeckoRenderLayer1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoGeckoRenderLayerModel1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoLateEffectBuffers1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoLegacyMixins1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoMixins1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoMolang1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoNoopRenderBuffer1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoResourceCompat1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoSlimeDecalMesh1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoStepHeight1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoSuperheroFlightController1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoVertexConsumer1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.AlienEvoWorldGen1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.IllageAndSpillageRagno1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumAccessoryScreen1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumAddonPackCheckbox1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumAddonPackManager1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumAdvancementWidget1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumColor1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumCommandFunction1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumCoreLightningBoltMixin1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumCoreOverlay1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumCorePlayerSkin1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumCrossbowApi1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumCrossbowItem1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumCustomProjectile1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumCustomProjectileRenderer1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumFlightHandler1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumFlightInputTrace1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumGeckoRenderLayer1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumGeckoRenderLayerModel1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumKubeJS1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumLootCompat1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumMixinCompat1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumPlayerSkinFetcher1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumPowersScreen1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumProjectileExplosion1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumRenderLayer1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumRendererRotation1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumResourceCompat1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumSelectionLists1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumSuitStand1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumTailoringScreen1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.PalladiumWidgetButtons1201;
import org.kylepitcock.legacyconnector.loader.transform.compat.StorageBox1201;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.kylepitcock.legacyconnector.loader.LegacyJar;
import org.kylepitcock.legacyconnector.loader.LegacyJarInspector;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.kylepitcock.legacyconnector.loader.Provenance;
import org.kylepitcock.legacyconnector.loader.SideBySide;
import org.kylepitcock.legacyconnector.loader.mapping.SrgMojangTable;
import org.kylepitcock.legacyconnector.loader.shim.ShimIndex;
import org.kylepitcock.legacyconnector.loader.resource.DataConverter1201;
import org.kylepitcock.legacyconnector.loader.resource.FunctionConverter1201;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forge 1.20.1 to NeoForge 1.21.1, in place. Unlike 1.7.10 and 1.12.2 nothing is relocated into a shim: the mod keeps calling the real
 * Minecraft classes. What changes:
 * <ul>
 *   <li>SRG ids ({@code m_46859_}, {@code f_46441_}) become Mojang names ({@link SrgMojangTable}), also in reflection strings;</li>
 *   <li>Forge classes become NeoForge's (tables in {@code legacyconnector/forward/1.20.1/*.tsv}, then the package moves); the few Forge API classes
 *       1.21.1 no longer has are served by a facade ({@code legacyconnector/v1_20_1/...} in the shim index) and take precedence;</li>
 *   <li>{@code mods.toml} becomes {@code neoforge.mods.toml}, the access transformer and mixin configs are made Mojang-named.</li>
 * </ul>
 * The result is a plain NeoForge mod that FML loads and constructs itself; no legacy lifecycle runs.
 */
public final class Forge1201Transformer {
    private static final Pattern SRG = Pattern.compile("^[mf]_\\d+_$");
    /** A dotted binary class name ({@code net.minecraftforge.registries.ForgeRegistries}, {@code a.b.Outer$Inner}) as reflective code passes it to Class.forName. */
    static final Pattern DOTTED_CLASS = Pattern.compile("^[a-z_][a-z0-9_]*(\\.[a-z_][a-z0-9_]*)+\\.[A-Z][A-Za-z0-9_]*(\\$[A-Za-z0-9_]+)*$");
    // KubeJS 7 moved ConsoleJS from the KubeJS 6 util package into script.
    // Palladium 4.5.x was compiled against the old owner; its ConsoleJS method
    // names and descriptors remain compatible after this owner/type relocation.
    private static final String KUBEJS6_CONSOLE = "dev/latvian/mods/kubejs/util/ConsoleJS";
    private static final String KUBEJS7_CONSOLE = "dev/latvian/mods/kubejs/script/ConsoleJS";

    /**
     * Curated aliases which must target the native NeoForge class even when a
     * same-named Forge facade exists. Other overlapping aliases retain the
     * compatibility facade by default.
     */
    private static final java.util.Set<String> NATIVE_ALIAS_OVERRIDES = java.util.Set.of(
            "net/minecraftforge/event/TickEvent$PlayerTickEvent",
            "net/minecraftforge/event/TickEvent$ServerTickEvent",
            "net/minecraftforge/event/TickEvent$RenderTickEvent",
            "net/minecraftforge/client/event/RenderGuiOverlayEvent",
            "net/minecraftforge/client/gui/overlay/VanillaGuiOverlay");

    private static final String[][] PACKAGE_MOVES = {
            {"net/minecraftforge/fml/", "net/neoforged/fml/"},
            {"net/minecraftforge/eventbus/", "net/neoforged/bus/"},
            {"net/minecraftforge/api/", "net/neoforged/api/"},
            {"net/minecraftforge/forgespi/", "net/neoforged/neoforgespi/"},
            {"net/minecraftforge/", "net/neoforged/neoforge/"},
    };

    private final ShimIndex shim;

    /**
     * True when no class on the way up from {@code owner} declares {@code getCapability(desc)} (super.getCapability then has nothing to call). An interface
     * of the layer itself on the way (the migration adds {@code LegacyLeashSource}, the shim's {@code INBTSerializable} ...) is not unknown: it declares the
     * method only when the shim index says so. Before, such an interface made the answer unknown and the super call stayed, failing with NoSuchMethodError
     * (a mod entity's super.getCapability of its own abstract parent).
     */
    static boolean noCapabilityAbove(Mc1201Hierarchy hierarchy, ShimIndex shim, String owner, String desc, java.util.Set<String> seen) {
        if (!seen.add(owner)) return true;
        // Object, and a runtime class of the layer (1.21.1-shaped, a stand-in interface the layer put on the way): no Forge capability method
        if (owner.equals("java/lang/Object")) return true;
        if (owner.startsWith("org/kylepitcock/legacyconnector/") && (shim == null || shim.get(owner) == null)) return true;
        Mc1201Hierarchy.Origin origin = hierarchy.declaredIn(owner, "getCapability", desc);
        if (origin != Mc1201Hierarchy.Origin.UNKNOWN) return origin == Mc1201Hierarchy.Origin.MINECRAFT;
        if (!hierarchy.knows(owner)) {
            if (!owner.startsWith("legacyconnector/") && !owner.startsWith("org/kylepitcock/legacyconnector/")) return false;
            org.kylepitcock.legacyconnector.loader.shim.ClassInfo info = shim == null ? null : shim.get(owner);
            if (info == null) return !owner.startsWith("legacyconnector/");   // a runtime class of the layer: 1.21.1-shaped, no Forge capability method
            if (info.methods.containsKey("getCapability" + desc)) return false;
            if (info.superName != null && !noCapabilityAbove(hierarchy, shim, info.superName, desc, seen)) return false;
            for (String i : info.interfaces) if (!noCapabilityAbove(hierarchy, shim, i, desc, seen)) return false;
            return true;
        }
        for (String s : hierarchy.supers(owner)) if (!noCapabilityAbove(hierarchy, shim, s, desc, seen)) return false;
        return true;
    }
    /** SRG to Mojang names of the jar being translated: the 1.20.1 table, under it the older table of a jar that starts earlier in the chain. */
    private Map<String, String> srg;
    private final Map<String, String> classRenames;
    /**
     * Game version the jar being translated was built for ({@link ForwardStage#chainFrom}): "1.20.1", or "1.19.2" for a jar the inspector marked
     * {@link LegacyVersion#V1_19_2} (forward stage C runs in front of stage D). Offline tools without that mark use {@code gap.source}.
     */
    private String source = ForwardStage.sourceVersion();

    private static final LegacyVersion VER = LegacyVersion.V1_20_1;

    /** The version the side-by-side plan keys this jar's units by: its source version when it is an older generation (SideBySide.unitVersion). */
    private LegacyVersion sbsVersion() {
        return SideBySide.unitVersion(VER, source);
    }
    /** Isolated library copies (side-by-side libraries): their packages are relocated, their mod ids replaced. */
    private SideBySide plan = SideBySide.current();
    /** Classes (original internal names) and lower-case mod ids of the jar being translated. */
    private Set<String> ownClasses = Set.of();
    private Set<String> ownIds = Set.of();

    public Forge1201Transformer sideBySide(SideBySide plan) {
        this.plan = plan == null ? SideBySide.NONE : plan;
        return this;
    }

    public Forge1201Transformer(ShimIndex shim) {
        this.shim = shim;
        this.srg = SrgMojangTable.loadChain(source);
        this.classRenames = loadRenames();
    }

    /** The stage chain of a jar: its {@link LegacyJar#sourceVersion} when that is a version with a forward stage of its own, else {@code gap.source}. */
    static String sourceOf(LegacyJar jar) {
        LegacyVersion v = jar.sourceVersion;
        return v != null && v.forward() == LegacyVersion.V1_20_1 && ForwardStage.chainFrom(v.id()).size() > 1 ? v.id() : ForwardStage.sourceVersion();
    }

    /** Selects the tables of the jar's chain; every entry point that reads a jar calls it first (one transformer translates jars of several versions). */
    void useSourceOf(LegacyJar jar) {
        String s = sourceOf(jar);
        if (s.equals(source)) return;
        source = s;
        srg = SrgMojangTable.loadChain(s);
    }

    /** The migration tables of the jar being translated (its whole stage chain). */
    private Mc1201Tables tables() {
        return Mc1201Tables.forSource(source);
    }

    /** The MCP to Mojang renaming of a 1.16.5 jar ({@link Mcp1165Names}) while one is translated (its chain starts with stage A1), else null. */
    private Mcp1165Names mcpNames() {
        if (!ForwardStage.chainFrom(source).contains(ForwardStage.A1_1165)) return null;
        Mcp1165Names names = Mcp1165Names.get();
        if (!names.available()) throw new IllegalStateException("This build has no 1.16.5 name tables (legacyconnector/mappings/1.16.5): Forge 1.16.5 jars cannot be translated");
        return names;
    }

    /** True while a jar that starts before 1.20.1 is translated (forward stage C runs). */
    private boolean olderSource() {
        return ForwardStage.chainFrom(source).size() > 1;
    }

    private static volatile Map<String, String> renamesCache;

    private static synchronized Map<String, String> loadRenames() {
        if (renamesCache != null) return renamesCache;
        Map<String, String> map = new HashMap<>();
        for (String f : List.of("forge-event-renames.tsv", "forge-fml-renames.tsv", "forge-curated-renames.tsv")) {
            try (InputStream in = ForwardStage.D_1201.open(f)) {
                if (in == null) continue;
                for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    if (l.startsWith("#")) continue;
                    String[] a = l.strip().split("\t");
                    if (a.length == 2) map.put(a[0], a[1]);
                }
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        return renamesCache = map;
    }

    private static final Map<String, Map<String, String>> membersCache = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * forge-members.tsv of the stages a jar of {@code source} goes through: {@code owner<TAB>name<TAB>newName} (original Forge owner; fields and methods of
     * that name, whatever the descriptor), or {@code owner<TAB>name(descriptor)<TAB>newName} for one overload only (descriptor in the jar's own names).
     * A rename of an earlier stage is followed by the later stages' rename of the new name ({@code a -> b} then {@code b -> c} is {@code a -> c}), and a later
     * stage's row reaches the jar's own class name through the earlier stages' class renames (forge-classes.tsv): a row of Forge 40's
     * {@code ScreenEvent$DrawScreenEvent} applies to Forge 37's {@code GuiScreenEvent$DrawScreenEvent}.
     */
    static Map<String, String> forgeMembers(String source) {
        return membersCache.computeIfAbsent(source, v -> {
            List<ForwardStage> chain = ForwardStage.chainFrom(v);
            // from the last stage back: "later" holds the rows that apply to the class names a stage's output uses
            Map<String, String> later = new HashMap<>();
            for (int i = chain.size() - 1; i >= 0; i--) {
                Map<String, String> classes = forgeClassesOf(chain.get(i));
                Map<String, String> here = new HashMap<>();
                for (Map.Entry<String, String> e : forgeMembersOf(chain.get(i)).entrySet()) {
                    int dot = e.getKey().indexOf('.');
                    String owner = e.getKey().substring(0, dot);
                    String member = e.getKey().substring(dot + 1);
                    String nextOwner = renamedBy(classes, owner);
                    int paren = member.indexOf('(');
                    if (paren >= 0) {
                        String desc = member.substring(paren);
                        String next = later.get(nextOwner + "." + e.getValue() + desc);
                        if (next == null) next = later.get(nextOwner + "." + e.getValue());
                        here.put(e.getKey(), next != null ? next : e.getValue());
                    } else {
                        String next = later.get(nextOwner + "." + e.getValue());
                        here.put(e.getKey(), next != null ? next : e.getValue());
                        // a later stage may narrow the chained rename to one descriptor (e.g. 1.17.1 getRenderPartialTicks -> getPartialTicks,
                        // 1.18.2 getPartialTicks()D -> getPartialTick): carry each descriptor-qualified rename back onto the earlier name
                        String prefix = nextOwner + "." + e.getValue() + "(";
                        for (Map.Entry<String, String> le : later.entrySet()) {
                            if (le.getKey().startsWith(prefix)) {
                                String desc = le.getKey().substring(prefix.length() - 1);
                                here.put(e.getKey() + desc, le.getValue());
                            }
                        }
                    }
                }
                for (Map.Entry<String, String> e : later.entrySet()) {
                    String owner = e.getKey().substring(0, e.getKey().indexOf('.'));
                    String rest = e.getKey().substring(owner.length());
                    for (String old : namesBefore(classes, owner)) here.putIfAbsent(old + rest, e.getValue());
                }
                later = here;
            }
            return Map.copyOf(later);
        });
    }

    /** A class name after one stage's forge-classes.tsv: its own row, else its outer class's row ({@code GuiScreenEvent$X} with {@code GuiScreenEvent}). */
    private static String renamedBy(Map<String, String> classes, String name) {
        String r = classes.get(name);
        if (r != null) return r;
        int dollar = name.indexOf('$');
        if (dollar > 0) {
            String outer = classes.get(name.substring(0, dollar));
            if (outer != null) return outer + name.substring(dollar);
        }
        return name;
    }

    /** The class names one stage's forge-classes.tsv turns into {@code name} (the name itself when the stage does not rename it away). */
    private static List<String> namesBefore(Map<String, String> classes, String name) {
        List<String> out = new ArrayList<>();
        if (renamedBy(classes, name).equals(name)) out.add(name);
        for (Map.Entry<String, String> e : classes.entrySet()) {
            if (e.getValue().equals(name) && !out.contains(e.getKey())) out.add(e.getKey());
            int dollar = name.indexOf('$');
            if (dollar > 0 && e.getValue().equals(name.substring(0, dollar))) {
                String nested = e.getKey() + name.substring(dollar);
                if (renamedBy(classes, nested).equals(name) && !out.contains(nested)) out.add(nested);
            }
        }
        return out;
    }

    private static Map<String, String> forgeMembersOf(ForwardStage stage) {
        Map<String, String> map = new HashMap<>();
        try (InputStream in = stage.open("forge-members.tsv")) {
            if (in != null) {
                for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    if (l.startsWith("#") || l.isBlank()) continue;
                    String[] a = l.strip().split("\t");
                    // a fourth column is the row's provenance (gen / hand, forward/1.18.2)
                    if (a.length == 3 || a.length == 4) map.put(a[0] + "." + a[1], a[2]);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return map;
    }

    /** A Forge member rename for {@code owner.name}: the one for this exact descriptor first, then the one for every descriptor. */
    private String forgeMember(String owner, String name, String descriptor) {
        Map<String, String> members = forgeMembers(source);
        String r = descriptor != null ? members.get(owner + "." + name + descriptor) : null;
        if (r == null) r = members.get(owner + "." + name);
        if (r != null) return r;
        // an older Forge's class (1.18.2 event.world.BlockEvent): the rows of the later stages name its Forge 1.20.1 class (event.level.BlockEvent)
        String renamed = olderForgeClass(owner);
        if (renamed.equals(owner)) return null;
        return forgeMember(renamed, name, descriptor);
    }

    /** {@code experimental.forge1201.softlink} (default on; the loader sets the system property from the config). */
    static boolean softLinkEnabled() {
        return !"false".equalsIgnoreCase(LoaderFlags.FORGE1201_SOFTLINK.get("true").trim());
    }

    // ---- names ----------------------------------------------------------------------------------------------------------------

    private static final Map<String, Map<String, String>> forgeClassesCache = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * forge-classes.tsv of the stages a jar of {@code source} goes through, composed ({@link ForwardStage#composeRenames}): an older Forge's class names
     * to the Forge 1.20.1 names (1.18.2: {@code event.world.BlockEvent} to {@code event.level.BlockEvent}), which the 1.20.1 rules then map as usual.
     * Columns: old TAB new [TAB provenance]. Empty for 1.20.1 jars.
     */
    static Map<String, String> forgeClasses(String source) {
        return forgeClassesCache.computeIfAbsent(source, v -> {
            List<Map<String, String>> perStage = new ArrayList<>();
            for (ForwardStage stage : ForwardStage.chainFrom(v)) perStage.add(forgeClassesOf(stage));
            return Map.copyOf(ForwardStage.composeRenames(perStage));
        });
    }

    /** One stage's forge-classes.tsv: old TAB new [TAB provenance]. */
    private static Map<String, String> forgeClassesOf(ForwardStage stage) {
        Map<String, String> map = new HashMap<>();
        try (InputStream in = stage.open("forge-classes.tsv")) {
            if (in != null) {
                for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    if (l.startsWith("#") || l.isBlank()) continue;
                    String[] a = l.strip().split("\t");
                    if (a.length < 2) throw new IllegalStateException("Corrupt row in " + stage.resource("forge-classes.tsv") + ": " + l);
                    map.put(a[0], a[1]);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return map;
    }

    /** An older Forge class name of the jar being translated as Forge 1.20.1 names it (forge-classes.tsv of its chain), else the name itself. */
    String olderForgeClass(String name) {
        Map<String, String> older = forgeClasses(source);
        if (older.isEmpty()) return name;
        String r = older.get(name);
        if (r != null) return r;
        int dollar = name.indexOf('$');
        if (dollar > 0) {
            String outer = older.get(name.substring(0, dollar));
            if (outer != null) return outer + name.substring(dollar);
        }
        return name;
    }

    /** Maps one class name; names outside Forge are returned unchanged (Minecraft's own class names are the same in both runtimes). */
    String mapClass(String name) {
        name = olderForgeClass(name);
        // Also remap inner classes such as ConsoleJS$VarFunc, without moving
        // the rest of KubeJS's util package.
        if (name.equals(KUBEJS6_CONSOLE) || name.startsWith(KUBEJS6_CONSOLE + "$")) {
            return KUBEJS7_CONSOLE + name.substring(KUBEJS6_CONSOLE.length());
        }
        // curated renames outside Forge's packages (Kotlin for Forge 5 moved its loading context into a neoforge package)
        if (!name.startsWith("net/minecraftforge/")) return classRenames.getOrDefault(name, name);
        int dollar = name.indexOf('$');
        String outerName = dollar > 0 ? name.substring(0, dollar) : name;
        boolean nativeAliasMustWin = NATIVE_ALIAS_OVERRIDES.contains(name)
                || NATIVE_ALIAS_OVERRIDES.contains(outerName);
        String facade = LegacyVersion.V1_20_1.shimPrefix() + name;
        // Preserve compatibility facades except for APIs whose new NeoForge class
        // is required by a dedicated migration adapter. RegisterGuiOverlaysEvent
        // deliberately remains shim-backed for PalladiumCore.
        if (!nativeAliasMustWin && shim.contains(facade)) return facade;
        String direct = classRenames.get(name);
        if (direct != null) return direct;
        if (dollar > 0) {
            // Curated aliases on outer event classes also apply to their nested classes.
            String directOuter = classRenames.get(outerName);
            if (directOuter != null) return directOuter + name.substring(dollar);
        }
        if (shim.contains(facade)) return facade;
        if (dollar > 0) {
            String outer = mapClass(name.substring(0, dollar));
            if (!outer.equals(name.substring(0, dollar))) return outer + name.substring(dollar);
        }
        for (String[] move : PACKAGE_MOVES) if (name.startsWith(move[0])) return move[1] + name.substring(move[0].length());
        return name;
    }

    /** A Forge class named in a JavaScript coremod: its NeoForge 1.21.1 class (the coremod patches the real class, never a shim facade). */
    String mapScriptClass(String name) {
        name = olderForgeClass(name);
        if (!name.startsWith("net/minecraftforge/")) return name;
        String direct = classRenames.get(name);
        if (direct != null) return direct;
        int dollar = name.indexOf('$');
        if (dollar > 0) {
            String outer = classRenames.get(name.substring(0, dollar));
            if (outer != null) return outer + name.substring(dollar);
        }
        for (String[] move : PACKAGE_MOVES) if (name.startsWith(move[0])) return move[1] + name.substring(move[0].length());
        return name;
    }

    /** A class of an isolated library that this jar does not define: the library tables of the native build do not apply to it. */
    private boolean isForeignIsolated(String owner) {
        return owner != null && !plan.isEmpty() && !ownClasses.contains(owner) && plan.mapClass(sbsVersion(), owner) != null;
    }

    private String srgOnly(String name) {
        if (name.length() > 3 && name.charAt(1) == '_') {
            String m = srg.get(name);
            if (m != null) return m;
        }
        return name;
    }

    /**
     * A table rename that would fold two classes of the jar being translated into one name: the 1.20.1 build of a library that the table maps to its
     * 1.21.1 shape (GeckoLib 4.8's {@code CoreGeoModel}, an interface the model class implements, is {@code GeoModel} in 4.9) translated as the fallback
     * when the pack has no 1.21.1 build. Renaming there made {@code GeoModel} implement itself, which the JVM rejects with a ClassCircularityError when
     * the class is defined. The jar keeps both names (its own classes agree with each other); the OTHER jars' references still follow the table.
     */
    static boolean mergesOwnClasses(Set<String> own, String from, String to) {
        return own.contains(from) && own.contains(to);
    }

    /** Classes of native libraries this jar names under a package the native build moved them out of, relinked by name (old name to new). */
    private final Map<String, String> movedNative = new java.util.TreeMap<>();

    /**
     * A class a 1.20.1 mod names in a native library's packages that the installed native build no longer has there, but declares once under another
     * package of the same library ({@link NativeClasses1201#moved}): the reference follows the class. Its members are then judged like any other by the
     * soft link. A class of the jar itself or of another translated jar is never relinked.
     */
    private String relinkMoved(Set<String> own, String name) {
        if (name == null || name.startsWith("java/") || name.startsWith("[") || own.contains(name) || name.startsWith("legacyconnector_relocated/")) return null;
        if (currentPeers != null && currentPeers.containsKey(name)) return null;
        String moved = NativeClasses1201.moved(name);
        if (moved == null) return null;
        // the old use says whether the jar expects a class or an interface; a native class of the other kind (Refined Storage 2's NetworkNode is an
        // interface, 1.20.1 add-ons extend the class) is not the same type: the references stay and get soft-link stand-ins
        Boolean iface = usedAsInterface.get(name);
        NativeClasses1201.Info info = iface == null ? null : NativeClasses1201.info(moved);
        if (info != null && info.isInterface() != iface) {
            kindChanged.add(name);
            return null;
        }
        movedNative.put(name, moved);
        return moved;
    }

    /** How the jar uses classes it does not declare: TRUE as an interface (implements, invokeinterface), FALSE as a class (extends, new, invokevirtual). */
    private final Map<String, Boolean> usedAsInterface = new HashMap<>();
    /** Classes a native library declares under another package, but as the other kind (class vs interface): not relinked. */
    private final Set<String> kindChanged = new java.util.TreeSet<>();

    static void collectUses(byte[] classBytes, Map<String, Boolean> out) {
        new ClassReader(classBytes).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                if (superName != null) out.putIfAbsent(superName, Boolean.FALSE);
                if (interfaces != null) for (String i : interfaces) out.putIfAbsent(i, Boolean.TRUE);
            }

            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                return new org.objectweb.asm.MethodVisitor(org.objectweb.asm.Opcodes.ASM9) {
                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        if (opcode == org.objectweb.asm.Opcodes.NEW) out.putIfAbsent(type, Boolean.FALSE);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                        if (opcode == org.objectweb.asm.Opcodes.INVOKEINTERFACE) out.putIfAbsent(owner, Boolean.TRUE);
                        else if (opcode == org.objectweb.asm.Opcodes.INVOKEVIRTUAL) out.putIfAbsent(owner, Boolean.FALSE);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    /** A class name in the packages of an installed native library (not Minecraft, NeoForge or the JDK). */
    private static boolean nativeLibraryName(String name) {
        if (name.isEmpty() || name.startsWith("net/minecraft/") || name.startsWith("net/neoforged/") || name.startsWith("com/mojang/") || name.startsWith("java/")) return false;
        return NativeClasses1201.presence(name) != null;
    }

    private final class Mapper extends Remapper {
        private final Set<String> own;

        Mapper() {
            this(ownClasses);
        }

        Mapper(Set<String> own) {
            this.own = own;
        }
        private int authlibPropertyMethodReferences;

        @Override
        public String map(String internalName) {
            String moved = plan.isEmpty() ? null : plan.mapClass(sbsVersion(), internalName);
            if (moved != null) return moved;
            String r = mapClass(internalName);
            // mc-classes.tsv is keyed by the name after the Forge renames (a NeoForge class that has no counterpart in 1.21.1 maps on to a stand-in)
            String mc = tables().classes.get(r);
            String out = mc != null && !mergesOwnClasses(own, r, mc) ? mc : r;
            String relinked = relinkMoved(own, out);
            return relinked != null ? relinked : out;
        }

        @Override
        public String mapMethodName(String owner, String name, String descriptor) {
            // Authlib 1.21.1 changed Property from a JavaBean class to a record.
            // Apply this before the isolated-library fast path so old 1.20.1
            // calls and method handles always target the runtime record accessors.
            String authlibName = AuthlibProperty1201.mapMethodName(owner, name, descriptor);
            if (!authlibName.equals(name)) {
                authlibPropertyMethodReferences++;
                return authlibName;
            }
            if (isForeignIsolated(owner)) return srgOnly(name);
            if (owner != null) {
                String forge = forgeMember(owner, name, descriptor);
                if (forge != null) return forge;
            }
            if (name.length() > 3 && name.charAt(1) == '_') {
                String m = srg.get(name);
                if (m != null) name = m;
            }
            return tables().renamedMember(owner, name, descriptor);
        }

        @Override
        public String mapFieldName(String owner, String name, String descriptor) {
            if (isForeignIsolated(owner)) return srgOnly(name);
            String forge = forgeMember(owner, name, null);
            if (forge != null) return forge;
            if (name.length() > 3 && name.charAt(1) == '_') {
                String m = srg.get(name);
                if (m != null) name = m;
            }
            return tables().renamedMember(owner, name, ":" + descriptor);
        }

        @Override
        public String mapInvokeDynamicMethodName(String name, String descriptor) {
            // ASM also uses this callback for constant-dynamic names, with a field descriptor.
            if (descriptor.charAt(0) != '(') return name;
            // a lambda for a functional interface whose method was renamed (FriendlyByteBuf.Writer.accept is StreamEncoder.encode): the factory returns the interface
            String iface = Type.getReturnType(descriptor).getInternalName();
            String renamed = tables().renamedMember(iface, name, "*");
            if (!renamed.equals(name)) return renamed;
            return mapMethodName(null, name, descriptor);
        }
    }

    // ---- the jar --------------------------------------------------------------------------------------------------------------

    /**
     * Structure of a jar's classes for the translation of the OTHER jars of the set ({@link Mc1201Hierarchy#peers}): class names after the Forge renames,
     * supertypes, and the declared methods whose name a migration table mentions (the old-signature overrides a subclass in another jar may call or override).
     * Keep declarations of the entity data field too, to distinguish inherited access from a hiding field. Method bodies are skipped.
     * The jars nested in it are part of it here as in its own translation ({@link #nestedPeers}): another jar's class may extend a class of a nested jar
     * (Thermal Locomotion's minecart extends Thermal Core's, which Thermal Foundation carries), and without it that hierarchy ended in "unknown", so the
     * other jar's {@code super.defineSynchedData()} kept its 1.20.1 form, which no class has.
     */
    public List<org.kylepitcock.legacyconnector.loader.shim.ClassInfo> scan(LegacyJar jar) throws IOException {
        useSourceOf(jar);
        Set<String> watched = tables().watchedMethodNames();
        List<org.kylepitcock.legacyconnector.loader.shim.ClassInfo> out = new ArrayList<>();
        Map<String, byte[]> nestedJars = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
            Set<String> names = new HashSet<>();
            for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (n.endsWith(".class") && !n.startsWith("META-INF/")) names.add(n.substring(0, n.length() - 6));
            }
            Mapper mapper = new Mapper(names);
            Mcp1165Names mcp = mcpNames();
            for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                String name = e.getName();
                if (!e.isDirectory() && nestedJarPath(name)) {
                    try (InputStream in = zip.getInputStream(e)) {
                        nestedJars.put(name, in.readAllBytes());
                    }
                    continue;
                }
                if (e.isDirectory() || !name.endsWith(".class") || name.startsWith("META-INF/")) continue;
                try (InputStream in = zip.getInputStream(e)) {
                    byte[] data = in.readAllBytes();
                    out.add(peerInfo(mcp != null ? mcp.renameClass(data) : data, mapper, watched));
                } catch (RuntimeException ex) {
                    // reported when the jar itself is translated
                }
            }
        }
        if (!nestedJars.isEmpty()) {
            Set<String> own = new HashSet<>();
            for (var info : out) own.add(info.name);
            for (var info : nestedPeers(nestedJars).values()) if (own.add(info.name)) out.add(info);
        }
        return out;
    }

    /** A jar nested in a mod jar, as FML's jar-in-jar and {@link #nestedClassBytes} read it. */
    private static boolean nestedJarPath(String path) {
        return path.endsWith(".jar") && (path.startsWith("META-INF/jars/") || path.startsWith("META-INF/jarjar/"));
    }

    /** What {@link #scan} keeps of one class: its supertypes and the methods the migration tables name. */
    private static org.kylepitcock.legacyconnector.loader.shim.ClassInfo peerInfo(byte[] data, Mapper mapper, Set<String> watched) {
        ClassNode node = new ClassNode();
        new ClassReader(data).accept(new ClassRemapper(node, mapper), ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        var info = new org.kylepitcock.legacyconnector.loader.shim.ClassInfo(node.name, node.superName, List.copyOf(node.interfaces), node.access);
        for (MethodNode m : node.methods) if (watched.contains(m.name) || m.name.equals("getCapability")) info.methods.put(m.name + m.desc, m.access);
        for (var f : node.fields) if (f.name.equals("entityData")) info.fields.put(f.name + ":" + f.desc, f.access);
        return info;
    }

    /**
     * The classes of the jars nested in the jar being translated ({@code META-INF/jars/}, {@code META-INF/jarjar/}), as {@link #scan} sees a peer jar. A mod
     * class often extends a class of its own nested library (a {@code MobEffect} subclass of the library): without these the hierarchy ends in "unknown" there
     * and calls through the library class never reach the rules of Minecraft's classes. A nested jar is translated on its own, like a peer jar.
     * A nested library whose native 1.21.1 build is installed is left out: FML loads the native build instead of the nested copy, so the mod's calls into it
     * reach the native API, and the library's call rules ({@code lib-calls.tsv}) must apply to them (as peers, its classes would count as the mod's own).
     */
    Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> nestedPeers(Map<String, byte[]> other) {
        Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> out = new java.util.HashMap<>();
        Set<String> watched = null;
        for (Map<String, byte[]> classes : nestedClassBytes(other)) {
            if (replacedByNative(classes.keySet())) continue;
            if (watched == null) watched = Mc1201Tables.get().watchedMethodNames();
            Mapper mapper = new Mapper(classes.keySet());
            for (byte[] data : classes.values()) {
                try {
                    var info = peerInfo(data, mapper, watched);
                    out.putIfAbsent(info.name, info);
                } catch (RuntimeException ex) {
                    // reported when the nested jar is translated
                }
            }
        }
        return out;
    }

    /**
     * Whether a nested jar is a library whose native build is installed: most of a fixed sample of its classes (the first ones by name) exist in the native
     * jars. A sample keeps the answers the translation cache records ({@code NativeClasses1201.presence}) few and the same on every run.
     */
    static boolean replacedByNative(java.util.Collection<String> classNames) {
        List<String> sample = classNames.stream().sorted().limit(8).toList();
        if (sample.isEmpty()) return false;
        long present = sample.stream().filter(n -> Boolean.TRUE.equals(NativeClasses1201.presence(n))).count();
        return present * 2 > sample.size();
    }

    /** The class files of each jar nested in the jar ({@code META-INF/jars/}, {@code META-INF/jarjar/}), internal name to bytes; unreadable jars are left out. */
    private static List<Map<String, byte[]>> nestedClassBytes(Map<String, byte[]> other) {
        List<Map<String, byte[]>> out = new ArrayList<>();
        for (var e : other.entrySet()) {
            String path = e.getKey();
            if (!path.endsWith(".jar") || !(path.startsWith("META-INF/jars/") || path.startsWith("META-INF/jarjar/"))) continue;
            Map<String, byte[]> classes = new LinkedHashMap<>();
            try (java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new ByteArrayInputStream(e.getValue()))) {
                for (ZipEntry z; (z = zin.getNextEntry()) != null; ) {
                    String n = z.getName();
                    if (!z.isDirectory() && n.endsWith(".class") && !n.startsWith("META-INF/")) classes.put(n.substring(0, n.length() - 6), zin.readAllBytes());
                }
            } catch (IOException | RuntimeException ex) {
                continue; // an unreadable nested jar is reported when it is translated
            }
            if (!classes.isEmpty()) out.add(classes);
        }
        return out;
    }

    /**
     * The static mixin invokers of the nested jars that their own translation stands in (Mixin1201.standInRemovedStaticMember): such an interface leaves
     * its config, and a class of a mixin package that no config lists cannot be loaded, so the jar's own calls of them must go to the helper as well
     * (a mod calling its nested library's {@code PotionBrewing} invoker). Added to {@code st.standIns}, which {@code redirectStandIns} applies.
     */
    void nestedStandIns(Map<String, byte[]> other, Mixin1201.Stats st) {
        Mc1201Tables tables = null;
        for (Map<String, byte[]> classes : nestedClassBytes(other)) {
            Mapper mapper = new Mapper(classes.keySet());
            for (byte[] data : classes.values()) {
                try {
                    ClassReader reader = new ClassReader(data);
                    if ((reader.getAccess() & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0) continue;
                    ClassNode node = new ClassNode();
                    reader.accept(new ClassRemapper(node, mapper), ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    if (!Mixin1201.isMixin(node)) continue;
                    // the chain of the jar being translated (stage C rows too for a 1.19.2 jar): its nested jars are translated from the same source
                    if (tables == null) tables = tables();
                    Mixin1201.Stats scratch = new Mixin1201.Stats();
                    Mixin1201.foreignStandIns(node, tables, scratch);
                    st.standIns.putAll(scratch.standIns);
                    st.ctorStandIns.putAll(scratch.ctorStandIns);
                } catch (RuntimeException ex) {
                    // reported when the nested jar is translated
                }
            }
        }
    }

    /** The peers of the set with the classes of the jar's nested jars in front (those are not asked of the set: the jar's own cache key covers them). */
    private static final class LayeredPeers extends java.util.AbstractMap<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> {
        private final Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> nested;
        private final Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> set;

        LayeredPeers(Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> nested, Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> set) {
            this.nested = nested;
            this.set = set == null ? Map.of() : set;
        }

        @Override
        public org.kylepitcock.legacyconnector.loader.shim.ClassInfo get(Object key) {
            var n = nested.get(key);
            return n != null ? n : set.get(key);
        }

        @Override
        public boolean containsKey(Object key) {
            return nested.containsKey(key) || set.containsKey(key);
        }

        @Override
        public org.kylepitcock.legacyconnector.loader.shim.ClassInfo getOrDefault(Object key, org.kylepitcock.legacyconnector.loader.shim.ClassInfo fallback) {
            var v = get(key);
            return v != null ? v : fallback;
        }

        @Override
        public Set<String> keySet() {
            return new java.util.AbstractSet<>() {
                @Override
                public boolean contains(Object o) {
                    return containsKey(o);
                }

                @Override
                public java.util.Iterator<String> iterator() {
                    return entrySet().stream().map(Map.Entry::getKey).iterator();
                }

                @Override
                public int size() {
                    return entrySet().size();
                }
            };
        }

        @Override
        public Set<Map.Entry<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo>> entrySet() {
            Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> all = new java.util.HashMap<>(set);
            all.putAll(nested);
            return all.entrySet();
        }
    }

    /** The names {@link #scan} gives the jar's classes (the Forge renames of their own names), from the file list alone. */
    public Set<String> peerNames(LegacyJar jar) throws IOException {
        useSourceOf(jar);
        Set<String> names = new HashSet<>();
        Map<String, byte[]> nestedJars = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
            for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                String n = e.getName();
                if (!e.isDirectory() && nestedJarPath(n)) {
                    try (InputStream in = zip.getInputStream(e)) {
                        nestedJars.put(n, in.readAllBytes());
                    }
                } else if (!e.isDirectory() && n.endsWith(".class") && !n.startsWith("META-INF/")) names.add(n.substring(0, n.length() - 6));
            }
        }
        Mapper mapper = new Mapper(names);
        Set<String> out = new HashSet<>();
        for (String n : names) out.add(mapper.map(n));
        // the nested jars' classes as scan adds them
        for (Map<String, byte[]> classes : nestedClassBytes(nestedJars)) {
            if (replacedByNative(classes.keySet())) continue;
            Mapper nestedMapper = new Mapper(classes.keySet());
            for (String n : classes.keySet()) out.add(nestedMapper.map(n));
        }
        return out;
    }

    /**
     * What the jar and each jar nested in it tell the mod set about data generation classes built at run time ({@link Datagen1201#facts},
     * {@link RuntimeProviders1201}). Reads the code of every class: computed once per jar file and kept beside the translation cache by the caller.
     */
    public List<String> runtimeProviderFacts(LegacyJar jar) throws IOException {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        Map<String, byte[]> other = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
            for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                String n = e.getName();
                if (e.isDirectory()) continue;
                boolean cls = n.endsWith(".class") && !n.startsWith("META-INF/");
                boolean nestedJar = n.endsWith(".jar") && (n.startsWith("META-INF/jars/") || n.startsWith("META-INF/jarjar/"));
                if (!cls && !nestedJar) continue;
                try (InputStream in = zip.getInputStream(e)) {
                    if (cls) classes.put(n.substring(0, n.length() - 6), in.readAllBytes());
                    else other.put(n, in.readAllBytes());
                }
            }
        }
        List<String> out = new ArrayList<>(runtimeProviderFacts(classes));
        for (Map<String, byte[]> nested : nestedClassBytes(other)) out.addAll(runtimeProviderFacts(nested));
        return out;
    }

    private List<String> runtimeProviderFacts(Map<String, byte[]> classes) {
        Mapper mapper = new Mapper(classes.keySet());
        List<ClassNode> nodes = new ArrayList<>();
        for (byte[] data : classes.values()) {
            try {
                ClassNode node = new ClassNode();
                new ClassReader(data).accept(new ClassRemapper(node, mapper), ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                nodes.add(node);
            } catch (RuntimeException ex) {
                // reported when the jar is translated
            }
        }
        return Datagen1201.facts(nodes);
    }

    public LegacyJarTransformer.Result transform(LegacyJar jar, Path output) throws IOException {
        return transform(jar, output, Map.of());
    }

    /** The peers of the jar being translated: a nested jar is translated against them as well (Thermal Core's items extend CoFH Core's). */
    private Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> currentPeers = Map.of();

    /** @param peers the classes of the other jars of the set (see {@link #scan}), by name */
    public LegacyJarTransformer.Result transform(LegacyJar jar, Path output, Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> peers) throws IOException {
        SideBySide before = plan;
        try {
            return transformJar(jar, output, peers);
        } finally {
            plan = before;
            nestedCopies.clear();
        }
    }

    private LegacyJarTransformer.Result transformJar(LegacyJar jar, Path output, Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> peers) throws IOException {
        LegacyJarTransformer.Result result = new LegacyJarTransformer.Result();
        useSourceOf(jar);
        this.currentPeers = peers;
        droppedNested.clear();
        nestedCopies.clear();
        movedNative.clear();
        Map<String, byte[]> classes = new LinkedHashMap<>();
        Map<String, byte[]> other = new LinkedHashMap<>();
        Manifest manifest = null;
        try (ZipFile zip = new ZipFile(jar.existing().toFile())) {
            for (Enumeration<? extends ZipEntry> en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                byte[] data;
                try (InputStream in = zip.getInputStream(e)) {
                    data = in.readAllBytes();
                }
                String name = e.getName();
                if (name.equals("META-INF/MANIFEST.MF")) manifest = new Manifest(new ByteArrayInputStream(data));
                else if (name.endsWith(".class") && !name.startsWith("META-INF/")) classes.put(name.substring(0, name.length() - 6), data);
                else other.put(name, data);
            }
        }
        Mcp1165Names mcp = mcpNames();
        if (mcp != null) {
            // a Forge 1.16.5 jar: MCP class names and func_/field_ ids become Mojang's 1.16.5 names first; stage A1's rows are keyed by those
            int renamed = mcp.renameJar(classes, other);
            result.notes.add("Minecraft 1.16.5: MCP and SRG names renamed to Mojang's 1.16.5 names in " + renamed + " files");
        }
        ownClasses = new HashSet<>(classes.keySet());
        usedAsInterface.clear();
        kindChanged.clear();
        for (byte[] b : classes.values()) {
            try {
                collectUses(b, usedAsInterface);
            } catch (RuntimeException ignored) {
                // an unreadable class is reported where it is read for translation
            }
        }
        ownIds = new HashSet<>();
        for (var m : jar.mods) ownIds.add(m.modernId());
        planNestedCopies(jar, other, result);
        boolean ownUnit = false;
        for (String id : ownIds) if (plan.unit(sbsVersion(), id) != null) ownUnit = true;
        Mapper mapper = new Mapper();
        Map<String, byte[]> outClasses = new LinkedHashMap<>();
        int stringsMapped = 0;
        int classStringsMapped = 0;
        int rewrites = 0;
        List<ClassNode> nodes = new ArrayList<>();
        Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> nestedClasses = nestedPeers(other);
        if (!nestedClasses.isEmpty()) {
            nestedClasses.keySet().removeAll(classes.keySet()); // a class the jar has itself (a shaded copy) is the jar's
            peers = new LayeredPeers(nestedClasses, peers);
        }
        Mc1201Hierarchy hierarchy = new Mc1201Hierarchy().peers(peers).shim(shim);
        java.util.Set<String> serializable = SerialUids.serializable(classes);
        int palladiumLegacyCheckboxClassesDropped = 0;
        for (var e : classes.entrySet()) {
            if (PalladiumAddonPackCheckbox1201.dropLegacyClass(e.getKey())) {
                palladiumLegacyCheckboxClassesDropped++;
                continue;
            }
            ClassNode node = new ClassNode();
            boolean registryEntry;
            try {
                ClassReader reader = new ClassReader(e.getValue());
                // the superclass before the rename: Forge 40's ForgeRegistryEntry becomes Object (RegistryEntry1182Pass)
                registryEntry = RegistryEntry1182Pass.ENTRY.equals(reader.getSuperName());
                reader.accept(SerialUids.head(serializable, e.getValue(), new ForeignLoaderAnnotations1201(new ClassRemapper(node, mapper))), 0);
            } catch (RuntimeException ex) {
                result.notes.add("Skipped unreadable class " + e.getKey() + ": " + ex);
                continue;
            }
            if (registryEntry && ForwardStage.chainFrom(source).contains(ForwardStage.B_1182)) rewrites += RegistryEntry1182Pass.apply(node);
            hierarchy.add(node);
            nodes.add(node);
        }
        // a class whose super class is in another jar of the set: the hierarchy (peers) says whether that one is a world generation class
        Datagen1201.Stats datagen = Datagen1201.apply(nodes, hierarchy::isExtensiblePeer, RuntimeProviders1201::keep,
                name -> hierarchy.minecraftAncestors(name).stream().anyMatch(a -> a.startsWith("net/minecraft/world/level/levelgen/")));
        if (datagen.classes + datagen.methods > 0) result.notes.add("Data generation code dropped (dead in a running game): " + datagen);
        if (!datagen.kept.isEmpty()) result.notes.add("Data generation code kept (run-time code builds it): " + datagen.kept.size() + " class(es): "
                + String.join(", ", datagen.kept.stream().limit(8).map(x -> x.replace('/', '.')).toList()) + (datagen.kept.size() > 8 ? ", ..." : ""));
        Mc1201Migration.Counts mc = new Mc1201Migration.Counts();
        Mixin1201.Stats mixinStats = new Mixin1201.Stats();
        mixinStats.refmaps = org.kylepitcock.legacyconnector.loader.transform.mixin1201.Refmaps.parse(other);
        mixinStats.refmapNames = org.kylepitcock.legacyconnector.loader.transform.mixin1201.Refmaps.parseNames(other);
        Set<String> jarClasses = new HashSet<>();
        Set<String> compoundSubclasses = new HashSet<>();
        for (ClassNode node : nodes) {
            jarClasses.add(node.name);
            if (CallRewrites1201.COMPOUND.equals(node.superName)) compoundSubclasses.add(node.name);
        }
        // event classes of the jar, and of the other jars of the set (a library's events that this jar's listeners cancel: Balm's screen events)
        final Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> setPeers = peers;
        java.util.function.Predicate<String> modEvents = n -> (jarClasses.contains(n) || setPeers != null && setPeers.containsKey(n))
                && hierarchy.isSubclassOf(n, "net/neoforged/bus/api/Event");
        Map<String, ClassNode> nodeByName = new java.util.HashMap<>();
        for (ClassNode node : nodes) nodeByName.put(node.name, node);
        // super.getCapability(...) naming a class of the jar that does not declare it (nor an ancestor of the jar): Minecraft's parent has none either
        java.util.Set<String> peerNames = peers == null ? java.util.Set.of() : peers.keySet();
        java.util.function.BiPredicate<String, String> baseIsMinecraft = (owner, desc) -> {
            if (!nodeByName.containsKey(owner) && !peerNames.contains(owner)) return false;
            // no class of this jar or of the other jars of the set declares it: Minecraft's parent has none either (an unknown class above is no answer)
            return noCapabilityAbove(hierarchy, shim, owner, desc, new java.util.HashSet<>());
        };
        Map<ClassNode, Integer> migrated = new java.util.IdentityHashMap<>();
        ClassShape1201 shape = new ClassShape1201();
        SoftLink1201 soft = softLinkEnabled() ? new SoftLink1201(nodes, hierarchy) : null;
        int palladiumKubejsChanges = 0;
        int palladiumKubejsClassesDropped = 0;
        int palladiumAddonPackChanges = 0;
        int palladiumWidgetButtonChanges = 0;
        int palladiumMixinChanges = 0;
        int palladiumCrossbowChanges = 0;
        int palladiumCrossbowApiChanges = 0;
        int palladiumLootChanges = 0;
        int palladiumAccessoryScreenChanges = 0;
        int palladiumAddonPackCheckboxChanges = 0;
        int palladiumAdvancementWidgetChanges = 0;
        int palladiumPowersScreenChanges = 0;
        int palladiumSelectionListChanges = 0;
        int palladiumSuitStandChanges = 0;
        int illageAndSpillageRagnoChanges = 0;
        int palladiumRendererRotationChanges = 0;
        int palladiumTailoringScreenChanges = 0;
        int palladiumSheepColorChanges = 0;
        int palladiumRenderLayerChanges = 0;
        int palladiumGeckoAnimationChanges = 0;
        int palladiumGeckoModelAnimationChanges = 0;
        int palladiumCommandFunctionChanges = 0;
        int palladiumPlayerSkinChanges = 0;
        int palladiumPlayerSkinFetcherChanges = 0;
        int palladiumFlightHandlerChanges = 0;
        int palladiumFlightTakeoffGraceChanges = 0;
        int palladiumFlightStateTraceChanges = 0;
        int palladiumFlightInputTraceChanges = 0;
        int palladiumCustomProjectileChanges = 0;
        int palladiumProjectileExplosionChanges = 0;
        int palladiumCustomProjectileRendererChanges = 0;
        int palladiumCoreOverlayChanges = 0;
        int palladiumCoreLightningMixinChanges = 0;
        int alienEvoForgeEventChanges = 0;
        int alienEvoMixinChanges = 0;
        int alienEvoGeckoMixinChanges = 0;
        int alienEvoGeckoRenderLayerChanges = 0;
        int alienEvoGeckoRenderLayerModelChanges = 0;
        int alienEvoGeckoExceptionChanges = 0;
        int alienEvoLegacyMixinChanges = 0;
        int alienEvoStepHeightChanges = 0;
        int alienEvoWorldGenChanges = 0;
        int alienEvoVertexConsumerChanges = 0;
        int alienEvoBufferingGlowConsumerChanges = 0;
        int alienEvoNoopRenderBufferChanges = 0;
        int alienEvoDynamicColorParticleRenderTypeChanges = 0;
        int alienEvoBoneAnchorsChanges = 0;
        int alienEvoBeamAbilityParticlesChanges = 0;
        int alienEvoColoredProjectileRendererChanges = 0;
        int alienEvoSuperheroFlightControllerChanges = 0;
        int alienEvoLateEffectBuffersChanges = 0;
        int alienEvoSlimeDecalMeshChanges = 0;
        int alienEvoMolangCompatChanges = 0;
        int alienEvoMolangMixinDropped = 0;
        for (ClassNode node : nodes) {
            if (PalladiumKubeJS1201.dropLegacyKubejsClass(node.name)) {
                palladiumKubejsClassesDropped++;
                if (PalladiumKubeJS1201.SCRIPT_FILE_INFO_MIXIN.equals(node.name)) {
                    mixinStats.dropped.add(node.name + " (KubeJS 7 moved script metadata from ScriptFileInfo to ScriptFile)");
                    mixinStats.droppedClasses.add(node.name);
                }
                continue;
            }
            stringsMapped += mapSrgStrings(node);
            classStringsMapped += mapClassNameStrings(node, mapper::map);
            int viaCalls = CallRewrites1201.apply(node, compoundSubclasses);
            int palladiumGeckoAnimationChange = PalladiumGeckoRenderLayer1201.apply(node);
            palladiumGeckoAnimationChanges += palladiumGeckoAnimationChange;
            viaCalls += palladiumGeckoAnimationChange;
            int palladiumGeckoModelAnimationChange = PalladiumGeckoRenderLayerModel1201.apply(node);
            palladiumGeckoModelAnimationChanges += palladiumGeckoModelAnimationChange;
            viaCalls += palladiumGeckoModelAnimationChange;
            int alienEvoGeckoRenderLayerChange = AlienEvoGeckoRenderLayer1201.apply(node);
            alienEvoGeckoRenderLayerChanges += alienEvoGeckoRenderLayerChange;
            viaCalls += alienEvoGeckoRenderLayerChange;
            int alienEvoGeckoRenderLayerModelChange = AlienEvoGeckoRenderLayerModel1201.apply(node);
            alienEvoGeckoRenderLayerModelChanges += alienEvoGeckoRenderLayerModelChange;
            viaCalls += alienEvoGeckoRenderLayerModelChange;
            int palladiumSuitStandChange = PalladiumSuitStand1201.apply(node);
            palladiumSuitStandChanges += palladiumSuitStandChange;
            illageAndSpillageRagnoChanges += IllageAndSpillageRagno1201.apply(node);
            int palladiumRendererRotationChange = PalladiumRendererRotation1201.apply(node);
            palladiumRendererRotationChanges += palladiumRendererRotationChange;
            int palladiumTailoringScreenChange = PalladiumTailoringScreen1201.apply(node);
            palladiumTailoringScreenChanges += palladiumTailoringScreenChange;
            int palladiumSheepColorChange = PalladiumColor1201.apply(node);
            palladiumSheepColorChanges += palladiumSheepColorChange;
            int palladiumRenderLayerChange = PalladiumRenderLayer1201.apply(node);
            palladiumRenderLayerChanges += palladiumRenderLayerChange;
            int palladiumChanges = PalladiumKubeJS1201.apply(node);
            palladiumKubejsChanges += palladiumChanges;
            int palladiumAddonPackChange = PalladiumAddonPackManager1201.apply(node);
            palladiumAddonPackChanges += palladiumAddonPackChange;
            viaCalls += ForgeApiRewrites1201.apply(node, ForgeApiRewrites1201.table(source), modEvents, baseIsMinecraft, hierarchy);
            if (modEvents.test(node.name) && ForgeApiRewrites1201.markCancelable(node)) viaCalls++;
            // a mod event whose own interface asks for Forge's isCanceled/setCanceled (NeoForge's Event has neither)
            if (modEvents.test(node.name)) viaCalls += ForgeApiRewrites1201.addEventContract(node, hierarchy);
            viaCalls += AttachGuards1201.apply(node, jarClasses);
            viaCalls += GenericEventGuards1201.apply(node);
            viaCalls += ExtensibleEnumCreate1201.apply(node);
            if (ForgeApiRewrites1201.markProviders(node)) viaCalls++;
            viaCalls += ForgeApiRewrites1201.providerCasts(node);
            viaCalls += CapabilityProviderValues1201.apply(node, jarClasses);
            viaCalls += PackPaths1201.apply(node);
            viaCalls += GuardedLookups1201.apply(node);
            if (ForgeApiRewrites1201.fixBurnTime(node)) viaCalls++;
            rewrites += viaCalls;
            // Replace the removed SkinTextureCallback API before the generic soft-link pass.
            int palladiumPlayerSkinFetcherChange = PalladiumPlayerSkinFetcher1201.apply(node);
            palladiumPlayerSkinFetcherChanges += palladiumPlayerSkinFetcherChange;
            // Adapt before Mc1201Migration redirects AddLayers.getSkin(String) to ClientCompat.getSkin.
            // The PalladiumCore adapter must see and retarget the original lookup before that generic pass.
            int palladiumPlayerSkinChange = PalladiumCorePlayerSkin1201.apply(node);
            palladiumPlayerSkinChanges += palladiumPlayerSkinChange;
            // a jar of an older version: the class-to-interface changes of its stages (Registry became an interface in 1.19.3)
            if (olderSource()) {
                viaCalls += StageInterfaces.apply(node, source);
                // an interface a stage erased to Object (Forge 1.18.2's IForgeRegistryEntry): a class cannot implement Object
                if (node.interfaces.removeIf("java/lang/Object"::equals)) viaCalls++;
                // 1.18.2: java.util.Random where 1.19 takes RandomSource (calls, fields, overrides)
                if (ForwardStage.chainFrom(source).contains(ForwardStage.B_1182)) viaCalls += Random1182Pass.apply(node, hierarchy, Mc1201Tables.forSource(source).calls.keySet());
                // 1.18.2 / 1.19.2: a biome source handing its biomes to BiomeSource's old constructor (collectPossibleBiomes since 1.19.3)
                if (ForwardStage.chainFrom(source).contains(ForwardStage.C_1192)) viaCalls += BiomeSourceSuper1192Pass.apply(node);
                // 1.18.2 / 1.19.2: a value type 1.19.4 widened to an interface (Behavior -> BehaviorControl: gates and BehaviorBuilder tasks are no Behavior)
                if (ForwardStage.chainFrom(source).contains(ForwardStage.C_1192)) viaCalls += WidenedTypes.apply(node, source, hierarchy);
                // 1.18.2: a WorldgenRandom (a Random in 1.18.2) where the mod's own code takes a Random
                if (ForwardStage.chainFrom(source).contains(ForwardStage.B_1182)) viaCalls += WorldgenRandom1182Pass.apply(node);
                // 1.18.2: ((ConfiguredStructureFeature) structure).feature, where the structure may be vanilla's (a Structure since 1.19.3)
                if (ForwardStage.chainFrom(source).contains(ForwardStage.B_1182)) viaCalls += StructureFeatureRead1182Pass.apply(node);
                // 1.18.2 / 1.19.2: NeoForge reads every declared method of a subscriber class; a private client helper must not load on a server
                if (ForwardStage.chainFrom(source).contains(ForwardStage.C_1192)) viaCalls += SubscriberClientMethods.apply(node);
                // 1.18.2: a mod's own IModelData class (ModelData is one final class since Forge 41)
                if (ForwardStage.chainFrom(source).contains(ForwardStage.B_1182)) viaCalls += ModelData1182Pass.apply(node, hierarchy);
                // 1.18.2: instanceof IForgeRegistryEntry (erased to Object) asks whether the value is a registry entry
                if (ForwardStage.chainFrom(source).contains(ForwardStage.B_1182)) viaCalls += ErasedRegistryEntry1182Pass.apply(node);
                // 1.16.5: block entities get their place in the constructor; 1.16 blocks become EntityBlocks with the 1.17 factory method
                if (ForwardStage.chainFrom(source).contains(ForwardStage.A1_1165)) viaCalls += BlockEntity1165Pass.apply(node, hierarchy);
                // 1.16.5: renderer constructors take a provider context instead of the dispatcher
                if (ForwardStage.chainFrom(source).contains(ForwardStage.A1_1165)) viaCalls += RendererContext1165Pass.apply(node, hierarchy);
                // 1.16.5: a mod's carver keeps its 1.16 hooks, on a stand-in super class; configured(config) takes 1.16's configuration
                if (ForwardStage.chainFrom(source).contains(ForwardStage.A1_1165)) viaCalls += Carver1165Pass.apply(node, hierarchy);
                // 1.16.5 / 1.17.1: @CapabilityInject fields and methods (Forge 38 removed the annotation)
                if (ForwardStage.chainFrom(source).contains(ForwardStage.A2_1171)) viaCalls += CapabilityInjectPass.apply(node);
            }
            // an abstract event class below a concrete one of the mod set: NeoForge's bus refuses it, Forge's took it
            viaCalls += AbstractEventChain1201.apply(node, hierarchy);
            Mc1201Migration.Counts changed = Mc1201Migration.apply(node, hierarchy, tables());
            mc.add(changed);
            // a class put onto the implementation of a class that became an interface (WritableRegistry -> MappedRegistry) gives up its own overrides
            if (olderSource()) viaCalls += StageInterfaces.retireOverrides(node, hierarchy);
            if (olderSource() && ForwardStage.chainFrom(source).contains(ForwardStage.B_1182)) viaCalls += StructureFeatureRead1182Pass.relaxCasts(node);
            viaCalls += shape.apply(node, hierarchy);
            // addGenericListener(filter, lambda): the lambda's event type, which Forge read with typetools (not in NeoForge 1.21.1)
            viaCalls += GenericListenerType1201.apply(node);
            int forgeBusDefaults = ForgeBusDefault1201.apply(node, hierarchy, shim);
            int containedHandlers = ContainHandlers1201.apply(node, hierarchy, shim);
            int vertexBridges = VertexConsumerBridge1201.apply(node);
            rewrites += RegistryBufBridge1201.apply(node, hierarchy);
            if (forgeBusDefaults > 0) result.notes.add(node.name.replace('/', '.') + ": " + forgeBusDefaults + " handler(s) of mod bus events on the default (FORGE) bus of @Mod.EventBusSubscriber never ran in Forge 1.20.1 and are inert here too");
            int palladiumAddonPackCheckboxChange = PalladiumAddonPackCheckbox1201.apply(node);
            palladiumAddonPackCheckboxChanges += palladiumAddonPackCheckboxChange;
            int alienEvoMixinChange = AlienEvoMixins1201.apply(node);
            alienEvoMixinChanges += alienEvoMixinChange;
            int alienEvoGeckoMixinChange = AlienEvoGeckoMixins1201.apply(node);
            alienEvoGeckoMixinChanges += alienEvoGeckoMixinChange;
            int alienEvoGeckoExceptionChange = AlienEvoGeckoException1201.apply(node);
            alienEvoGeckoExceptionChanges += alienEvoGeckoExceptionChange;
            int alienEvoLegacyMixinChange = AlienEvoLegacyMixins1201.apply(node);
            alienEvoLegacyMixinChanges += alienEvoLegacyMixinChange;
            int alienEvoWorldGenChange = AlienEvoWorldGen1201.apply(node);
            alienEvoWorldGenChanges += alienEvoWorldGenChange;
            viaCalls += alienEvoWorldGenChange;
            int alienEvoForgeEventChange = AlienEvoForgeEvents1201.apply(node);
            alienEvoForgeEventChanges += alienEvoForgeEventChange;
            int palladiumFlightHandlerChange = PalladiumFlightHandler1201.apply(node);
            palladiumFlightHandlerChanges += palladiumFlightHandlerChange;
            int palladiumFlightTakeoffGraceChange = PalladiumFlightHandler1201.applyGroundTakeoffGrace(node);
            palladiumFlightTakeoffGraceChanges += palladiumFlightTakeoffGraceChange;
            int palladiumFlightStateTraceChange = PalladiumFlightHandler1201.applyDiagnostics(node);
            palladiumFlightStateTraceChanges += palladiumFlightStateTraceChange;
            int palladiumFlightInputTraceChange = PalladiumFlightInputTrace1201.apply(node);
            palladiumFlightInputTraceChanges += palladiumFlightInputTraceChange;
            int palladiumCustomProjectileChange = PalladiumCustomProjectile1201.apply(node);
            palladiumCustomProjectileChanges += palladiumCustomProjectileChange;
            int palladiumProjectileExplosionChange = PalladiumProjectileExplosion1201.apply(node);
            palladiumProjectileExplosionChanges += palladiumProjectileExplosionChange;
            int palladiumCustomProjectileRendererChange = PalladiumCustomProjectileRenderer1201.apply(node);
            palladiumCustomProjectileRendererChanges += palladiumCustomProjectileRendererChange;
            int palladiumCoreOverlayChange = PalladiumCoreOverlay1201.apply(node);
            palladiumCoreOverlayChanges += palladiumCoreOverlayChange;
            // enum-shaped uses of VanillaGuiOverlay that no adapter turned into layer ids: back to the shim enum
            viaCalls += VanillaOverlayLeftovers1201.apply(node);
            int palladiumCoreLightningMixinChange = PalladiumCoreLightningBoltMixin1201.apply(node);
            palladiumCoreLightningMixinChanges += palladiumCoreLightningMixinChange;
            // The generic rule above should cover this call shape. Palladium 4.5.10's command abilities
            // and energy-beam hit handlers are guarded explicitly as well, so a missed site cannot leave
            // its input/action path silently calling the removed synchronous API.
            int palladiumCommandFunctionChange = PalladiumCommandFunction1201.apply(node);
            palladiumCommandFunctionChanges += palladiumCommandFunctionChange;
            // Runs after GuiGraphics.blitNineSliced has been redirected, but before SoftLink1201
            // would replace Palladium's now-missing inherited Button.WIDGETS_LOCATION with null.
            int palladiumWidgetButtonChange = PalladiumWidgetButtons1201.apply(node);
            palladiumWidgetButtonChanges += palladiumWidgetButtonChange;
            int palladiumMixinChange = PalladiumMixinCompat1201.apply(node);
            palladiumMixinChanges += palladiumMixinChange;
            int palladiumCrossbowChange = PalladiumCrossbowItem1201.apply(node);
            palladiumCrossbowChanges += palladiumCrossbowChange;
            int palladiumCrossbowApiChange = PalladiumCrossbowApi1201.apply(node);
            palladiumCrossbowApiChanges += palladiumCrossbowApiChange;
            int palladiumLootChange = PalladiumLootCompat1201.apply(node);
            palladiumLootChanges += palladiumLootChange;
            int palladiumAccessoryScreenChange = PalladiumAccessoryScreen1201.apply(node);
            palladiumAccessoryScreenChanges += palladiumAccessoryScreenChange;
            int palladiumAdvancementWidgetChange = PalladiumAdvancementWidget1201.apply(node);
            palladiumAdvancementWidgetChanges += palladiumAdvancementWidgetChange;
            int palladiumPowersScreenChange = PalladiumPowersScreen1201.apply(node);
            palladiumPowersScreenChanges += palladiumPowersScreenChange;
            int palladiumSelectionListChange = PalladiumSelectionLists1201.apply(node);
            palladiumSelectionListChanges += palladiumSelectionListChange;
            int mixinResigned = 0;
            int alienEvoStepHeightChange = AlienEvoStepHeight1201.apply(node);
            alienEvoStepHeightChanges += alienEvoStepHeightChange;
            int alienEvoVertexConsumerChange = AlienEvoVertexConsumer1201.apply(node);
            alienEvoVertexConsumerChanges += alienEvoVertexConsumerChange;
            int alienEvoBufferingGlowConsumerChange = AlienEvoBufferingGlowConsumer1201.apply(node);
            alienEvoBufferingGlowConsumerChanges += alienEvoBufferingGlowConsumerChange;
            int alienEvoNoopRenderBufferChange = AlienEvoNoopRenderBuffer1201.apply(node);
            alienEvoNoopRenderBufferChanges += alienEvoNoopRenderBufferChange;
            int alienEvoDynamicColorParticleRenderTypeChange = AlienEvoDynamicColorParticleRenderType1201.apply(node);
            alienEvoDynamicColorParticleRenderTypeChanges += alienEvoDynamicColorParticleRenderTypeChange;
            int alienEvoBoneAnchorsChange = AlienEvoBoneAnchors1201.apply(node);
            alienEvoBoneAnchorsChanges += alienEvoBoneAnchorsChange;
            int alienEvoBeamAbilityParticlesChange = AlienEvoBeamAbilityParticles1201.apply(node);
            alienEvoBeamAbilityParticlesChanges += alienEvoBeamAbilityParticlesChange;
            int alienEvoColoredProjectileRendererChange = AlienEvoColoredProjectileRenderer1201.apply(node);
            alienEvoColoredProjectileRendererChanges += alienEvoColoredProjectileRendererChange;
            int alienEvoSuperheroFlightControllerChange = AlienEvoSuperheroFlightController1201.apply(node);
            alienEvoSuperheroFlightControllerChanges += alienEvoSuperheroFlightControllerChange;
            int alienEvoLateEffectBuffersChange = AlienEvoLateEffectBuffers1201.apply(node);
            alienEvoLateEffectBuffersChanges += alienEvoLateEffectBuffersChange;
            viaCalls += alienEvoLateEffectBuffersChange;
            int alienEvoSlimeDecalMeshChange = AlienEvoSlimeDecalMesh1201.apply(node);
            alienEvoSlimeDecalMeshChanges += alienEvoSlimeDecalMeshChange;
            viaCalls += alienEvoSlimeDecalMeshChange;
            int alienEvoMolangChange = AlienEvoMolang1201.apply(node);
            alienEvoMolangCompatChanges += alienEvoMolangChange;
            if (AlienEvoStepHeight1201.isLegacyAccessor(node.name)) {
                mixinStats.mixinClasses++;
                mixinStats.dropped.add(node.name + " (replaced by the 1.21.1 STEP_HEIGHT attribute adapter)");
                mixinStats.droppedClasses.add(node.name);
            } else if (node.name.equals("net/habb/alienevo/mixin/MolangParserThreadSafetyMixin")) {
                // The 1.21.1 runtime in this profile does not provide GeckoLib's old
                // MolangParser package. Keep AlienEvo's other mixins, but don't load
                // this optional wrap-method hook against a class that is absent.
                mixinStats.mixinClasses++;
                mixinStats.dropped.add(node.name + " (optional GeckoLib MolangParser target is absent from the 1.21.1 runtime)");
                mixinStats.droppedClasses.add(node.name);
                alienEvoMolangMixinDropped++;
            } else {
                mixinResigned = Mixin1201.apply(node, srg, hierarchy, tables(), mixinStats, this::mapClass);
            }
            // a shadow field whose value is spelt differently in 1.21.1 (TagLoader.directory "tags/item"): the mixin reads the 1.20.1 value
            mixinResigned += ShadowFieldValues1201.apply(node);
            // the mod's mixin config plugin runs in Mixin's own bootstrap: its failures are contained (MixinPluginGuard1201)
            int pluginGuarded = MixinPluginGuard1201.apply(node);
            if (pluginGuarded > 0) result.notes.add("Mixin config plugin " + node.name + ": " + pluginGuarded + " callback(s) guarded (a failure is logged and answers 'no mixin applies', it no longer stops the game)");
            mixinResigned += pluginGuarded;
            migrated.put(node, containedHandlers + vertexBridges + mixinResigned + viaCalls + changed.total() + palladiumChanges + palladiumAddonPackChange
                    + palladiumWidgetButtonChange + palladiumMixinChange + palladiumCrossbowChange + palladiumCrossbowApiChange + palladiumLootChange
                    + palladiumAccessoryScreenChange + palladiumAddonPackCheckboxChange
                    + palladiumAdvancementWidgetChange + palladiumPowersScreenChange
                    + palladiumSelectionListChange + palladiumSuitStandChange
                    + palladiumTailoringScreenChange + palladiumSheepColorChange
                    + palladiumRendererRotationChange + palladiumRenderLayerChange + palladiumPlayerSkinChange
                    + palladiumPlayerSkinFetcherChange + palladiumCommandFunctionChange
                    + palladiumFlightHandlerChange + palladiumFlightTakeoffGraceChange + palladiumFlightStateTraceChange
                    + palladiumFlightInputTraceChange + palladiumCustomProjectileChange
                    + palladiumProjectileExplosionChange + palladiumCustomProjectileRendererChange
                    + palladiumCoreOverlayChange + palladiumCoreLightningMixinChange + alienEvoForgeEventChange
                    + alienEvoStepHeightChange + alienEvoMixinChange + alienEvoLegacyMixinChange + alienEvoVertexConsumerChange
                    + alienEvoBufferingGlowConsumerChange + alienEvoNoopRenderBufferChange
                    + alienEvoDynamicColorParticleRenderTypeChange + alienEvoBoneAnchorsChange
                    + alienEvoBeamAbilityParticlesChange + alienEvoSuperheroFlightControllerChange
                    + alienEvoMolangChange + alienEvoGeckoMixinChange + alienEvoGeckoRenderLayerChange + alienEvoGeckoExceptionChange);
        }
        if (mapper.authlibPropertyMethodReferences > 0) {
            result.notes.add("Authlib 1.20.1 Property JavaBean getters migrated to the 1.21.1 record accessors: "
                    + mapper.authlibPropertyMethodReferences + " method reference(s)");
        }
        if (alienEvoMolangMixinDropped > 0) {
            result.notes.add("Optional AlienEvo GeckoLib MolangParser thread-safety mixin skipped because its target class is not present in this 1.21.1 runtime");
        }
        if (alienEvoWorldGenChanges > 0) {
            result.notes.add("AlienEvo CampgroundTrailFeature now samples the candidate block's exact quart biome during feature generation, avoiding BiomeManager's jittered neighboring-chunk lookup: "
                    + alienEvoWorldGenChanges + " biome lookup(s)");
        }
        if (alienEvoVertexConsumerChanges > 0) {
            result.notes.add("AlienEvo flat loot-effect renderer migrated from the removed DefaultedVertexConsumer superclass to 1.21.1 VertexConsumer: "
                    + alienEvoVertexConsumerChanges + " bytecode change(s)");
        }
        if (alienEvoBufferingGlowConsumerChanges > 0) {
            result.notes.add("AlienEvo BufferingGlowConsumer now bridges VertexConsumer.addVertex and flushes recorded glow vertices after setNormal: "
                    + alienEvoBufferingGlowConsumerChanges + " bytecode change(s)");
        }
        if (alienEvoStepHeightChanges > 0) {
            result.notes.add("AlienEvo surf step-height access migrated to the 1.21.1 STEP_HEIGHT attribute; its step-height scaling mixin now targets LivingEntity.maxUpStep(): "
                    + alienEvoStepHeightChanges + " bytecode change(s)");
        }
        if (alienEvoLegacyMixinChanges > 0) {
            result.notes.add("AlienEvo tinted glint shader, RenderBuffers, rifle heat HUD and Whirlpool camera migrated to 1.21.1 renderer APIs: "
                    + alienEvoLegacyMixinChanges + " mixin class(es)");
        }
        if (alienEvoMixinChanges > 0) {
            result.notes.add("AlienEvo Minecraft render/shield mixin handler descriptors adapted for 1.21.1: "
                    + alienEvoMixinChanges + " handler(s)");
        }
        if (alienEvoGeckoRenderLayerChanges > 0) {
            result.notes.add("AlienEvo first-person AlienGeckoRenderLayer adapted to GeckoLib's handleAnimations partial-tick API: "
                    + alienEvoGeckoRenderLayerChanges + " call site(s)");
        }
        if (alienEvoGeckoRenderLayerModelChanges > 0) {
            result.notes.add("AlienEvo AlienGeckoRenderLayerModel.renderToBuffer adapted to GeckoLib's handleAnimations partial-tick API: "
                    + alienEvoGeckoRenderLayerModelChanges + " call site(s)");
        }
        if (alienEvoColoredProjectileRendererChanges > 0) {
            result.notes.add("AlienEvo ColoredProjectileRenderer EntityDimensions.height field access migrated to the public 1.21.1 record accessor: "
                    + alienEvoColoredProjectileRendererChanges + " field read(s)");
        }
        if (alienEvoSuperheroFlightControllerChanges > 0) {
            result.notes.add("AlienEvo SuperheroFlightController EntityDimensions.height field access migrated to the public 1.21.1 record accessor: "
                    + alienEvoSuperheroFlightControllerChanges + " field read(s)");
        }
        if (alienEvoNoopRenderBufferChanges > 0) {
            result.notes.add("AlienEvo NoopRenderBuffer$Noop supplies no-op VertexConsumer.addVertex(float,float,float), setColor(int,int,int,int), setUv(float,float), setUv1(int,int), setUv2(int,int), and setNormal(float,float,float) methods: "
                    + alienEvoNoopRenderBufferChanges + " method change(s)");
        }
        if (alienEvoDynamicColorParticleRenderTypeChanges > 0) {
            result.notes.add("AlienEvo DynamicColorParticleRenderType migrated from the 1.20.1 BufferBuilder-based ParticleRenderType.begin method to the 1.21.1 Tesselator.begin contract: "
                    + alienEvoDynamicColorParticleRenderTypeChanges + " method rewrite(s)");
        }
        if (alienEvoBoneAnchorsChanges > 0) {
            result.notes.add("AlienEvo BoneAnchors inverse-view rotation migrated to the 1.21.1 active camera rotation API: "
                    + alienEvoBoneAnchorsChanges + " call site(s)");
        }
        if (alienEvoBeamAbilityParticlesChanges > 0) {
            result.notes.add("AlienEvo BeamAbility particle parsing redirected through the client RegistryAccess-backed ParticleArgument bridge: "
                    + alienEvoBeamAbilityParticlesChanges + " call site(s)");
        }
        if (alienEvoLateEffectBuffersChanges > 0) {
            result.notes.add("AlienEvo LateEffectBuffers.flush migrated from RenderType.end(BufferBuilder, VertexSorting) to the 1.21.1 MeshData sort-and-draw path: "
                    + alienEvoLateEffectBuffersChanges + " bytecode rewrite(s)");
        }
        if (alienEvoSlimeDecalMeshChanges > 0) {
            result.notes.add("AlienEvo SlimeDecalRenderer.bake now skips an empty 1.21.1 MeshData result before close/upload: "
                    + alienEvoSlimeDecalMeshChanges + " null-result guard(s)");
        }
        if (alienEvoGeckoMixinChanges > 0) {
            result.notes.add("AlienEvo GeckoLib mixin descriptors adapted for GeckoLib 4.9 partial-tick and packed-color renderer signatures: "
                    + alienEvoGeckoMixinChanges + " mixin class(es)");
        }
        if (alienEvoGeckoExceptionChanges > 0) {
            result.notes.add("AlienEvo GeckoLib 4.9 catch migration: replaced the removed GeckoLibException with RuntimeException in AlienGeckoRenderLayer: "
                    + alienEvoGeckoExceptionChanges + " catch handler(s)");
        }
        if (alienEvoForgeEventChanges > 0) {
            result.notes.add("Native Forge event callbacks migrated to NeoForge tick phases and ResourceLocation GUI layers: "
                    + alienEvoForgeEventChanges + " bytecode rewrite(s)");
        }
        if (palladiumKubejsChanges > 0 || palladiumKubejsClassesDropped > 0) {
            result.notes.add("Palladium KubeJS 6 integration adapted for KubeJS 7: "
                    + palladiumKubejsChanges + " bytecode rewrite(s), "
                    + palladiumKubejsClassesDropped + " obsolete KubeJS 6 class(es) removed");
        }
        if (palladiumAddonPackChanges > 0) {
            result.notes.add("Palladium addon-pack repository adapted: FolderRepositorySource uses Minecraft's symlink validator; the discovery callback rebuilds immutable 1.21.1 PackLocationInfo/PackSelectionConfig with the legacy addonpack: ID prefix and required-selection setting: "
                    + palladiumAddonPackChanges + " constructor call(s)");
        }
        if (palladiumAddonPackCheckboxChanges > 0 || palladiumLegacyCheckboxClassesDropped > 0) {
            result.notes.add("Palladium AddonPackLogScreen filter checkboxes migrated to the 1.21.1 Checkbox builder; selection callbacks and log refresh retained: "
                    + palladiumAddonPackCheckboxChanges + " screen rewrite(s), "
                    + palladiumLegacyCheckboxClassesDropped + " obsolete nested CheckboxButton class(es) removed");
        }
        if (palladiumWidgetButtonChanges > 0) {
            result.notes.add("Palladium default button backgrounds migrated to 1.21.1 GUI sprites: "
                    + palladiumWidgetButtonChanges + " button class(es)");
        }
        if (palladiumCrossbowApiChanges > 0) {
            result.notes.add("Palladium AddonCrossbowItem and client charge-progress calls migrated to 1.21.1 ChargedProjectiles and CrossbowItem instance APIs: "
                    + palladiumCrossbowApiChanges + " class(es)");
        }
        if (palladiumCrossbowChanges > 0) {
            result.notes.add("Palladium custom crossbow ammo migrated to the 1.21.1 createProjectile hook; vanilla now handles the subsequent projectile launch: "
                    + palladiumCrossbowChanges + " mixin class(es)");
        }
        if (palladiumMixinChanges > 0) {
            result.notes.add("Palladium 1.21.1 compatibility adapters applied to "
                    + palladiumMixinChanges + " class(es); includes PlayerList scoreboard replay migration to PlayerScoreEntry and the 1.21.1 score packet, plus VibrationListener GameEvent Holder unwrapping; the obsolete Watcher render hook is omitted");
        }
        if (palladiumSuitStandChanges > 0) {
            result.notes.add("Palladium SuitStand migrated to the 1.21.1 SynchedEntityData builder lifecycle: "
                    + palladiumSuitStandChanges + " entity class(es)");
        }
        if (palladiumFlightHandlerChanges > 0) {
            result.notes.add("Palladium FlightHandler EntityDimensions.height field access migrated to the public 1.21.1 record accessor: "
                    + palladiumFlightHandlerChanges + " field read(s)");
        }
        if (palladiumFlightTakeoffGraceChanges > 0) {
            result.notes.add("Palladium FlightHandler now gives a newly activated grounded flyer up to six ticks to lift off, then preserves its original landing cancellation: "
                    + palladiumFlightTakeoffGraceChanges + " FlightHandler class(es)");
        }
        if (palladiumFlightStateTraceChanges > 0) {
            result.notes.add("Optional Palladium FlightHandler state tracing installed at setFlightType/tick/updateMovement: "
                    + palladiumFlightStateTraceChanges + " method(s)");
        }
        if (palladiumFlightInputTraceChanges > 0) {
            result.notes.add("Optional PalladiumCore InputEvent.Key callback tracing installed: "
                    + palladiumFlightInputTraceChanges + " handler method(s)");
        }
        if (palladiumCustomProjectileChanges > 0) {
            result.notes.add("Palladium CustomProjectile EntityDimensions.width field access migrated to the public 1.21.1 record accessor: "
                    + palladiumCustomProjectileChanges + " field read(s)");
        }
        if (palladiumProjectileExplosionChanges > 0) {
            result.notes.add("Palladium CustomProjectile explosion packet migrated to the 1.21.1 constructor using the originating Explosion's block interaction, particles and sound: "
                    + palladiumProjectileExplosionChanges + " constructor call(s)");
        }
        if (palladiumCustomProjectileRendererChanges > 0) {
            result.notes.add("Palladium CustomProjectileRenderer EntityDimensions.height field reads migrated to the public 1.21.1 record accessor: "
                    + palladiumCustomProjectileRendererChanges + " field read(s)");
        }
        if (palladiumCoreOverlayChanges > 0) {
            result.notes.add("PalladiumCore overlay registry verified against the Forge 1.20.1 RegisterGuiOverlaysEvent/ForgeGui shim, which forwards to NeoForge RegisterGuiLayersEvent/LayeredDraw.Layer: "
                    + palladiumCoreOverlayChanges + " overlay registry class(es)");
        }
        if (palladiumCoreLightningMixinChanges > 0) {
            result.notes.add("PalladiumCore LightningBoltMixin declares maxShiftBy=1 for its verified one-instruction "
                    + "INVOKE_ASSIGN shift after the second Level.getEntities call");
        }
        if (palladiumLootChanges > 0) {
            result.notes.add("Palladium loot-pool Gson deserialization migrated to NeoForge 1.21.1 loot codecs: "
                    + palladiumLootChanges + " manager class(es)");
        }
        {
            // an isolated library next to its native build registers the same ids as the native one: its deferred registers are not attached to the bus.
            // Every other jar: Forge 1.20.1 let a mod attach one DeferredRegister twice (it warned about the doubled entries), NeoForge throws; the second
            // attach is skipped (registerOnce).
            String target = ownUnit ? "skipIsolatedRegister" : "registerOnce";
            for (ClassNode node : nodes) {
                for (MethodNode m : node.methods) {
                    if (m.instructions == null) continue;
                    for (AbstractInsnNode in : m.instructions.toArray()) {
                        if (in instanceof org.objectweb.asm.tree.MethodInsnNode mi && mi.name.equals("register") && mi.desc.equals("(Lnet/neoforged/bus/api/IEventBus;)V")
                                && mi.owner.startsWith("net/neoforged/neoforge/registries/DeferredRegister") && mi.getOpcode() != org.objectweb.asm.Opcodes.INVOKESTATIC) {
                            m.instructions.set(mi, new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, "legacyconnector/v1_20_1/ForgeApi1201",
                                    target, "(Lnet/neoforged/neoforge/registries/DeferredRegister;Lnet/neoforged/bus/api/IEventBus;)V", false));
                        }
                    }
                }
            }
        }
        int attachedAtConstruction = attachCapabilitiesAtConstruction(nodes, hierarchy);
        if (attachedAtConstruction > 0) result.notes.add("Block entities: " + attachedAtConstruction + " constructor(s) attach Forge capabilities right after the superclass constructor, as Forge's BlockEntity constructor did");
        int legacySerializable = addLegacySerializable(nodes, hierarchy);
        if (legacySerializable > 0) result.notes.add("Subclasses of NeoForge classes that save to NBT: " + legacySerializable + " also implement Forge 1.20.1's INBTSerializable (casts to it and its old methods work)");
        int modConfigSubclasses = ModConfigSubclass1201.apply(nodes);
        if (modConfigSubclasses > 0) result.notes.add("Subclass of ModConfig (final in NeoForge 1.21.1): " + modConfigSubclasses + " class(es) moved to LegacyModConfig; a getHandler override has no effect");
        int strictSubclasses = StrictIngredientSubclass1201.apply(nodes);
        if (strictSubclasses > 0) result.notes.add("Subclass of Forge's StrictNBTIngredient (no such class in 1.21.1): " + strictSubclasses + " class(es) moved to LegacyStrictNBTIngredient, which has its 1.20.1 constructor and matching");
        int rebased = HostSuperRebase1201.apply(nodes);
        if (rebased > 0) result.notes.add("Subclass of a NeoForge class whose constructor mods cannot call, used only as a base: " + rebased + " class(es) moved onto its ancestor");
        byte[] forgeToml = other.containsKey("META-INF/mods.toml") ? other.get("META-INF/mods.toml") : other.get("META-INF/neoforge.mods.toml");
        if (forgeToml != null && ClientOnlyMods1201.clientOnly(new String(forgeToml, StandardCharsets.UTF_8))) {
            int limited = ClientOnlyMods1201.apply(nodes);
            if (limited > 0) result.notes.add("Client-only mod (its minecraft dependency says side=\"CLIENT\"): " + limited + " @Mod/@EventBusSubscriber annotation(s) limited to the client, so a dedicated server does not load its client code");
        }
        java.util.function.UnaryOperator<String> loadsAs = id -> ownIds.contains(id.toLowerCase(java.util.Locale.ROOT)) ? plan.newId(VER, id.toLowerCase(java.util.Locale.ROOT)) : id;
        ModConstructors1201.rememberInstances(nodes, loadsAs);
        for (ClassNode contained : ModConstructors1201.containFailures(nodes, loadsAs)) migrated.merge(contained, 1, Integer::sum);
        int modCtors = ModConstructors1201.apply(nodes);
        if (modCtors > 0) result.notes.add("@Mod constructor taking FMLJavaModLoadingContext: a (IEventBus, ModContainer) constructor was generated for NeoForge");
        int subscribersMoved = Subscribers1201.apply(nodes);
        if (subscribersMoved > 0) result.notes.add("Event subscriber classes with instance handlers: " + subscribersMoved + " registered by the main class for their static handlers (Forge ignored the instance ones)");
        if (ownUnit) {
            int gameSubscribers = dropGameSubscribersBesideNative(nodes);
            if (gameSubscribers > 0) result.notes.add("Side-by-side library next to its native build: " + gameSubscribers + " game-bus @EventBusSubscriber class(es) not registered (the native build runs the game logic; mod-bus subscribers stay)");
        }
        int mixinHelpers = MixinPrivateHelpers1201.apply(nodes);
        if (mixinHelpers > 0) result.notes.add("Mixins: " + mixinHelpers + " private helper method(s) renamed because another mixin of the mod declares the same method non-private (NeoForge's Mixin fails the target class when both merge)");
        nestedStandIns(other, mixinStats);
        Mixin1201.redirectStandIns(nodes, mixinStats);
        {
            // a mixin that mentions a class which is not there at run time (an API generation of an installed library) makes Mixin throw and the game stop: drop that member
            Set<String> own = new HashSet<>(jarClasses);
            int missingRefs = MixinMissingRefs1201.apply(nodes, n -> MixinMissingRefs1201.provenMissing(n, k -> own.contains(k) || peerNames.contains(k) || hierarchy.knows(k)), mixinStats);
            if (missingRefs > 0) result.notes.add("Mixins: " + missingRefs + " member(s) removed because they reference a class that does not exist at run time (see mixin report lines)");
        }
        for (ClassNode node : nodes) {
            int foreign = ForeignMixinRef1201.apply(node, jarClasses, peerNames, McMembers1201::hasClass);
            if (foreign > 0) {
                migrated.merge(node, foreign, Integer::sum);
                result.notes.add("Mixin " + node.name.replace('/', '.') + " calls a mixin class of another mod that is not installed (Mixin 0.8.7 of NeoForge fails on that, Forge's 0.8.5 did not): " + foreign + " call(s) throw NoClassDefFoundError when run");
            }
        }
        if (!plan.isEmpty()) for (ClassNode node : nodes) isolate(node);
        int crafttweakerNativeMethods = 0;
        if (ownUnit) for (ClassNode node : nodes) renameInjectorHandlers(node, VER.id().replaceAll("[^a-z0-9]", ""));
        // last: every pass that finds the main class by its @Mod annotation has run (the annotation moves to the entry class, with its final id)
        for (ClassNode entry : ModConstructors1201.entryClasses(nodes)) {
            nodes.add(entry);
            migrated.put(entry, 1);
        }
        org.kylepitcock.legacyconnector.loader.transform.compat.BalmConfigAnnotation1201.annotateListFields(nodes);
        // the soft link runs when every class of the jar has been migrated: references to the mod's own members are judged by their final declarations
        if (soft != null) soft.track(nodes);
        Map<String, Set<String>> keptFallen = new java.util.TreeMap<>();
        Map<String, Set<String>> keptMethodsEmptied = new java.util.TreeMap<>();
        for (ClassNode node : nodes) {
            int storageBoxChanges = StorageBox1201.apply(node);
            if (storageBoxChanges > 0) migrated.merge(node, storageBoxChanges, Integer::sum);
            org.kylepitcock.legacyconnector.loader.transform.compat.JadeProviderCompat1201.apply(node);
            if (org.kylepitcock.legacyconnector.loader.transform.compat.CraftTweakerNativeMethods1201.apply(node) > 0) crafttweakerNativeMethods++;
            org.kylepitcock.legacyconnector.loader.transform.compat.BalmConfigAnnotation1201.apply(node);
            if (AlienEvoMolang1201.dropLegacyRollSinceClass(node.name)) {
                result.notes.add("Replaced AlienEvo's obsolete McLib roll_since function class with the GeckoLib 4.9 MathFunction.Factory bridge");
                continue;
            }
            if (PalladiumKubeJS1201.dropLegacyKubejsClass(node.name)) continue;
            dropDuplicateBridges(node, result);
            // two classes renamed onto one (TextureStitchEvent and its Post): the inner class entry would name the class as its own outer class, which the JVM rejects
            if (node.innerClasses != null) node.innerClasses.removeIf(ic -> ic.name.equals(ic.outerName));
            int softened = soft == null ? 0 : soft.apply(node);
            if (soft != null && Datagen1201.keptOrNested(node.name, datagen.kept)) {
                // a data generation class kept for run-time use must link. A method with any stand-in (one that throws, or a no-op that would generate wrong
                // data) answers the default value instead (a counted loss); with one in a constructor or the class initializer the class cannot be built
                // faithfully and becomes a shell whose constructors throw (a counted loss)
                Map<String, Set<String>> gaps = soft.standInsIn(node.name);
                boolean construct = gaps.keySet().stream().anyMatch(k -> k.startsWith("<init>") || k.startsWith("<clinit>"));
                if (construct && datagen.kept.contains(node.name)) {
                    Set<String> all = new java.util.TreeSet<>();
                    gaps.values().forEach(all::addAll);
                    keptFallen.put(node.name, all);
                    datagen.shells.add(node.name);
                    Datagen1201.fallback(node, jarClasses, datagen.shells, hierarchy::isExtensiblePeer);
                } else if (!gaps.isEmpty()) {
                    for (MethodNode m : node.methods) {
                        Set<String> g = gaps.get(m.name + m.desc);
                        if (g == null || m.instructions == null || m.instructions.size() == 0) continue;
                        Datagen1201.emptyUnlinked(node, m);
                        keptMethodsEmptied.put(node.name + "." + m.name + m.desc, g);
                    }
                }
            }
            byte[] bytes;
            if (migrated.get(node) > 0 || softened == 2) {
                // the stack at branch targets changed: frames are computed again
                try {
                    ClassWriter writer = hierarchy.frameWriter();
                    node.accept(soft == null ? writer : soft.writeView(node, writer));
                    // computed frames keep dead locals with merged types (a dead ClientLevel/ServerLevel pattern variable typed Level): the verifier then
                    // loads ClientLevel on a dedicated server. Dead locals become TOP, as in javac's frames
                    bytes = DeadLocalFrames.clean(writer.toByteArray());
                } catch (RuntimeException ex) {
                    result.notes.add("Frames of " + node.name + " could not be recomputed (" + ex + "); the class keeps the old ones and may fail to verify");
                    ClassWriter writer = new ClassWriter(0);
                    node.accept(soft == null ? writer : soft.writeView(node, writer));
                    bytes = writer.toByteArray();
                }
            } else {
                ClassWriter writer = new ClassWriter(0);
                node.accept(soft == null ? writer : soft.writeView(node, writer));
                bytes = writer.toByteArray();
            }
            // a class of the jar that a table renames onto a class of the layer (Architectury's EventBuses): the layer's own copy is used, and a second one in this
            // jar would put the same package in two modules
            if (node.name.startsWith(Mc1201Tables.HELPER_PACKAGE.substring(0, Mc1201Tables.HELPER_PACKAGE.lastIndexOf("migrate/"))) && !ownClasses.contains(node.name)) continue;
            outClasses.put(node.name + ".class", bytes);
            result.classes++;
        }
        if (!keptFallen.isEmpty()) {
            // a kept class under a fallen one (in this jar) cannot construct either: it falls back too
            boolean more = true;
            while (more) {
                more = false;
                for (ClassNode node : nodes) {
                    if (!datagen.kept.contains(node.name) || keptFallen.containsKey(node.name) || !keptFallen.containsKey(node.superName)) continue;
                    keptFallen.put(node.name, Set.of("super class " + node.superName.replace('/', '.') + " fell back"));
                    datagen.shells.add(node.name);
                    Datagen1201.fallback(node, jarClasses, datagen.shells, hierarchy::isExtensiblePeer);
                    ClassWriter writer = new ClassWriter(0);
                    node.accept(soft == null ? writer : soft.writeView(node, writer));
                    outClasses.put(node.name + ".class", writer.toByteArray());
                    more = true;
                }
            }
            for (var e : keptFallen.entrySet()) {
                result.notes.add("Loss: data generation class " + e.getKey().replace('/', '.') + " is built at run time but does not link in 1.21.1 ("
                        + String.join(", ", e.getValue().stream().limit(4).map(x -> x.replace('/', '.')).toList()) + (e.getValue().size() > 4 ? ", ..." : "")
                        + "); it is a shell whose constructors throw, so the run-time data generation that builds it fails");
                result.softSymbols.add("method " + e.getKey() + ".<init>");
            }
            result.softLinked += keptFallen.size();
        }
        for (var e : keptMethodsEmptied.entrySet()) {
            result.notes.add("Loss: " + e.getKey().replace('/', '.') + " (data generation code kept for run-time use) does not link in 1.21.1 ("
                    + String.join(", ", e.getValue().stream().limit(4).map(x -> x.replace('/', '.')).toList()) + (e.getValue().size() > 4 ? ", ..." : "")
                    + "); it answers the default value");
            result.softSymbols.add("method " + e.getKey());
        }
        result.softLinked += keptMethodsEmptied.size();
        if (!datagen.kept.isEmpty()) {
            // the kept classes as written must not reach what the pass still took away, and must verify (KeptCheck1201)
            Map<String, byte[]> written = new java.util.HashMap<>();
            for (var e : outClasses.entrySet()) if (e.getKey().endsWith(".class")) written.put(e.getKey().substring(0, e.getKey().length() - 6), e.getValue());
            Map<String, ClassNode> shellNodes = new java.util.HashMap<>();
            for (ClassNode node : nodes) if (datagen.shells.contains(node.name)) shellNodes.put(node.name, node);
            Set<String> emptiedAll = new HashSet<>(datagen.emptied);
            emptiedAll.addAll(keptMethodsEmptied.keySet());
            try {
                List<String> findings = KeptCheck1201.check(written, datagen.kept, shellNodes, emptiedAll, RuntimeProviders1201::shellElsewhere, hierarchy);
                result.notes.addAll(findings.stream().limit(40).toList());
                if (findings.size() > 40) result.notes.add("Kept-code check: " + (findings.size() - 40) + " more finding(s)");
            } catch (RuntimeException ex) {
                result.notes.add("Kept-code check failed: " + ex);
            }
        }
        if (crafttweakerNativeMethods > 0) result.notes.add("CraftTweaker @NativeMethod parameters (classes in 1.20.1, @MethodParameter in 1.21.1) converted in " + crafttweakerNativeMethods + " class(es)");
        for (String standIn : mc.itemPredicateStandIns) {
            if (outClasses.putIfAbsent(standIn + ".class", ItemPredicateStandIn1201.generate(standIn)) == null) result.classes++;
        }
        if (alienEvoMolangCompatChanges > 0) {
            for (var helperClass : AlienEvoMolang1201.generateHelperClasses().entrySet()) {
                outClasses.put(helperClass.getKey(), helperClass.getValue());
                result.classes++;
            }
            result.notes.add("AlienEvo GeckoLib 4.8 MolangParser calls migrated to GeckoLib 4.9 MathParser/Variable, including the roll_since MathFunction factory; the special default/-default animation reset token is pre-registered as a neutral zero transform offset: "
                    + alienEvoMolangCompatChanges + " compatibility rewrite(s)");
        }
        if (!kindChanged.isEmpty()) result.notes.add("Native library classes this mod names that the native build declares elsewhere as the other kind (class vs interface), left to the soft link: "
                + String.join(", ", kindChanged.stream().limit(6).map(x -> x.replace('/', '.')).toList()) + (kindChanged.size() > 6 ? ", ..." : ""));
        if (!movedNative.isEmpty()) {
            StringBuilder sb = new StringBuilder("Native library classes this mod names under an old package relinked to where the installed native build has them: "
                    + movedNative.size() + " (");
            int n = 0;
            for (var e : movedNative.entrySet()) {
                if (n++ == 6) {
                    sb.append(", ...");
                    break;
                }
                if (n > 1) sb.append(", ");
                sb.append(e.getKey().replace('/', '.')).append(" -> ").append(e.getValue().replace('/', '.'));
            }
            result.notes.add(sb.append(')').toString());
        }
        if (soft != null || !movedNative.isEmpty()) {
            // what a 1.20.1 add-on still lacks in the native build of a library it was written against: moved (relinked by name) vs missing (stand-ins)
            java.util.Set<String> libClasses = new java.util.TreeSet<>(), libMethods = new java.util.TreeSet<>();
            if (soft != null) {
                for (String c : soft.stats.missingClasses) if (nativeLibraryName(c)) libClasses.add(c);
                for (String m : soft.stats.missingMethods) if (nativeLibraryName(m.substring(0, Math.max(0, m.indexOf('.'))))) libMethods.add(m);
            }
            if (!movedNative.isEmpty() || !libClasses.isEmpty() || !libMethods.isEmpty()) {
                result.notes.add("Native library API: " + movedNative.size() + " class(es) moved (relinked), " + libClasses.size() + " class(es) and "
                        + libMethods.size() + " method(s) missing (stand-ins)" + (libClasses.isEmpty() && libMethods.isEmpty() ? "" : ": "
                        + String.join(", ", java.util.stream.Stream.concat(libClasses.stream(), libMethods.stream()).limit(8).map(x -> x.replace('/', '.')).toList())
                        + (libClasses.size() + libMethods.size() > 8 ? ", ..." : "")));
            }
        }
        if (soft != null && soft.stats.symbols() > 0) {
            if (!soft.retyped.isEmpty()) result.notes.add("Soft link: " + soft.retyped.size() + " class(es) declare members typed with a missing class; written as Object so reflection over them works");
            result.notes.add("Soft link: " + soft.stats.summary() + " that 1.21.1 lacks were replaced by stand-ins (the mod loads, only the features using them fail; experimental.forge1201.softlink=false turns this off)");
            result.notes.addAll(soft.stats.lines());
            soft.finishStats();
            if (!soft.stats.treatments.isEmpty()) {
                StringBuilder sb = new StringBuilder("Soft link policy: ");
                for (var e : soft.stats.treatments.entrySet()) {
                    sb.append(e.getValue()).append(' ').append(e.getKey()).append(" (").append(String.join(", ", soft.stats.treatedExamples.get(e.getKey()).stream().map(x -> x.replace('/', '.')).toList())).append("); ");
                }
                result.notes.add(sb.toString().trim());
            }
            try {
                java.util.Set<String> load = LoadPath1201.onLoadPath(nodes, soft.holders);
                java.util.Set<String> risky = new java.util.TreeSet<>(load);
                risky.retainAll(soft.treatedSymbols.getOrDefault("throw", java.util.Set.of()));
                result.notes.add("Load path: " + soft.stats.symbols() + " unresolved reference(s), " + load.size() + " reachable while the game loads (class initializers, constructors, registration and setup handlers), "
                        + risky.size() + " of those throw when executed" + (risky.isEmpty() ? "" : ": " + String.join(", ", risky.stream().limit(5).map(x -> x.replace('/', '.')).toList())));
            } catch (RuntimeException ex) {
                // the report line is a diagnostic: never fail the translation for it
            }
            result.softLinked = soft.stats.symbols();
            result.softSymbols.addAll(soft.stats.symbolList());
            result.softMixinSymbols.addAll(soft.stats.mixinSymbols);
            if (!soft.stats.mixinSymbols.isEmpty()) {
                result.notes.add("Mixin warning: " + soft.stats.mixinSymbols.size() + " reference(s) inside mixin handler bodies do not exist in 1.21.1 and were replaced by stand-ins (that handler misbehaves or throws when it runs): "
                        + String.join(", ", soft.stats.mixinSymbols.stream().limit(12).map(x -> x.replace('/', '.')).toList()));
            }
        }
        if (soft != null) for (String u : soft.unfixable) result.notes.add("Soft link: class " + u.replace('/', '.') + " does not exist in 1.21.1; a mod class extending it cannot be stood in for and will not load");
        if (mc.total() > 0) result.notes.add("Minecraft 1.20.1 to 1.21.1 migration: " + mc);
        if (mc.widgetNarrationOverrides > 0) {
            result.notes.add("Minecraft 1.20.1 AbstractWidget.updateNarration() overrides migrated to the 1.21.1 updateWidgetNarration() hook: "
                    + mc.widgetNarrationOverrides + " widget class(es)");
        }
        if (mixinStats.mixinClasses > 0) result.notes.add("Mixins: " + mixinStats.summary());
        for (String d : mixinStats.dropped) result.notes.add("Mixin dropped, its target no longer exists in Minecraft 1.21.1: " + d);
        result.notes.addAll(mixinStats.repair.notes);
        if (rewrites > 0) result.notes.add(rewrites + " call site(s) rewritten for changed 1.21.1 signatures (ResourceLocation factories, event bus post, PalladiumCore renderer lookup, inventory entity preview)");
        if (stringsMapped > 0) result.notes.add(stringsMapped + " reflection string(s) with SRG names now use Mojang names");
        if (classStringsMapped > 0) result.notes.add(classStringsMapped + " class name string(s) (Class.forName) now name the 1.21.1 class or the layer's facade");

        Map<String, byte[]> outResources = new LinkedHashMap<>();
        Map<String, String> cfgRename = new HashMap<>();
        if (palladiumSuitStandChanges > 0) {
            result.notes.add("Palladium SuitStand migrated to the 1.21.1 SynchedEntityData.Builder lifecycle; DATA_CLIENT_FLAGS setup deferred until after the ArmorStand constructor: "
                    + palladiumSuitStandChanges + " entity class(es)");
        }
        if (illageAndSpillageRagnoChanges > 0) {
            result.notes.add("Illage and Spillage RagnoEntity initial stun health uses the legacy CRAZY=false value during SynchedEntityData builder initialization: "
                    + illageAndSpillageRagnoChanges + " entity class(es)");
        }
        if (palladiumRendererRotationChanges > 0) {
            result.notes.add("Palladium SuitStand/TrailSegment renderer setupRotations overrides and calls migrated to the 1.21.1 four-float signature with the legacy default scale: "
                    + palladiumRendererRotationChanges + " method/call site(s)");
        }
        if (palladiumAccessoryScreenChanges > 0) {
            result.notes.add("Palladium AccessoryScreen keeps its legacy lists/title/Done controls, skips the unused OptionsSubScreen body, passes Minecraft.options, suppresses the modern Screen background/blur hook while preserving super.render() widgets, and removes the legacy dirt-background layer: "
                    + palladiumAccessoryScreenChanges + " screen class(es)");
        }
        if (palladiumAdvancementWidgetChanges > 0) {
            result.notes.add("Palladium TreeAbilityWidget tooltip frame lookup migrated from removed AdvancementWidgetType#getIndex() to the preserved 1.21.1 enum order: "
                    + palladiumAdvancementWidgetChanges + " call site(s)");
        }
        if (palladiumPowersScreenChanges > 0) {
            result.notes.add("Palladium PowersScreen suppresses the modern Screen background/blur hook while preserving its custom contents: "
                    + palladiumPowersScreenChanges + " screen class(es)");
        }
        if (palladiumSelectionListChanges > 0) {
            result.notes.add("Palladium list widgets: " + palladiumSelectionListChanges
                    + " bytecode site(s) migrated (legacy x0 position fields to getX/setX, three legacy render preferences to 1.21.1 hooks, and verified no-op narration overrides)");
        }
        if (palladiumTailoringScreenChanges > 0) {
            result.notes.add("Palladium TailoringScreen removed its obsolete empty updateNarration() override, which conflicts with 1.21.1's final AbstractWidget implementation: "
                    + palladiumTailoringScreenChanges + " recipe-list class(es)");
        }
        if (palladiumSheepColorChanges > 0) {
            result.notes.add("Palladium SuitStand sheep-color calls migrated to 1.21.1 Sheep.getColor(DyeColor), preserving normalized RGB float arrays: "
                    + palladiumSheepColorChanges + " call site(s)");
        }
        if (palladiumRenderLayerChanges > 0) {
            result.notes.add("Palladium SuitStand RenderLayer color-copy call migrated from nine float arguments to the 1.21.1 six-float plus packed ARGB color overload: "
                    + palladiumRenderLayerChanges + " call site(s)");
        }
        if (palladiumGeckoAnimationChanges > 0) {
            result.notes.add("Palladium first-person GeckoRenderLayer adapted to GeckoLib's handleAnimations partial-tick API: "
                    + palladiumGeckoAnimationChanges + " call site(s)");
        }
        if (palladiumGeckoModelAnimationChanges > 0) {
            result.notes.add("Palladium GeckoRenderLayerModel inventory/player-entity preview adapted to GeckoLib's handleAnimations partial-tick API: "
                    + palladiumGeckoModelAnimationChanges + " call site(s)");
        }
        if (palladiumCommandFunctionChanges > 0) {
            result.notes.add("Palladium CommandAbility and EnergyBeamAbility command-function execution migrated to the 1.21.1 queued API: "
                    + palladiumCommandFunctionChanges + " call site(s)");
        }
        if (palladiumPlayerSkinChanges > 0) {
            result.notes.add("PalladiumCore player-skin lambda migrated in place from String to NeoForge PlayerSkin.Model; the original AddLayers callback and per-entity exception handling are preserved: "
                    + palladiumPlayerSkinChanges + " lambda(s)");
        }
        if (palladiumPlayerSkinFetcherChanges > 0) {
            result.notes.add("Palladium PlayerSkinFetcher migrated from the removed SkinTextureCallback to SkinManager.getOrLoad / CompletableFuture.whenComplete: "
                    + palladiumPlayerSkinFetcherChanges + " fetcher class(es)");
        }
        if (ownUnit) {
            String suffix = "_l" + VER.id().replaceAll("[^a-z0-9]", "");
            for (var e : other.entrySet()) {
                String n = e.getKey();
                if (n.indexOf('/') < 0 && n.endsWith(".json") && looksLikeMixinConfig(e.getValue())) cfgRename.put(n, SideBySide.mixinConfigName(n, suffix));
            }
        }
        java.util.Set<String> coremodScripts = JsCoremods1201.scripts(other.get("META-INF/coremods.json"));
        int coremodsConverted = 0;
        List<String> coremodTexts = new ArrayList<>();
        java.util.Set<String> languageProviders = new java.util.HashSet<>();
        for (var e : other.entrySet()) {
            String name = e.getKey();
            if ((name.startsWith("META-INF/jarjar/") || name.startsWith("META-INF/jars/")) && name.endsWith(".jar") && forgeLanguageProvider(e.getValue(), 0)) {
                languageProviders.add(name);
            }
        }
        for (var e : other.entrySet()) {
            String name = e.getKey();
            if (LegacyJarTransformer.isSignatureFile(name)) continue;
            // the config's refmap entry is removed (Mojang names); the file would be found by name for the native copy's config (same name) and break it
            if (ownUnit && name.indexOf('/') < 0 && name.endsWith("refmap.json")) continue;
            // multi-loader jars: Sinytra Connector would load the same jar a second time as a Fabric mod
            if (name.equals("fabric.mod.json") || name.equals("quilt.mod.json")) continue;
            byte[] data = e.getValue();
            if (name.startsWith("META-INF/jarjar/") || (name.startsWith("META-INF/jars/") && name.endsWith(".jar"))) {   // the metadata may name any path (Artifacts: META-INF/jars/)
                if (name.endsWith(".jar")) {
                    if (languageProviders.contains(name)) {
                        result.notes.add("Dropped nested " + name.substring(name.lastIndexOf('/') + 1) + " (a Forge 1.20.1 language provider, which cannot run on"
                                + " NeoForge 1.21.1; install its NeoForge 1.21.1 build if the mod needs it)");
                        continue;
                    }
                    byte[] nested = nestedJar(name, data, result);
                    if (nested == null) continue;
                    data = nested;
                } else if (name.equals("META-INF/jarjar/metadata.json")) {
                    data = jarJarMetadata(new String(data, StandardCharsets.UTF_8), languageProviders).getBytes(StandardCharsets.UTF_8);
                }
            }
            // a jar that ships both files (Terralith) is converted from mods.toml; a data pack with only neoforge.mods.toml pinning 1.20.x goes the same way
            if (name.equals("META-INF/neoforge.mods.toml") && other.containsKey("META-INF/mods.toml")) continue;
            if (name.equals("META-INF/mods.toml") || name.equals("META-INF/neoforge.mods.toml")) {
                // a manifest may list a config that lives in ANOTHER jar (Cataclysm lists the Lionfish API one): registering it here would register it twice
                List<String> ownConfigs = new ArrayList<>(mixinConfigs(manifest));
                ownConfigs.removeIf(c -> !other.containsKey(c));
                String toml = modsToml(new String(data, StandardCharsets.UTF_8), ownConfigs,
                        manifest == null ? null : manifest.getMainAttributes().getValue("Implementation-Version"));
                if (!plan.isEmpty()) {
                    for (var c : cfgRename.entrySet()) toml = toml.replace("\"" + c.getKey() + "\"", "\"" + c.getValue() + "\"");
                    // a dependent that lists the library's mixin config in its manifest (Alex's Caves: MixinConfigs=citadel.mixins.json,...) must not register it
                    // a second time under the library's name: configs that are not resources of this jar are not its own
                    Matcher cm = Pattern.compile("\n\\[\\[mixins\\]\\]\\s*\nconfig\\s*=\\s*\"([^\"]+)\"\\s*\n").matcher(toml);
                    StringBuilder cleaned = new StringBuilder();
                    while (cm.find()) {
                        String config = cm.group(1);
                        cm.appendReplacement(cleaned, other.containsKey(config) || cfgRename.containsValue(config) ? Matcher.quoteReplacement(cm.group()) : "\n");
                    }
                    cm.appendTail(cleaned);
                    toml = cleaned.toString();
                    toml = plan.rewriteToml(sbsVersion(), toml, ownIds);
                }
                outResources.put("META-INF/neoforge.mods.toml", toml.getBytes(StandardCharsets.UTF_8));
                continue;
            }
            if (name.equals("META-INF/accesstransformer.cfg")) data = accessTransformer(new String(data, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
            else if (name.endsWith(".json") && looksLikeMixinConfig(data)) {
                String json = new String(data, StandardCharsets.UTF_8);
                if (!plan.isEmpty()) json = relocateMixinConfig(json, ownUnit);
                data = Mixin1201.config(json, mixinStats.droppedClasses, null).getBytes(StandardCharsets.UTF_8);
                name = cfgRename.getOrDefault(name, name);
            } else if (coremodScripts.contains(name)) {
                String script = new String(data, StandardCharsets.UTF_8);
                String converted = JsCoremods1201.convert(script, this::mapScriptClass, srg, tables().classes);
                if (!converted.equals(script)) coremodsConverted++;
                coremodTexts.add(converted);
                data = JsCoremods1201.guarded(converted).getBytes(StandardCharsets.UTF_8);
            }
            outResources.put(name, data);
        }
        if (!nestedCopies.isEmpty() && outResources.get("META-INF/jarjar/metadata.json") != null) {
            outResources.put("META-INF/jarjar/metadata.json", renameNestedArtifacts(new String(outResources.get("META-INF/jarjar/metadata.json"), StandardCharsets.UTF_8),
                    nestedCopies).getBytes(StandardCharsets.UTF_8));
        }
        byte[] jarJarMeta = outResources.get("META-INF/jarjar/metadata.json");
        if (jarJarMeta != null && !droppedNested.isEmpty()) {   // nested jars dropped for their installed native build leave the metadata too
            outResources.put("META-INF/jarjar/metadata.json", jarJarMetadata(new String(jarJarMeta, StandardCharsets.UTF_8), droppedNested).getBytes(StandardCharsets.UTF_8));
        }
        if (org.kylepitcock.legacyconnector.loader.transform.compat.WthitPlugins1201.dropManifests(outResources))
            result.notes.add("WTHIT plugin manifest left out: the native 1.21.1 WTHIT is installed and the plugin is written against the 1.20.1 WTHIT API");
        if (coremodsConverted > 0) result.notes.add("JavaScript coremods: " + coremodsConverted + " script(s) use NeoForge's ASMAPI, NeoForge class names and Mojang member names");
        if (!plan.isEmpty()) {
            outResources = new LinkedHashMap<>(plan.rewriteResources(sbsVersion(), outResources));
            if (ownUnit) dropDanglingProviders(outResources, outClasses.keySet());
            if (ownUnit) {
                int shadowed = dropNativeOwnedData(outResources);
                if (shadowed > 0) result.notes.add("Side-by-side library: " + shadowed + " data/asset file(s) in the namespace of the installed native build left out (its own 1.21.1 data stays in charge)");
                int muted = muteMixinsBesideNative(outResources, outClasses);
                if (muted > 0) result.notes.add("Side-by-side library: " + muted + " mixin(s) left out: the installed native build patches the game itself, the copy is there for its classes");
            }
            if (ownUnit) result.notes.add("Side-by-side library: mod id(s) " + ownIds + " load as separate unit(s), packages relocated under " + SideBySide.prefix(sbsVersion()));
            else result.notes.add("Side-by-side: references to isolated libraries " + plan.units().stream().filter(u -> u.version() == VER).map(SideBySide.Unit::modId).toList() + " link to their relocated copies");
        }
        // hooks the coremods insert into vanilla classes: vanilla-typed overloads of the mod's hooks (the guard points those calls at them)
        int hookOverloads = CoremodHookBridges1201.apply(outClasses, coremodTexts);
        if (hookOverloads > 0) result.notes.add("JavaScript coremods: " + hookOverloads + " hook overload(s) taking vanilla types added for calls the scripts insert into vanilla classes");
        // Forge's run-time enum constants (Rarity.create, MobCategory.create, GrassColorModifier.create, ...) declared for NeoForge's enum extender
        EnumExtensions1201.Result enumExtensions = EnumExtensions1201.apply(outClasses, outResources);
        if (!enumExtensions.entries.isEmpty()) result.notes.add("Enum extensions: " + enumExtensions.entries.size()
                + " constant(s) the mod creates at run time declared for NeoForge (" + EnumExtensions1201.RESOURCE + ")");
        for (String u : enumExtensions.unresolved) result.notes.add("Enum extensions: not declared, " + u);
        java.util.Set<String> openedMembers = PrivateAccess1201.lines(nodes, hierarchy);
        for (String c : shape.opened) openedMembers.add("public-f " + c);
        openedMembers.addAll(shape.openedMethods);
        java.util.List<String> keptPrivate = dropGetterRedirected(openedMembers);
        if (!keptPrivate.isEmpty()) {
            result.notes.add("Access transformer: " + keptPrivate.size() + " field(s) the code uses stay private, NeoForge replaces them with getters (reads go to"
                    + " the getter, a direct write fails where it runs): " + String.join(", ", keptPrivate));
        }
        if (shape.converted > 0) result.notes.add("Class shape: " + shape.converted + " class(es) implementing BlockSource (a record in 1.21.1) now extend it and answer through their own getters");
        for (String u : shape.unconverted) result.notes.add("Class shape: " + u + " implements BlockSource (a record in 1.21.1) and extends another class; it cannot be converted and will not load");
        if (!openedMembers.isEmpty()) {
            byte[] existing = outResources.get("META-INF/accesstransformer.cfg");
            String text = existing == null ? "" : new String(existing, StandardCharsets.UTF_8);
            StringBuilder at = new StringBuilder(text);
            if (!text.isEmpty() && !text.endsWith("\n")) at.append('\n');
            at.append("# private game members this jar's code uses (Forge 1.20.1 opened them with its own transformers)\n");
            for (String line : openedMembers) at.append(line).append('\n');
            outResources.put("META-INF/accesstransformer.cfg", at.toString().getBytes(StandardCharsets.UTF_8));
            result.notes.add("Access transformer: " + openedMembers.size() + " private game member(s) or final game class(es) used by the code opened");
        }
        int alienEvoResourceChanges = PalladiumResourceCompat1201.apply(outResources);
        if (alienEvoResourceChanges > 0) {
            result.notes.add("AlienEvo compatibility rewrote present legacy script resources and/or inspected data and asset resources: "
                    + alienEvoResourceChanges + " resource file(s)");
        }
        if (PalladiumKubeJS1201.addPluginDiscoveryResource(outResources, outClasses.keySet())) {
            result.notes.add("Palladium KubeJS 7 plugin discovery entry added to kubejs.plugins.txt");
        }
        if (AlienEvoResourceCompat1201.removeUnreferencedHiddenCodePower(outResources, outClasses)) {
            result.notes.add("AlienEvo: removed the unreferenced hidden code_power_test resource; its generate_random/check_code types are not registered, while the real code system is handled by display_code");
        }
        if (AlienEvoResourceCompat1201.makeAdAstraDamageTypeOptional(outResources)) {
            result.notes.add("AlienEvo: made the Ad Astra oxygen damage-type tag optional; it is used when ad_astra:oxygen is registered and skipped when Ad Astra is absent");
        }
        if (AlienEvoResourceCompat1201.repairKineceleranKickStopPositionVector(outResources)) {
            result.notes.add("AlienEvo: removed the single malformed Kineceleran kick_stop armorHead.position channel whose vector contained easing names; valid rotation/easing data is preserved");
        }
        if (AlienEvoResourceCompat1201.repairUnshadedEntityShaderFor121(outResources)) {
            result.notes.add("AlienEvo: unshaded entity shader migrated to the 1.21.1 fog_distance(Position, FogShape) contract; obsolete IViewRotMat uniform removed");
        }
        if (AlienEvoResourceCompat1201.ensureAddonResourceRootMarker(outResources)) {
            result.notes.add("AlienEvo: added the 1.21.1 addon resource-root marker for its nonstandard addon/ asset tree");
        }
        // a 1.18.2 jar (forward stage B): its world generation data to 1.19.2's formats first (Data1182: configured structure features are structures)
        if (ForwardStage.chainFrom(source).contains(ForwardStage.B_1182)) {
            DataConverter1201.Stats stats1182 = new DataConverter1201.Stats();
            outResources = new LinkedHashMap<>(org.kylepitcock.legacyconnector.loader.resource.Data1182.convertAll(outResources, stats1182));
            if (stats1182.total() > 0) result.notes.add("1.18.2 data converted to the 1.19.2 formats: " + stats1182);
            // the entry classes of the registries the jar builds (DeferredRegister.create(Class, modid) is answered from them)
            byte[] registryTypes = RegistryTypes1182.scan(outClasses.values());
            if (registryTypes != null) outResources.put(RegistryTypes1182.RESOURCE, registryTypes);
        }
        // a 1.19.2 jar (forward stage C; per jar, sourceOf/useSourceOf): its data and resource formats to 1.20.1's first (Data1192), then the 1.20.1 conversion below
        if (ForwardStage.chainFrom(source).contains(ForwardStage.C_1192)) {
            DataConverter1201.Stats stats1192 = new DataConverter1201.Stats();
            outResources = new LinkedHashMap<>(org.kylepitcock.legacyconnector.loader.resource.Data1192.convertAll(outResources, outClasses.values(), stats1192));
            if (stats1192.total() > 0) result.notes.add("1.19.2 data and resources converted to the 1.20.1 formats: " + stats1192);
        }
        // the data and resource packs: 1.21 folder names, recipe/loot/advancement/tag/model formats, forge: ids, pack.mcmeta (DataConverter1201)
        DataConverter1201.Stats dataStats = new DataConverter1201.Stats();
        outResources = new LinkedHashMap<>(DataConverter1201.convertAll(outResources, dataStats));
        if (dataStats.total() > 0) result.notes.add("Data and resources converted to the 1.21.1 formats: " + dataStats);
        Integer approximated = dataStats.counts.get("noise_settings_approximated");
        if (approximated != null) {
            result.notes.add("Approximated, not translated: " + approximated + " 1.16 noise settings rebuilt as a look-alike 1.21 noise router"
                    + " (biome heights, surface patterns and structure starts carried; the terrain resembles the original, not block for block)");
        }
        // 1.16 worldgen data: what the conversion to placed features could not carry (Worldgen1165)
        StringBuilder worldgenLost = new StringBuilder();
        for (String[] k : new String[][] {{"worldgen_1165_feature_lost", "configured features"}, {"worldgen_1165_decorator_lost", "mod decorators"},
                {"worldgen_1165_vanilla_feature_unmapped", "vanilla feature references with no 1.21 counterpart"},
                {"worldgen_1165_vanilla_carver_dropped", "underwater carvers"}, {"worldgen_1165_fossil_lost", "fossil features"}}) {
            Integer n = dataStats.counts.get(k[0]);
            if (n != null) worldgenLost.append(worldgenLost.isEmpty() ? "" : ", ").append(n).append(' ').append(k[1]);
        }
        if (!worldgenLost.isEmpty()) result.notes.add("Not carried from the 1.16 worldgen data: " + worldgenLost);
        int[] shaderFiles = {0};
        outResources = new LinkedHashMap<>(Shaders1201.convertAll(outResources, shaderFiles));
        if (shaderFiles[0] > 0) result.notes.add("Core shaders given the 1.20.1 fog_distance overload or blend entry: " + shaderFiles[0] + " file(s)");
        FunctionConverter1201.Stats functionStats = new FunctionConverter1201.Stats();
        outResources = new LinkedHashMap<>(FunctionConverter1201.convertAll(outResources, functionStats));
        if (functionStats.changedFiles > 0) {
            String functionNote = "Legacy 1.20.1 command functions migrated: " + functionStats.changedFiles
                    + " function file(s), " + functionStats.rewrittenCommands + " command line(s)";
            if (functionStats.droppedIncompleteCommands > 0) {
                functionNote += "; " + functionStats.droppedIncompleteCommands + " incomplete actionless command line(s) replaced with explanatory comments";
            }
            result.notes.add(functionNote + ": " + functionStats.categories);
        }

        Manifest outManifest = LegacyJarTransformer.cleanManifest(manifest, jar);
        String originalSha = Provenance.sha256Hex(jar.existing());
        Provenance.addManifest(outManifest.getMainAttributes(), jar, originalSha);
        outResources.put(Provenance.RESOURCE, Provenance.json(jar, originalSha, LegacyJarTransformer.TRANSFORMER_VERSION));
        // dropped mixin injections made visible at run time: the runtime notes one line per mod in the degraded-behaviour summary (LegacyMixinPlugin)
        String droppedMixins = mixinStats.droppedSummary();
        if (droppedMixins != null) outResources.put("META-INF/legacyconnector/mixin-dropped.txt", droppedMixins.getBytes(StandardCharsets.UTF_8));
        LegacyJarTransformer.write(output, outManifest, outClasses, outResources);
        return result;
    }

    // ---- side-by-side libraries ---------------------------------------------------------------------------------------------

    private static final String MOD_DESC = "Lnet/neoforged/fml/common/Mod;";
    private static final String SUBSCRIBER_DESC = "Lnet/neoforged/fml/common/EventBusSubscriber;";

    /** Relocates string constants and annotation values that name isolated classes, and swaps the mod id of an isolated library's own annotations. */
    /**
     * Two classes of the old API that 1.21.1 merged (or a renamed return type) turn covariant bridge methods of a mod class into duplicates
     * ({@code CoreGeoBone getParent()} and {@code GeoBone getParent()} both became {@code GeoBone getParent()}): the JVM rejects the class
     * ("Duplicate method name ... with signature"). A synthetic/bridge duplicate is dropped, the declared method stays.
     */
    private static void dropDuplicateBridges(ClassNode node, LegacyJarTransformer.Result result) {
        int flags = org.objectweb.asm.Opcodes.ACC_BRIDGE | org.objectweb.asm.Opcodes.ACC_SYNTHETIC;
        java.util.Map<String, MethodNode> seen = new java.util.HashMap<>();
        java.util.List<MethodNode> drop = new java.util.ArrayList<>();
        for (MethodNode m : node.methods) {
            MethodNode first = seen.putIfAbsent(m.name + m.desc, m);
            if (first == null) continue;
            if ((m.access & flags) != 0 || (first.access & flags) == 0) {
                drop.add(m);
            } else {
                drop.add(first);
                seen.put(m.name + m.desc, m);
            }
        }
        if (drop.isEmpty()) return;
        node.methods.removeAll(drop);
        result.notes.add("Class " + node.name.replace('/', '.') + ": " + drop.size() + " duplicate bridge method(s) left by a renamed return type were dropped");
    }

    private void isolate(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (m.instructions != null) {
                for (AbstractInsnNode in : m.instructions) {
                    if (in instanceof LdcInsnNode l && l.cst instanceof String s) {
                        String moved = plan.mapString(sbsVersion(), s);
                        if (!moved.equals(s)) {
                            l.cst = moved;
                            continue;
                        }
                        // ModList.isLoaded("citadel") in a dependent asks about the isolated copy it is linked to
                        SideBySide.Unit u = plan.unit(sbsVersion(), s.toLowerCase(java.util.Locale.ROOT));
                        AbstractInsnNode next = l.getNext();
                        if (u != null && !ownIds.contains(u.modId()) && next instanceof org.objectweb.asm.tree.MethodInsnNode mi
                                && mi.owner.equals("net/neoforged/fml/ModList")) l.cst = u.newId();
                    }
                }
            }
            annotations(m.visibleAnnotations);
            annotations(m.invisibleAnnotations);
        }
        for (org.objectweb.asm.tree.FieldNode f : node.fields) {
            if (f.value instanceof String s) f.value = plan.mapString(sbsVersion(), s);
            annotations(f.visibleAnnotations);
            annotations(f.invisibleAnnotations);
        }
        annotations(node.visibleAnnotations);
        annotations(node.invisibleAnnotations);
    }

    private void annotations(List<org.objectweb.asm.tree.AnnotationNode> list) {
        if (list == null) return;
        for (var a : list) {
            String idKey = MOD_DESC.equals(a.desc) ? "value" : SUBSCRIBER_DESC.equals(a.desc) ? "modid" : null;
            annotationValues(a.values, idKey);
        }
    }

    @SuppressWarnings("unchecked")
    private void annotationValues(List<Object> values, String idKey) {
        if (values == null) return;
        for (int i = 0; i + 1 < values.size(); i += 2) {
            Object v = values.get(i + 1);
            if (v instanceof String s) {
                String moved = plan.mapString(sbsVersion(), s);
                if (idKey != null && idKey.equals(values.get(i)) && ownIds.contains(s.toLowerCase(java.util.Locale.ROOT))) {
                    SideBySide.Unit u = plan.unit(sbsVersion(), s.toLowerCase(java.util.Locale.ROOT));
                    if (u != null) moved = u.newId();
                }
                values.set(i + 1, moved);
            } else if (v instanceof List<?> l) {
                List<Object> copy = (List<Object>) l;
                for (int k = 0; k < copy.size(); k++) {
                    Object x = copy.get(k);
                    if (x instanceof String s) copy.set(k, plan.mapString(sbsVersion(), s));
                    else if (x instanceof org.objectweb.asm.tree.AnnotationNode an) annotationValues(an.values, null);
                }
            } else if (v instanceof org.objectweb.asm.tree.AnnotationNode an) {
                annotationValues(an.values, null);
            }
        }
    }

    /**
     * The mixins of a side-by-side copy whose native build is installed: they would patch the game a second time next to the native build's own mixins and
     * read the copy's state, which the native build never fills (a copy's redstone mixin cast the native build's saved data to the copy's class on
     * every signal query, and the server stopped on its first neighbour update). The configs stay (mods.toml names them) with their accessor mixins only:
     * an interface of {@code @Accessor}/{@code @Invoker} methods patches nothing, and the copy's own code calls it (SuperMartijn642's core library reads
     * block properties through one; without it the class load fails as "Illegal classload request for accessor mixin").
     */
    private int muteMixinsBesideNative(Map<String, byte[]> resources, Map<String, byte[]> classes) {
        Set<String> installed = org.kylepitcock.legacyconnector.loader.LibraryBridges.installedModernIds();
        if (ownIds.stream().noneMatch(installed::contains)) return 0;
        int muted = 0;
        for (var e : resources.entrySet()) {
            String n = e.getKey();
            if (n.indexOf('/') >= 0 || !n.endsWith(".json") || !looksLikeMixinConfig(e.getValue())) continue;
            JsonObject cfg;
            try {
                cfg = JsonParser.parseString(new String(e.getValue(), StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (RuntimeException bad) {
                continue;
            }
            String pkg = cfg.get("package") instanceof com.google.gson.JsonPrimitive p ? p.getAsString().replace('.', '/') + "/" : "";
            for (String list : new String[] {"mixins", "client", "server"}) {
                if (cfg.get(list) instanceof JsonArray a) {
                    JsonArray kept = new JsonArray();
                    for (var m : a) {
                        byte[] mixin = m.isJsonPrimitive() ? classes.get(pkg + m.getAsString().replace('.', '/') + ".class") : null;
                        if (mixin != null && (accessorOnly(mixin) || targetsOnlyOwnClasses(mixin, classes))) kept.add(m);
                        else muted++;
                    }
                    cfg.add(list, kept);
                }
            }
            cfg.remove("plugin");
            e.setValue(cfg.toString().getBytes(StandardCharsets.UTF_8));
        }
        return muted;
    }

    /**
     * Whether every target of a mixin class is a class of the copy itself (Caelus's API mixin completes the copy's own {@code CaelusApi.getInstance}): it
     * patches nothing of the game or of the native build, and without it the copy's own code is left unfinished.
     */
    static boolean targetsOnlyOwnClasses(byte[] bytes, Map<String, byte[]> classes) {
        ClassNode node = new ClassNode();
        new org.objectweb.asm.ClassReader(bytes).accept(node, org.objectweb.asm.ClassReader.SKIP_CODE);
        List<String> targets = new java.util.ArrayList<>();
        for (List<org.objectweb.asm.tree.AnnotationNode> list : java.util.Arrays.asList(node.visibleAnnotations, node.invisibleAnnotations)) {
            if (list == null) continue;
            for (org.objectweb.asm.tree.AnnotationNode an : list) {
                if (!an.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") || an.values == null) continue;
                for (int i = 0; i + 1 < an.values.size(); i += 2) {
                    Object v = an.values.get(i + 1);
                    if (!(v instanceof List<?> l)) continue;
                    for (Object t : l) {
                        if (t instanceof org.objectweb.asm.Type type) targets.add(type.getInternalName());
                        else if (t instanceof String name) targets.add(name.replace('.', '/'));
                    }
                }
            }
        }
        if (targets.isEmpty()) return false;
        for (String t : targets) if (!classes.containsKey(t + ".class")) return false;
        return true;
    }

    private static final Set<String> ACCESSOR_ANNOTATIONS = Set.of("Lorg/spongepowered/asm/mixin/gen/Accessor;", "Lorg/spongepowered/asm/mixin/gen/Invoker;");

    /** Whether a mixin class is an interface whose every method is an {@code @Accessor} or {@code @Invoker} (it adds members, it changes no code). */
    static boolean accessorOnly(byte[] bytes) {
        if (bytes == null) return false;
        ClassNode node = new ClassNode();
        new org.objectweb.asm.ClassReader(bytes).accept(node, org.objectweb.asm.ClassReader.SKIP_CODE);
        if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) == 0 || node.methods.isEmpty()) return false;
        for (org.objectweb.asm.tree.MethodNode m : node.methods) {
            boolean accessor = false;
            for (List<org.objectweb.asm.tree.AnnotationNode> list : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                if (list != null) for (org.objectweb.asm.tree.AnnotationNode an : list) accessor |= ACCESSOR_ANNOTATIONS.contains(an.desc);
            }
            if (!accessor) return false;
        }
        return true;
    }

    /**
     * A side-by-side copy runs next to the native build of the same mod only to give translated addons the 1.20.1 classes. Its {@code data/<id>/} and
     * {@code assets/<id>/} files would shadow the native build's files of the same path (1.20.1 recipes naming ids the native build renamed: its recipe decoder
     * fails the whole datapack load), so the namespaces an installed native build owns are left to it; of the assets, only the paths the native jar also has
     * are dropped (a 1.20.1 model an addon's model uses as its parent stays).
     */
    /**
     * A side-by-side copy whose native build is installed: its {@code @EventBusSubscriber} classes for the game bus (Forge's default bus) lose the
     * annotation, so NeoForge's automatic subscriber does not register them. Their handlers ran the copy's game logic against the native build's objects
     * (a tick handler casting the native build's data to the copy's class). Listeners added in code are left out at run time ({@code copyOnGameBus}).
     */
    private int dropGameSubscribersBesideNative(List<ClassNode> nodes) {
        Set<String> installed = org.kylepitcock.legacyconnector.loader.LibraryBridges.installedModernIds();
        boolean besideNative = false;
        for (String id : ownIds) {
            boolean nativeBuild = installed.contains(id);
            if (TranslationDeps.active()) TranslationDeps.record("native-modid", id, () -> String.valueOf(nativeBuild));
            besideNative |= nativeBuild;
        }
        if (!besideNative) return 0;
        int dropped = 0;
        for (ClassNode node : nodes) {
            if (node.visibleAnnotations == null) continue;
            for (java.util.Iterator<org.objectweb.asm.tree.AnnotationNode> it = node.visibleAnnotations.iterator(); it.hasNext(); ) {
                org.objectweb.asm.tree.AnnotationNode a = it.next();
                if (!SUBSCRIBER_DESC.equals(a.desc) || subscriberBus(a).equals("MOD")) continue;
                it.remove();
                dropped++;
            }
        }
        return dropped;
    }

    private static final String BLOCK_ENTITY = "net/minecraft/world/level/block/entity/BlockEntity";

    /**
     * Forge 1.20.1's {@code BlockEntity} constructor ended with {@code gatherCapabilities()}, which fired {@code AttachCapabilitiesEvent}; the layer attaches
     * lazily, on the first capability query. Mods relied on the early event: a handler that asks the new block entity for its storage makes the block entity
     * create it, and the subclass constructor then reads it (Botarium energy blocks: the field was null, the server crashed placing the block). A mod block
     * entity class whose superclass is not a class of the jar gets {@code Caps1201.attach(this)} right after its superclass constructor call, where Forge's ran.
     */
    static int attachCapabilitiesAtConstruction(List<ClassNode> nodes, Mc1201Hierarchy hierarchy) {
        int changed = 0;
        for (ClassNode node : nodes) {
            if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0 || node.superName == null || hierarchy.isMod(node.superName)) continue;
            if (!hierarchy.isSubclassOf(node.superName, BLOCK_ENTITY)) continue;
            for (org.objectweb.asm.tree.MethodNode m : node.methods) {
                if (!m.name.equals("<init>") || m.instructions == null) continue;
                int pendingNew = 0;
                for (org.objectweb.asm.tree.AbstractInsnNode in : m.instructions.toArray()) {
                    if (in instanceof org.objectweb.asm.tree.TypeInsnNode t && t.getOpcode() == org.objectweb.asm.Opcodes.NEW && t.desc.equals(node.superName)) {
                        pendingNew++;
                    } else if (in instanceof org.objectweb.asm.tree.MethodInsnNode call && call.getOpcode() == org.objectweb.asm.Opcodes.INVOKESPECIAL
                            && call.name.equals("<init>")) {
                        if (call.owner.equals(node.name)) break;                       // this(...): the other constructor attaches
                        if (!call.owner.equals(node.superName)) continue;
                        if (pendingNew > 0) {
                            pendingNew--;                                              // a new instance of the superclass, not the super call
                            continue;
                        }
                        org.objectweb.asm.tree.InsnList attach = new org.objectweb.asm.tree.InsnList();
                        attach.add(new org.objectweb.asm.tree.VarInsnNode(org.objectweb.asm.Opcodes.ALOAD, 0));
                        attach.add(new org.objectweb.asm.tree.MethodInsnNode(org.objectweb.asm.Opcodes.INVOKESTATIC, "legacyconnector/v1_20_1/Caps1201", "attach",
                                "(Ljava/lang/Object;)V", false));
                        m.instructions.insert(call, attach);
                        m.maxStack += 1;
                        changed++;
                        break;
                    }
                }
            }
        }
        return changed;
    }

    private static final String NEO_SERIALIZABLE = "net/neoforged/neoforge/common/util/INBTSerializable";
    private static final String LEGACY_SERIALIZABLE = "legacyconnector/v1_20_1/net/minecraftforge/common/util/INBTSerializable";

    /**
     * A mod class whose superclass is a Minecraft/NeoForge class implementing NeoForge's {@code INBTSerializable} ({@code ItemStackHandler},
     * {@code EnergyStorage}, ...) also implements Forge 1.20.1's: on Forge the superclass implemented that one, so the mod casts to it and calls its
     * no-argument methods (an anonymous handler saved through {@code ((INBTSerializable<CompoundTag>) handler).serializeNBT()}). The facade's old
     * methods default to the inherited new ones.
     */
    static int addLegacySerializable(List<ClassNode> nodes, Mc1201Hierarchy hierarchy) {
        int added = 0;
        for (ClassNode node : nodes) {
            if ((node.access & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0 || node.superName == null || !hierarchy.isMinecraft(node.superName)) continue;
            if (node.interfaces.contains(LEGACY_SERIALIZABLE) || !hierarchy.isSubclassOf(node.superName, NEO_SERIALIZABLE)) continue;
            node.interfaces.add(LEGACY_SERIALIZABLE);
            added++;
        }
        return added;
    }

    /** The {@code bus} of an {@code @EventBusSubscriber} ({@code GAME} when absent: Forge's default was its game bus, NeoForge's is too). */
    private static String subscriberBus(org.objectweb.asm.tree.AnnotationNode a) {
        if (a.values != null) for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if ("bus".equals(a.values.get(i)) && a.values.get(i + 1) instanceof String[] e && e.length == 2) return e[1];
        }
        return "GAME";
    }

    private int dropNativeOwnedData(Map<String, byte[]> resources) {
        Set<String> installed = org.kylepitcock.legacyconnector.loader.LibraryBridges.installedModernIds();
        int before = resources.size();
        for (String id : ownIds) {
            boolean nativeBuild = installed.contains(id);
            if (TranslationDeps.active()) TranslationDeps.record("native-modid", id, () -> String.valueOf(nativeBuild));
            if (!nativeBuild) continue;
            // assets: the native build wins where both have a file; the copy keeps the files only it has (1.20.1 models that translated addons'
            // models name as parents). Unknown native jar (a nested mod): every asset of the namespace goes, as for data.
            Set<String> nativeAssets = org.kylepitcock.legacyconnector.loader.LibraryBridges.nativeAssetPaths(id);
            if (TranslationDeps.active()) TranslationDeps.record("native-assets", id, () -> org.kylepitcock.legacyconnector.loader.LibraryBridges.nativeAssetsAnswer(id));
            resources.keySet().removeIf(n -> n.startsWith("data/" + id + "/")
                    || n.startsWith("assets/" + id + "/") && (nativeAssets == null || nativeAssets.contains(n)));
        }
        return before - resources.size();
    }

    /**
     * Service files of an isolated library naming providers the jar does not contain (Citadel lists net.sourceforge.jaad..., which only its native
     * build has): the module system adds a provider's package to the automatic module, and the native copy exports the same package.
     */
    private static void dropDanglingProviders(Map<String, byte[]> resources, Set<String> classEntries) {
        for (String name : new ArrayList<>(resources.keySet())) {
            if (!name.startsWith("META-INF/services/")) continue;
            StringBuilder kept = new StringBuilder();
            for (String line : new String(resources.get(name), StandardCharsets.UTF_8).split("\\R")) {
                String t = line.strip();
                int hash = t.indexOf('#');
                if (hash >= 0) t = t.substring(0, hash).strip();
                if (t.isEmpty()) continue;
                if (classEntries.contains(t.replace('.', '/') + ".class")) kept.append(t).append('\n');
            }
            if (kept.length() == 0) resources.remove(name);
            else resources.put(name, kept.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    private static final String MIXIN_DESC = "Lorg/spongepowered/asm/mixin/Mixin;";

    /**
     * An isolated library's mixins merge into the same vanilla classes as the native copy's: two injector handlers with one name in one target fail the
     * class ("Critical injection failure"). The handlers (injector annotations from Mixin and MixinExtras) get a version suffix.
     */
    private static void renameInjectorHandlers(ClassNode node, String suffix) {
        if (node.invisibleAnnotations == null || node.invisibleAnnotations.stream().noneMatch(a -> MIXIN_DESC.equals(a.desc))) return;
        for (MethodNode m : node.methods) {
            if (m.name.startsWith("<") || !hasInjector(m.visibleAnnotations) && !hasInjector(m.invisibleAnnotations)) continue;
            m.name = m.name + "_l" + suffix;
        }
    }

    private static boolean hasInjector(List<org.objectweb.asm.tree.AnnotationNode> list) {
        if (list == null) return false;
        for (var a : list) {
            String d = a.desc;
            if (d.startsWith("Lorg/spongepowered/asm/mixin/injection/") && !d.contains("/At;") && !d.contains("/Slice;") && !d.contains("/Coerce;") && !d.contains("/Desc;")
                    && !d.contains("/Group;") && !d.contains("/Constant;")) return true;
            if (d.startsWith("Lcom/llamalad7/mixinextras/injector/")) return true;
        }
        return false;
    }

    /** A mixin config of this jar: its package and plugin class follow the relocation. */
    private String relocateMixinConfig(String json, boolean ownUnit) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            for (String key : new String[] {"package", "plugin"}) {
                if (root.has(key) && root.get(key).isJsonPrimitive()) root.addProperty(key, plan.mapString(sbsVersion(), root.get(key).getAsString()));
            }
            // the native copy of the library injects into the same vanilla code: the isolated copy is applied after it (a lost injection is only logged)
            if (ownUnit) root.addProperty("priority", 2000);
            return root.toString();
        } catch (RuntimeException e) {
            return json;
        }
    }

    // ---- jar-in-jar ------------------------------------------------------------------------------------------------------------

    /** Nested libraries NeoForge 1.21.1 ships itself: a second (older) copy would split the module. */
    static boolean providedByHost(String path) {
        String n = path.substring(path.lastIndexOf('/') + 1).toLowerCase();
        return n.startsWith("mixinextras");
    }

    /**
     * A jar inside {@code META-INF/jarjar}: dropped when the host provides it (MixinExtras), translated when it is a Forge 1.20.1 mod of its own (SpectreLib,
     * Registrate...), kept otherwise. Null drops it.
     */
    private byte[] nestedJar(String path, byte[] data, LegacyJarTransformer.Result result) throws IOException {
        if (providedByHost(path)) {
            result.notes.add("Dropped nested " + path.substring(path.lastIndexOf('/') + 1) + " (NeoForge provides it)");
            return null;
        }
        Path in = Files.createTempFile("lc1201-in-", ".jar");
        Path out = Files.createTempFile("lc1201-out-", ".jar");
        try {
            Files.write(in, data);
            LegacyJar nested = LegacyJarInspector.inspect(in);
            if ((nested == null || nested.version != LegacyVersion.V1_20_1) && forgeLibrary(data)) {
                // a library without metadata of its own (FMLModType: GAMELIBRARY) built against Forge 1.20.1: it links to the same API as the mod around it
                // (the inspector judges such a jar by its references alone and may take it for an older version; inside a 1.20.1 jar it is not one)
                nested = new LegacyJar(in);
                nested.version = LegacyVersion.V1_20_1;
                nested.versionEvidence = "library nested in a Forge 1.20.1 jar; its classes name Forge or Minecraft classes";
            }
            if (nested == null || nested.version != LegacyVersion.V1_20_1) return gameLibrary(data, path, result);
            // a library nested in a 1.19.2 or 1.18.2 jar that names no version of its own was built with the mod around it
            if (nested.sourceVersion == null && olderSource() && !nested.versionEvidence.startsWith("mods.toml depends on minecraft")) {
                for (LegacyVersion v : LegacyVersion.values()) if (v.forward() == LegacyVersion.V1_20_1 && v.id().equals(source)) nested.sourceVersion = v;
            }
            if (!nestedCopies.contains(path) && providedNatively(nested)) {
                // the native 1.21.1 build of the same mod is installed (a library a native mod nests, such as Create 6's Ponder): FML's JarJar would pick one
                // copy by version, and the 1.20.1 one (older, translated) then shadows the native one every native dependent asks for
                result.notes.add("Dropped nested " + path.substring(path.lastIndexOf('/') + 1) + " (its native 1.21.1 build is installed)");
                droppedNested.add(path);
                return null;
            }
            new Forge1201Transformer(shim).sideBySide(plan).transform(nested, out, currentPeers);
            result.notes.add("Translated nested " + path.substring(path.lastIndexOf('/') + 1));
            return Files.readAllBytes(out);
        } finally {
            Files.deleteIfExists(in);
            Files.deleteIfExists(out);
        }
    }

    /**
     * A plain library nested in a Forge 1.20.1 jar (no mod metadata, no {@code FMLModType}) entered the game module layer there: Forge's jar-in-jar
     * locator took such a jar for a {@code GAMELIBRARY}. NeoForge takes it for a {@code LIBRARY}, a module of the layer below the game's, whose
     * packages a mod sees only where its {@code module-info} exports them: a mod using a library's internal package (a markdown extension's delimiter
     * processor) failed with NoClassDefFoundError. The jar keeps its classes; its manifest names the type Forge gave it, and its signature files go
     * (they sign the old manifest). A jar that names a type of its own keeps it.
     */
    static byte[] gameLibrary(byte[] data, String path, LegacyJarTransformer.Result result) throws IOException {
        java.util.jar.Manifest manifest = null;
        java.util.LinkedHashMap<String, byte[]> entries = new java.util.LinkedHashMap<>();
        try (java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new ByteArrayInputStream(data))) {
            for (ZipEntry e = zin.getNextEntry(); e != null; e = zin.getNextEntry()) {
                String n = e.getName();
                if (n.equals("META-INF/mods.toml") || n.equals("META-INF/neoforge.mods.toml") || n.equals("fabric.mod.json") || n.equals("quilt.mod.json")
                        || n.equals("mcmod.info")) return data;
                if (e.isDirectory()) {
                    entries.put(n, null);
                    continue;
                }
                byte[] bytes = zin.readAllBytes();
                if (n.equalsIgnoreCase("META-INF/MANIFEST.MF")) manifest = new java.util.jar.Manifest(new ByteArrayInputStream(bytes));
                else entries.put(n, bytes);
            }
        } catch (IOException | RuntimeException unreadable) {
            return data;
        }
        if (entries.keySet().stream().noneMatch(n -> n.endsWith(".class"))) return data;
        if (manifest == null) manifest = new java.util.jar.Manifest();
        java.util.jar.Attributes main = manifest.getMainAttributes();
        if (main.getValue("FMLModType") != null) return data;
        if (main.getValue(java.util.jar.Attributes.Name.MANIFEST_VERSION) == null) main.put(java.util.jar.Attributes.Name.MANIFEST_VERSION, "1.0");
        main.putValue("FMLModType", "GAMELIBRARY");
        manifest.getEntries().clear();   // per-entry digests belong to the dropped signature
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(data.length + 64);
        try (java.util.jar.JarOutputStream jos = new java.util.jar.JarOutputStream(out, manifest)) {
            for (var en : entries.entrySet()) {
                String n = en.getKey();
                if (LegacyJarTransformer.isSignatureFile(n)) continue;
                ZipEntry z = new ZipEntry(n);
                z.setTime(0);
                jos.putNextEntry(z);
                if (en.getValue() != null) jos.write(en.getValue());
                jos.closeEntry();
            }
        }
        result.notes.add("Nested " + path.substring(path.lastIndexOf('/') + 1) + " enters the game layer as a game library, as Forge 1.20.1 loaded it");
        return out.toByteArray();
    }

    /** Every mod id of a nested 1.20.1 mod is one an installed native mod declares (top level or its own jar-in-jar); recorded for the per-jar cache key. */
    private static boolean providedNatively(LegacyJar nested) {
        if (nested.mods.isEmpty()) return false;
        java.util.Set<String> modern = org.kylepitcock.legacyconnector.loader.LibraryBridges.installedModernIds();
        boolean all = true;
        for (var m : nested.mods) {
            String id = m.legacyId.toLowerCase(java.util.Locale.ROOT);
            boolean has = modern.contains(id);
            if (TranslationDeps.active()) TranslationDeps.record("native-modid", id, () -> String.valueOf(has));
            all &= has;
        }
        return all;
    }

    /**
     * A nested jar with no mod metadata of any loader whose classes name Forge ({@code net/minecraftforge/}) or Minecraft ({@code net/minecraft/}) classes:
     * a game library of the enclosing Forge 1.20.1 mod. A plain Java library (no such names) is kept as it is.
     */
    static boolean forgeLibrary(byte[] data) {
        try (java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new ByteArrayInputStream(data))) {
            boolean game = false;
            for (ZipEntry e = zin.getNextEntry(); e != null; e = zin.getNextEntry()) {
                String n = e.getName();
                if (n.equals("META-INF/mods.toml") || n.equals("META-INF/neoforge.mods.toml") || n.equals("fabric.mod.json") || n.equals("quilt.mod.json")
                        || n.equals("mcmod.info")) return false;
                if (game || !n.endsWith(".class")) continue;
                String text = new String(zin.readAllBytes(), StandardCharsets.ISO_8859_1);
                game = text.contains("net/minecraftforge/") || text.contains("net/minecraft/");
            }
            return game;
        } catch (IOException e) {
            return false;
        }
    }

    /** Nested jars of the jar being translated that run side by side next to their native build ({@link NestedCopies1201}). */
    private final java.util.Set<String> nestedCopies = new java.util.HashSet<>();

    /**
     * The nested 1.20.1 copies of libraries a native build replaces whose classes the jar still needs ({@link NestedCopies1201}): units of the plan for this
     * jar, so its references, the copy's packages and the copy's mod id move together before any class is rewritten.
     */
    private void planNestedCopies(LegacyJar jar, Map<String, byte[]> other, LegacyJarTransformer.Result result) {
        String sbs = org.kylepitcock.legacyconnector.loader.LoaderFlags.SIDE_BY_SIDE_LIBRARIES.get();
        if (sbs != null && "false".equalsIgnoreCase(sbs.trim())) return;
        List<SideBySide.Unit> added = new ArrayList<>();
        for (var e : other.entrySet()) {
            String path = e.getKey();
            if (!NestedCopies1201.nestedJarPath(path) || providedByHost(path) || forgeLanguageProvider(e.getValue(), 0)) continue;
            NestedCopies1201.Decision d = NestedCopies1201.decide(jar.existing(), e.getValue());
            if (d == null) continue;
            for (String id : d.modIds()) {
                if (plan.unit(VER, id) != null) continue;
                added.add(new SideBySide.Unit(VER, id, SideBySide.newIdFor(id, VER), d.roots(), "the native build lacks " + d.example()));
            }
            nestedCopies.add(path);
            result.notes.add("Nested " + path.substring(path.lastIndexOf('/') + 1) + " runs side by side as " + d.modIds().stream().map(i -> SideBySide.newIdFor(i, VER)).toList()
                    + ": the installed native build lacks classes this mod uses (e.g. " + d.example() + "); packages " + d.roots() + " relocated under " + SideBySide.prefix(VER));
        }
        if (added.isEmpty()) return;
        List<SideBySide.Unit> all = new ArrayList<>(plan.units());
        all.addAll(added);
        plan = SideBySide.of(all);
    }

    /** {@code META-INF/jarjar/metadata.json} with the artifacts of side-by-side copies renamed, so JarJar never takes them for the native copy. */
    static String renameNestedArtifacts(String json, java.util.Set<String> paths) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonArray jars = root.getAsJsonArray("jars");
            if (jars == null) return json;
            for (JsonElement el : jars) {
                JsonObject o = el.getAsJsonObject();
                if (!o.has("path") || !paths.contains(o.get("path").getAsString()) || !o.has("identifier")) continue;
                JsonObject id = o.getAsJsonObject("identifier");
                if (id.has("artifact")) id.addProperty("artifact", id.get("artifact").getAsString() + "-" + SideBySide.newIdFor("", VER).substring(1));
            }
            return root.toString();
        } catch (RuntimeException e) {
            return json;
        }
    }

    /** Nested jars of the jar being translated that were dropped because their native build is installed (their metadata entries go as well). */
    private final java.util.Set<String> droppedNested = new java.util.HashSet<>();

    /**
     * A nested jar that is, or nests, a Forge 1.20.1 language provider (a {@code net.minecraftforge.forgespi.language.IModLanguageProvider} service, e.g. a
     * bundled Kotlin for Forge 4.x): NeoForge 1.21.1 has another language SPI, so when FML selects such a jar it fails on it and stops the whole
     * launch. It is dropped like a host-provided library; the provider's NeoForge 1.21.1 build serves the mod instead.
     */
    static boolean forgeLanguageProvider(byte[] data, int depth) {
        if (depth > 3) return false;
        try (java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new ByteArrayInputStream(data))) {
            for (ZipEntry e = zin.getNextEntry(); e != null; e = zin.getNextEntry()) {
                String n = e.getName();
                if (n.equals(FORGE_LANGUAGE_SERVICE)) return true;
                if ((n.startsWith("META-INF/jarjar/") || n.startsWith("META-INF/jars/")) && n.endsWith(".jar") && forgeLanguageProvider(zin.readAllBytes(), depth + 1)) {
                    return true;
                }
            }
        } catch (IOException e) {
            return false;
        }
        return false;
    }

    static final String FORGE_LANGUAGE_SERVICE = "META-INF/services/net.minecraftforge.forgespi.language.IModLanguageProvider";

    /** {@code META-INF/jarjar/metadata.json}: the entries of dropped nested jars go. */
    static String jarJarMetadata(String json) {
        return jarJarMetadata(json, java.util.Set.of());
    }

    /** {@code META-INF/jarjar/metadata.json} without the entries of host-provided jars and of {@code dropped} (paths of other dropped nested jars). */
    static String jarJarMetadata(String json, java.util.Set<String> dropped) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonArray jars = root.getAsJsonArray("jars");
            if (jars == null) return json;
            JsonArray kept = new JsonArray();
            for (JsonElement el : jars) {
                String path = el.getAsJsonObject().has("path") ? el.getAsJsonObject().get("path").getAsString() : "";
                if (!providedByHost(path) && !dropped.contains(path)) kept.add(el);
            }
            root.add("jars", kept);
            return root.toString();
        } catch (RuntimeException e) {
            return json;
        }
    }

    /** Reflection by SRG name ({@code ObfuscationReflectionHelper.findField(Foo.class, "f_1_")}): the runtime has Mojang names. */
    /**
     * Class names in string constants follow the class renames: a mod that reaches Forge or a library only through reflection
     * ({@code Class.forName("net.minecraftforge.registries.ForgeRegistries")}, a Curios 5 interface 9.x dropped) gets the class the same reference in
     * bytecode would link to (the facade, the renamed library class). Names the renames leave alone are not touched.
     */
    static int mapClassNameStrings(ClassNode node, java.util.function.UnaryOperator<String> map) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions) {
                if (!(in instanceof LdcInsnNode l) || !(l.cst instanceof String s) || s.length() < 5 || !DOTTED_CLASS.matcher(s).matches()) continue;
                String internal = s.replace('.', '/');
                String mapped = map.apply(internal);
                if (mapped == null || mapped.equals(internal)) continue;
                l.cst = mapped.replace('/', '.');
                n++;
            }
        }
        return n;
    }

    private int mapSrgStrings(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof LdcInsnNode l && l.cst instanceof String s && s.length() > 3 && s.charAt(1) == '_' && SRG.matcher(s).matches()) {
                    String mojang = srg.get(s);
                    if (mojang != null) {
                        l.cst = mojang;
                        n++;
                    }
                }
            }
        }
        return n;
    }

    // ---- metadata and data -------------------------------------------------------------------------------------------------

    private static final Pattern KEY_LINE = Pattern.compile("^(\\s*)([A-Za-z_]+)(\\s*=\\s*)(.*)$");

    /** mods.toml to neoforge.mods.toml: same format; the loader, Minecraft and "forge" dependencies are retargeted, {@code mandatory} became {@code type}. */
    /** The mixin configs a Forge 1.20.1 jar names in its manifest ({@code MixinConfigs: a.mixins.json,b.mixins.json}); NeoForge wants them in the mods.toml. */
    static List<String> mixinConfigs(Manifest manifest) {
        String value = manifest == null ? null : manifest.getMainAttributes().getValue("MixinConfigs");
        List<String> out = new ArrayList<>();
        if (value != null) for (String c : value.split("[,\\s]+")) if (!c.isBlank()) out.add(c.strip());
        return out;
    }

    static String modsToml(String text) {
        return modsToml(text, List.of());
    }

    private static final Pattern INLINE_OWNER = Pattern.compile("^\\s*[\"']?([A-Za-z0-9_.\\-]+)[\"']?\\s*=\\s*\\[(.*)$");

    /**
     * The inline form {@code [dependencies]  "owner" = [ { modId = "forge", ... }, ... ]} (some jars write it) as the usual
     * {@code [[dependencies.owner]]} tables, which the retargeting below understands.
     */
    static String expandInlineDependencies(String text) {
        String[] lines = text.split("\\R", -1);
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < lines.length) {
            String line = lines[i];
            if (!line.strip().equals("[dependencies]")) {
                out.append(line).append('\n');
                i++;
                continue;
            }
            // the section runs to the next table header at the start of a line
            int j = i + 1;
            while (j < lines.length && !lines[j].strip().startsWith("[")) j++;
            StringBuilder body = new StringBuilder();
            for (int k = i + 1; k < j; k++) body.append(lines[k]).append('\n');
            StringBuilder converted = new StringBuilder();
            boolean ok = true;
            String owner = null;
            for (String l : body.toString().split("\n")) {
                String s = l.strip();
                if (s.isEmpty() || s.startsWith("#")) continue;
                Matcher o = INLINE_OWNER.matcher(l);
                if (owner == null && o.matches()) {
                    owner = o.group(1);
                    s = o.group(2).strip();
                }
                if (owner == null) { ok = false; break; }
                Matcher tables = Pattern.compile("\\{([^{}]*)\\}").matcher(s);
                while (tables.find()) {
                    converted.append("[[dependencies.").append(owner).append("]]\n");
                    for (String kv : splitTopLevel(tables.group(1))) if (!kv.isBlank()) converted.append(kv.strip()).append('\n');
                }
                if (s.contains("]") && !s.contains("{") || s.matches(".*}\\s*,?\\s*\\].*")) owner = null;
            }
            if (ok) {
                out.append(converted);
            } else {
                for (int k = i; k < j; k++) out.append(lines[k]).append('\n'); // not the shape we know: untouched
            }
            i = j;
        }
        return out.toString();
    }

    private static List<String> splitTopLevel(String s) {
        List<String> parts = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        char quote = 0;
        for (char c : s.toCharArray()) {
            if (quote != 0) {
                cur.append(c);
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
                cur.append(c);
            } else if (c == ',') {
                parts.add(cur.toString());
                cur.setLength(0);
            } else cur.append(c);
        }
        parts.add(cur.toString());
        return parts;
    }

    static String modsToml(String text, List<String> mixinConfigs) {
        return modsToml(text, mixinConfigs, null);
    }

    private static final Pattern TOML_PLACEHOLDER = Pattern.compile("\\$\\{([^}]*)}");

    /**
     * A mod's {@code version} as NeoForge's FML takes it ({@code ^\\d+.*}, checked after {@code ${file.jarVersion}} is filled from the manifest's
     * {@code Implementation-Version}). Forge 36 to 47 took any string: {@code "v1.1"}, or a build placeholder left unexpanded ({@code "${version}"}),
     * and FML 4 stops the launch on them. A valid value stays as written; a leading {@code v} goes; anything else gets a {@code 0-} prefix, an empty
     * one {@code 0.0.0-legacy}.
     */
    static String modVersion(String value, String jarVersion) {
        String v = value;
        Matcher ph = TOML_PLACEHOLDER.matcher(v);
        if (ph.find()) {
            // ${file.jarVersion} is FML's own: valid as it stands when the manifest's version is; a build placeholder left unexpanded
            // ("${version}") takes the manifest's version too, which the build usually wrote from the same value
            if (ph.group(1).equals("file.jarVersion") && jarVersion != null && jarVersion.strip().matches("\\d+.*")) return null;
            v = jarVersion == null ? "" : jarVersion;
        }
        v = v.strip();
        if (v.matches("\\d+.*")) return v.equals(value) ? null : v;
        if (v.isEmpty()) return "0.0.0-legacy";
        if (v.matches("[vV]\\d.*")) return v.substring(1);
        return "0-" + v.replaceAll("[^A-Za-z0-9.+_-]", "_");
    }

    /**
     * Forge's TOML parser (night-config) took a one-line string broken over lines ({@code authors="a, b} and a line break before the closing quote), FML 4's does not and rejects the
     * jar ("not a valid mod file"). The line break inside a {@code "..."} string becomes the escape {@code \n}, inside a {@code '...'} string a
     * space; multi-line strings and comments stay as written.
     */
    static String joinBrokenStrings(String text) {
        StringBuilder out = new StringBuilder(text.length());
        char quote = 0;         // the quote of the one-line string we are in
        String multi = null;    // the closing quotes of the multi-line string we are in
        boolean comment = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (multi != null) {
                if (text.startsWith(multi, i)) {
                    out.append(multi);
                    i += 2;
                    multi = null;
                } else {
                    out.append(c);
                }
            } else if (comment) {
                if (c == '\n') comment = false;
                out.append(c);
            } else if (quote != 0) {
                if (c == '\\' && quote == '"' && i + 1 < text.length()) {
                    out.append(c).append(text.charAt(++i));
                } else if (c == quote) {
                    quote = 0;
                    out.append(c);
                } else if (c == '\r') {
                    // dropped: the \n after it says the break
                } else if (c == '\n') {
                    out.append(quote == '"' ? "\\n" : " ");
                } else {
                    out.append(c);
                }
            } else if (c == '#') {
                comment = true;
                out.append(c);
            } else if ((c == '"' || c == '\'') && text.startsWith(String.valueOf(c).repeat(3), i)) {
                multi = String.valueOf(c).repeat(3);
                out.append(multi);
                i += 2;
            } else if (c == '"' || c == '\'') {
                quote = c;
                out.append(c);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    static String modsToml(String text, List<String> mixinConfigs, String jarVersion) {
        text = joinBrokenStrings(text);
        if (text.contains("[dependencies]")) text = expandInlineDependencies(text);
        // Repair dependency table owners for single-mod Forge jars that mistakenly name the owner "examplemod".
        String soleDeclaredModId = soleDeclaredModId(text);
        StringBuilder out = new StringBuilder("# Generated by Legacy Connector from the Forge 1.20.1 mods.toml\n");
        List<String> block = new ArrayList<>();
        boolean inDependency = false;
        boolean multi = false; // inside a ''' or """ string: its lines are text, whatever they look like
        for (String line : text.split("\\R", -1)) {
            boolean wasMulti = multi;
            if ((count(line, "'''") + count(line, "\"\"\"")) % 2 == 1) multi = !multi;
            if (wasMulti) {
                if (inDependency) block.add(line);
                else out.append(line).append('\n');
                continue;
            }
            String t = line.strip();
            if (t.startsWith("[")) {
                flushDependency(out, block, inDependency);
                block.clear();
                inDependency = t.startsWith("[[dependencies.");
                String header = line;
                if (inDependency && soleDeclaredModId != null) {
                    Matcher dependencyHeader = Pattern.compile("^(\\s*)\\[\\[dependencies\\.[^\\]]+\\]\\](\\s*(?:#.*)?)$").matcher(line);
                    if (dependencyHeader.matches()) {
                        header = dependencyHeader.group(1) + "[[dependencies." + soleDeclaredModId + "]]" + dependencyHeader.group(2);
                    }
                }
                out.append(inDependency ? "" : header).append(inDependency ? "" : "\n");
                if (inDependency) block.add(header);
                continue;
            }
            if (inDependency) {
                block.add(line);
                continue;
            }
            Matcher m = KEY_LINE.matcher(line);
            if (m.matches() && m.group(2).equals("displayTest")) continue; // removed in NeoForge
            if (m.matches() && m.group(2).equals("loaderVersion")) {
                out.append(m.group(1)).append("loaderVersion").append(m.group(3)).append("\"[1,)\"\n");
                continue;
            }
            if (m.matches() && m.group(2).equals("version")) {
                Matcher quoted = Pattern.compile("^([\"'])(.*?)\\1\\s*(#.*)?$").matcher(m.group(4).strip());
                String fixed = quoted.matches() ? modVersion(quoted.group(2), jarVersion) : null;
                if (fixed != null) {
                    out.append(m.group(1)).append("version").append(m.group(3)).append('"').append(fixed.replace("\\", "\\\\").replace("\"", "\\\""))
                            .append("\" # made valid for NeoForge by Legacy Connector (was ").append(quoted.group(2)).append(")\n");
                    continue;
                }
            }
            out.append(line).append('\n');
        }
        flushDependency(out, block, inDependency);
        // NeoForge refuses a mod file without a top-level license ("Missing license"); Forge 1.13-1.20 templates left in older jars often had none
        if (!Pattern.compile("(?m)^\\s*license\\s*=").matcher(topLevel(text)).find()) {
            int firstTable = out.indexOf("\n[");
            String license = "license=\"All rights reserved\" # not declared by the mod; added by Legacy Connector\n";
            if (firstTable < 0) out.append(license);
            else out.insert(firstTable + 1, license);
        }
        // a Forge mods.toml may already declare its [[mixins]] (NeoForge reads the table too): a second entry fails with "Decoration with key 'fabric-modId' already exists"
        Set<String> declared = new HashSet<>();
        Matcher declaredMixins = Pattern.compile("\\[\\[mixins\\]\\][^\\[]*?config\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.DOTALL).matcher(text);
        while (declaredMixins.find()) declared.add(declaredMixins.group(1));
        for (String config : mixinConfigs) {
            if (!declared.contains(config)) out.append("\n[[mixins]]\nconfig=\"").append(config).append("\"\n");
        }
        return out.toString();
    }

    /** The part of a toml before its first table header (its top-level keys). */
    private static String topLevel(String text) {
        Matcher m = Pattern.compile("(?m)^\\s*\\[").matcher(text);
        return m.find() ? text.substring(0, m.start()) : text;
    }

    private static String soleDeclaredModId(String text) {
        List<String> ids = new ArrayList<>();
        boolean inMod = false;
        boolean multi = false;
        for (String line : text.split("\\R", -1)) {
            boolean wasMulti = multi;
            if ((count(line, "'''") + count(line, "\"\"\"")) % 2 == 1) multi = !multi;
            if (wasMulti) continue;
            String t = line.strip();
            if (t.startsWith("[")) {
                inMod = t.replaceFirst("#.*$", "").replace(" ", "").equals("[[mods]]");   // a comment may follow the header
                continue;
            }
            if (!inMod) continue;
            Matcher m = KEY_LINE.matcher(line);
            if (m.matches() && m.group(2).equals("modId")) {
                String id = m.group(4).trim().replaceAll("^[\\\"']|[\\\"']\\s*(#.*)?$", "");
                if (!id.isBlank()) ids.add(id);
            }
        }
        return ids.size() == 1 ? ids.get(0) : null;
    }

    private static int count(String s, String what) {
        int n = 0;
        for (int i = s.indexOf(what); i >= 0; i = s.indexOf(what, i + what.length())) n++;
        return n;
    }

    private static void flushDependency(StringBuilder out, List<String> block, boolean inDependency) {
        if (!inDependency || block.isEmpty()) return;
        String modId = null;
        for (String l : block) {
            Matcher m = KEY_LINE.matcher(l);
            if (m.matches() && m.group(2).equals("modId")) modId = m.group(4).replaceAll("^[\"']|[\"']\\s*(#.*)?$", "");
        }
        boolean wroteType = false;
        boolean hasType = block.stream().anyMatch(l -> {
            Matcher k = KEY_LINE.matcher(l);
            return k.matches() && k.group(2).equals("type");
        });
        for (String l : block) {
            Matcher m = KEY_LINE.matcher(l);
            if (!m.matches()) {
                out.append(l).append('\n');
                continue;
            }
            String key = m.group(2);
            if (key.equals("modId") && "forge".equals(modId)) out.append(m.group(1)).append("modId").append(m.group(3)).append("\"neoforge\"\n");
            else if (key.equals("versionRange") && "forge".equals(modId)) out.append(m.group(1)).append("versionRange").append(m.group(3)).append("\"[21.1,)\"\n");
            else if (key.equals("versionRange") && "minecraft".equals(modId)) out.append(m.group(1)).append("versionRange").append(m.group(3)).append("\"[1.21.1,1.22)\"\n");
            // other mods' 1.20.1 ranges ([1.20.1-x,1.21)) would reject their 1.21.1 versions: the dependency is kept, the range opened. "*" (a Maven
            // version without brackets: every version) and not "[0,)", which rejects pre-release versions such as 0.0.0-beta.1.4
            else if (key.equals("versionRange") && modId != null && !"minecraft".equals(modId) && !"forge".equals(modId)) out.append(m.group(1)).append("versionRange").append(m.group(3)).append("\"*\"\n");
            else if (key.equals("mandatory") && hasType) continue; // both keys in one table: the file's own type stays (a second one is a TOML error)
            else if (key.equals("mandatory")) {
                out.append(m.group(1)).append("type").append(m.group(3)).append(m.group(4).strip().startsWith("true") ? "\"required\"" : "\"optional\"").append('\n');
                wroteType = true;
            } else out.append(l).append('\n');
        }
        if (!wroteType && block.stream().noneMatch(l -> l.strip().startsWith("type"))) out.append("type=\"required\"\n");
    }

    private static final Pattern AT_LINE = Pattern.compile("^(\\s*(?:public|protected|private|default)(?:[-+]f)?\\s+\\S+\\s+)([mf]_\\d+_)(.*)$");

    /** Forge access transformer: SRG member names to Mojang names (class names and descriptors are the same). */
    String accessTransformer(String text) {
        StringBuilder out = new StringBuilder();
        for (String line : text.split("\\R", -1)) {
            Matcher m = AT_LINE.matcher(line);
            if (m.matches() && srg.containsKey(m.group(2))) line = m.group(1) + srg.get(m.group(2)) + m.group(3);
            if (olderSource()) line = renamedAtMember(line);
            String redirected = getterRedirectedField(line);
            if (redirected != null) {
                // the line would make the field non-private, and NeoForge's field-to-getter coremod then refuses the whole class (Biome fails to load and the
                // game with it); the mod's reads of the field are rewritten to the getter instead (mc-calls.tsv $get$ rows)
                AT_LOG.info("Dropped access transformer line for a field NeoForge replaces with a getter: {}", redirected);
                out.append("# dropped (NeoForge replaces this field with a getter): ").append(line.strip()).append('\n');
                continue;
            }
            String gone = removedMember(line);
            if (gone != null) {
                AT_LOG.info("Dropped access transformer line for a member 1.21.1 no longer has: {}", gone);
                out.append("# dropped (no such member in 1.21.1): ").append(line.strip()).append('\n');
                continue;
            }
            out.append(line).append('\n');
        }
        return out.toString();
    }

    /**
     * Fields that NeoForge 1.21.1's coremod (ReplaceFieldWithGetterAccess) turns into getter calls inside their own class. The coremod requires them to stay
     * private, so no access transformer may open them.
     */
    static final java.util.Set<String> GETTER_REDIRECTED_FIELDS = java.util.Set.of(
            "net/minecraft/world/level/biome/Biome.climateSettings",
            "net/minecraft/world/level/biome/Biome.specialEffects",
            "net/minecraft/world/level/levelgen/structure/Structure.settings",
            "net/minecraft/world/level/block/FlowerPotBlock.potted");

    /**
     * Removes the lines that would open one of {@link #GETTER_REDIRECTED_FIELDS} from generated access transformer lines (the private members a jar's code
     * uses): opening one makes NeoForge refuse the whole class, for every mod. Returns the fields kept private.
     */
    static java.util.List<String> dropGetterRedirected(java.util.Set<String> lines) {
        java.util.List<String> kept = new java.util.ArrayList<>();
        for (var it = lines.iterator(); it.hasNext(); ) {
            String field = getterRedirectedField(it.next());
            if (field == null) continue;
            it.remove();
            if (!kept.contains(field)) kept.add(field);
        }
        return kept;
    }

    /** "class.field" of an access transformer line naming one of {@link #GETTER_REDIRECTED_FIELDS}, else null. */
    static String getterRedirectedField(String line) {
        Matcher m = AT_MEMBER.matcher(line);
        if (!m.matches()) return null;
        String key = m.group(1).replace('.', '/') + "." + m.group(2);
        return GETTER_REDIRECTED_FIELDS.contains(key) ? key : null;
    }

    private static final Pattern AT_RENAMABLE = Pattern.compile("^(\\s*(?:public|protected|private|default)(?:[-+]f)?\\s+)([\\w.$]+)(\\s+)([^\\s#(]+)(\\([^\\s#]*)?(.*)$");

    /**
     * An access transformer line of an older source (1.18.2, 1.19.2) in 1.21.1 names: the class and member renames of the forward stages, as the jar's
     * bytecode gets them. Without them a line opening 1.18.2's {@code WorldGenRegion.structureFeatureManager} (1.19: {@code structureManager}) named
     * nothing, was dropped, and the mod's direct read of the field, private again, had to be removed (ATM7 run 103). A method keeps its descriptor.
     */
    String renamedAtMember(String line) {
        Matcher m = AT_RENAMABLE.matcher(line);
        if (!m.matches()) return line;
        String owner = mapClass(m.group(2).replace('.', '/'));
        String name = m.group(4);
        String desc = m.group(5);
        String renamed = tables().renamedMember(owner, name, desc == null ? ":*" : desc);
        return m.group(1) + owner.replace('/', '.') + m.group(3) + renamed + (desc == null ? "" : desc) + m.group(6);
    }

    private static final org.slf4j.Logger AT_LOG = org.slf4j.LoggerFactory.getLogger("Legacy Connector");

    private static final Pattern AT_MEMBER = Pattern.compile("^\\s*(?:public|protected|private|default)(?:[-+]f)?\\s+([\\w.$]+)\\s+([^\\s#]+)\\s*(?:#.*)?$");

    /**
     * "class.member" of an access transformer line naming a member that the 1.21.1 class (known to the member index) does not declare, else null.
     * A line for a member the host lacks cannot be applied (NeoForge refuses it), and the mod's code that needed it cannot work either; the
     * code's own references are reported separately. Wildcards, class lines and classes the index does not know are kept.
     */
    static String removedMember(String line) {
        Matcher m = AT_MEMBER.matcher(line);
        if (!m.matches()) return null;
        String owner = m.group(1).replace('.', '/');
        String member = m.group(2);
        if (member.equals("*") || member.equals("*()") || member.startsWith("<")) return null;
        McMembers1201.Members known = McMembers1201.get(owner);
        if (known == null) return null;
        int paren = member.indexOf('(');
        boolean present;
        if (paren >= 0) present = known.methods().contains(member);
        else present = known.fields().stream().anyMatch(f -> f.startsWith(member + ":"));
        return present ? null : m.group(1) + "." + member;
    }

    private static boolean looksLikeMixinConfig(byte[] data) {
        if (data.length > 200_000) return false;
        String s = new String(data, StandardCharsets.UTF_8);
        return s.contains("\"package\"") && (s.contains("\"refmap\"") || s.contains("\"mixins\"") || s.contains("\"client\"") || s.contains("\"server\""));
    }

    /** Mixin refmaps translate Mojang names to SRG for production; 1.21.1 runs with Mojang names, which the annotations already use. */
    static String stripRefmap(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            root.remove("refmap");
            return root.toString();
        } catch (RuntimeException e) {
            return json.replaceAll("\"refmap\"\\s*:\\s*\"[^\"]*\"\\s*,?", "");
        }
    }
}
