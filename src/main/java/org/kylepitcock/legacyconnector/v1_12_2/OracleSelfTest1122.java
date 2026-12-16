package org.kylepitcock.legacyconnector.v1_12_2;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Differential test of the 1.12.2 shim's vanilla objects against the real 1.12.2 classes (part "oracle"), the counterpart of the 1.7.10
 * OracleSelfTest. The oracle jar (tools/dev/oracle/build_oracle_1122.sh) carries 1.12.2's own block, item and tile entity classes, translated
 * by the loader like any 1.12.2 mod and registered by 1.12.2's own registration code ({@code lcoracle1122.Registry}); each answers the same
 * questions as the shim's object of the same name, per block state (legacy metadata), with the same arguments, in the same world. Every
 * difference is logged as {@code ORACLE MISMATCH <kind> <name> <query>: 1.12.2=.. shim=..}; intended differences are listed in
 * {@code legacyconnector/oracle-allow-1122.txt}. Without the oracle jar the test logs that it was skipped.
 */
public final class OracleSelfTest1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Oracle1122");
    private static final int START_TICK = 40;
    private static ClassLoader loader;
    private static int ticks;
    private static boolean done;

    private OracleSelfTest1122() {}

    public static void register() {
        if (!org.kylepitcock.legacyconnector.core.flags.SelfTests.on("oracle")) return;
        loader = Thread.currentThread().getContextClassLoader();
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (done || ++ticks < START_TICK) return;
            done = true;
            try {
                run(e.getServer());
            } catch (Throwable t) {
                LOG.error("ORACLE SELF TEST 1.12.2 failed", t);
            }
        });
    }

    // ------------------------------------------------------------------ comparison

    private record Mismatch(String line, boolean allowed) {}

    private static final List<Mismatch> MISMATCHES = new ArrayList<>();
    private static List<Pattern> allow;
    private static int compared;
    /** Oracle objects to their registry names (they are not in the game's registries). */
    private static final Map<Object, String> ORACLE_NAMES = new IdentityHashMap<>();
    private static Object oracleSelf, shimSelf, oracleSelfItem, shimSelfItem;
    private static BlockPos at;

    private static void check(String kind, String name, String query, Supplier<Object> oracle, Supplier<Object> shim) {
        String a = value(oracle, true, query), b = value(shim, false, query);
        compared++;
        if (a.equals(b)) return;
        mismatch(kind + " " + name + " " + query + ": 1.12.2=" + a + " shim=" + b);
    }

    private static void mismatch(String line) {
        boolean allowed = false;
        for (Pattern p : allow) {
            if (p.matcher(line).find()) {
                allowed = true;
                break;
            }
        }
        MISMATCHES.add(new Mismatch(line, allowed));
    }

    private static String value(Supplier<Object> s, boolean oracle, String query) {
        try {
            return norm(s.get(), oracle);
        } catch (Throwable t) {
            Throwable c = t instanceof InvocationTargetException ite && ite.getCause() != null ? ite.getCause() : t;
            // the first stack per query and exception goes to oracle-throws-1122.txt (an oracle defect or a shim one: the trace says which)
            String key = (oracle ? "1.12.2 " : "shim ") + query.replaceAll("#.*", "") + " " + c.getClass().getSimpleName();
            if (!THROWS.containsKey(key)) {
                var sw = new java.io.StringWriter();
                c.printStackTrace(new java.io.PrintWriter(sw));
                String[] lines = sw.toString().split("\\R");
                THROWS.put(key, (oracleSelf == null ? "" : ORACLE_NAMES.getOrDefault(oracleSelf, "?") + " " + query + "\n")
                        + String.join("\n", java.util.Arrays.copyOf(lines, Math.min(lines.length, 25))));
            }
            return "THROWS " + c.getClass().getSimpleName();
        }
    }

    /** First stack trace per query and exception. */
    private static final Map<String, String> THROWS = new TreeMap<>();

    private static String norm(Object v, boolean oracle) {
        if (v == null) return "null";
        if (v == (oracle ? oracleSelf : shimSelf)) return "<self>";
        // the oracle's own item for the block, or the game's
        if (v instanceof Item && v != legacyconnector.v1_12_2.net.minecraft.init.Items.AIR
                && (v == oracleSelfItem && oracleSelfItem != null || v == shimSelfItem && shimSelfItem != null)) {
            return "<item of self>";
        }
        if (v instanceof Block b) return "block:" + blockName(b);
        if (v instanceof Item i) return "item:" + itemName(i);
        if (v instanceof ItemStack s) return s.isEmpty() ? "empty" : norm(s.getItem(), oracle) + "x" + s.getCount() + "@" + s.getMetadata();
        if (v instanceof IBlockState st) return stateText(st);
        if (v instanceof legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB bb) {
            return String.format(java.util.Locale.ROOT, "[%.3f %.3f %.3f %.3f %.3f %.3f]", bb.minX, bb.minY, bb.minZ, bb.maxX, bb.maxY, bb.maxZ);
        }
        if (v instanceof Float || v instanceof Double) return String.format(java.util.Locale.ROOT, "%.4f", ((Number) v).doubleValue());
        if (v instanceof legacyconnector.v1_12_2.net.minecraft.block.material.Material m) return "material:" + staticName(legacyconnector.v1_12_2.net.minecraft.block.material.Material.class, m);
        if (v instanceof legacyconnector.v1_12_2.net.minecraft.block.material.MapColor c) return "mapColor:" + c.colorIndex;
        if (v instanceof legacyconnector.v1_12_2.net.minecraft.block.SoundType st) return "sound:" + staticName(legacyconnector.v1_12_2.net.minecraft.block.SoundType.class, st);
        if (v instanceof legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs t) return "tab:" + t.getTabLabel();
        if (v instanceof Enum<?> e) return e.name();
        if (v instanceof int[] arr) return java.util.Arrays.toString(arr);
        if (v instanceof com.google.common.collect.Multimap<?, ?> mm) {
            List<String> parts = new ArrayList<>();
            for (var e : mm.entries()) {
                Object mod = e.getValue();
                String m = mod instanceof legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier am
                        ? String.format(java.util.Locale.ROOT, "%.4f/%d", am.getAmount(), am.getOperation()) : String.valueOf(mod);
                parts.add(e.getKey() + "=" + m);
            }
            java.util.Collections.sort(parts);
            return parts.toString();
        }
        if (v instanceof java.util.Set<?> set) {
            List<String> parts = new ArrayList<>();
            for (Object o : set) parts.add(norm(o, oracle));
            java.util.Collections.sort(parts);
            return parts.toString();
        }
        if (v instanceof List<?> l) {
            StringBuilder sb = new StringBuilder("[");
            for (Object o : l) sb.append(sb.length() > 1 ? ", " : "").append(norm(o, oracle));
            return sb.append("]").toString();
        }
        return String.valueOf(v);
    }

    /** A state as its properties by name ({facing=north,half=top}): the oracle's properties are its own objects, so names and values count. */
    private static String stateText(IBlockState st) {
        Map<String, String> props = new TreeMap<>();
        for (var e : st.getProperties().entrySet()) props.put(e.getKey().getName(), valueText(e.getValue()));
        StringBuilder sb = new StringBuilder("{");
        props.forEach((k, val) -> sb.append(sb.length() > 1 ? "," : "").append(k).append('=').append(val));
        return sb.append('}').toString();
    }

    private static String valueText(Object v) {
        if (v instanceof legacyconnector.v1_12_2.net.minecraft.util.IStringSerializable s) return s.getName();
        if (v instanceof Enum<?> e) return e.name().toLowerCase(java.util.Locale.ROOT);
        return String.valueOf(v);
    }

    private static final Map<Class<?>, Map<Object, String>> STATIC_NAMES = new HashMap<>();

    /** The public static field of {@code owner} holding {@code value} (SoundType.WOOD, Material.ROCK), else the class's simple name. */
    private static String staticName(Class<?> owner, Object value) {
        Map<Object, String> names = STATIC_NAMES.computeIfAbsent(owner, k -> {
            Map<Object, String> m = new IdentityHashMap<>();
            for (var f : k.getFields()) {
                if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                try {
                    Object o = f.get(null);
                    if (o != null) m.putIfAbsent(o, f.getName());
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                    // skip
                }
            }
            return m;
        });
        return names.getOrDefault(value, value.getClass().getSimpleName());
    }

    private static String blockName(Block b) {
        String o = ORACLE_NAMES.get(b);
        if (o != null) return o;
        var n = Block.REGISTRY.getNameForObject(b);
        return n != null ? n.toString() : b.getClass().getSimpleName();
    }

    private static String itemName(Item i) {
        String o = ORACLE_NAMES.get(i);
        if (o != null) return o;
        var n = Item.REGISTRY.getNameForObject(i);
        return n != null ? n.toString() : i.getClass().getSimpleName();
    }

    private static Object field(Object o, String name) {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try {
                var f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(o);
            } catch (NoSuchFieldException e) {
                // up
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("no field " + name);
    }

    /** Calls a no-argument method (a protected one: Block.canSilkHarvest) the way the object's class answers it. */
    private static Object call(Object o, String name) {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try {
                var m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m.invoke(o);
            } catch (NoSuchMethodException e) {
                // up
            } catch (InvocationTargetException e) {
                throw e.getCause() instanceof RuntimeException r ? r : new IllegalStateException(e.getCause());
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("no method " + name);
    }

    // ------------------------------------------------------------------ the run

    @SuppressWarnings("unchecked")
    private static void run(MinecraftServer server) throws Exception {
        Class<?> registry;
        try {
            registry = Class.forName("lcoracle1122.Registry", true, loader);
        } catch (ClassNotFoundException e) {
            LOG.info("ORACLE SELF TEST 1.12.2 skipped: no oracle jar (tools/dev/oracle/build_oracle_1122.sh) in mods/1.12.2");
            return;
        }
        allow = new ArrayList<>();
        try (var in = OracleSelfTest1122.class.getResourceAsStream("/legacyconnector/oracle-allow-1122.txt")) {
            if (in != null) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                    line = line.strip();
                    if (!line.isEmpty() && !line.startsWith("#")) allow.add(Pattern.compile(line));
                }
            }
        }
        registry.getMethod("run").invoke(null);
        var blocks = (OracleRegistry1122.Store) registry.getField("blocks").get(null);
        var items = (OracleRegistry1122.Store) registry.getField("items").get(null);
        blocks.byName.forEach((k, v) -> ORACLE_NAMES.put(v, k));
        items.byName.forEach((k, v) -> ORACLE_NAMES.putIfAbsent(v, k));
        LOG.info("ORACLE 1.12.2: 1.12.2's registration made {} blocks and {} items", blocks.byName.size(), items.byName.size());

        ServerLevel level = server.overworld();
        World world = org.kylepitcock.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        var spawn = level.getSharedSpawnPos();
        at = new BlockPos(spawn.getX(), level.getMaxBuildHeight() - 40, spawn.getZ());

        int blockCount = 0, itemCount = 0;
        for (var e : blocks.byName.entrySet()) {
            if (!(e.getValue() instanceof Block oracle)) continue;
            Block shim = Block.getBlockFromName(e.getKey());
            if (shim == null || shim == legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR && !e.getKey().equals("minecraft:air")) {
                mismatch("block " + e.getKey() + " missing in the shim");
                continue;
            }
            blockCount++;
            try {
                compareBlock(e.getKey(), oracle, shim, world);
            } catch (RuntimeException | LinkageError ex) {
                mismatch("block " + e.getKey() + " comparison aborted: " + ex);
            }
        }
        for (var e : items.byName.entrySet()) {
            if (!(e.getValue() instanceof Item oracle)) continue;
            Item shim = Item.getByNameOrId(e.getKey());
            if (shim == null || shim == legacyconnector.v1_12_2.net.minecraft.init.Items.AIR && !e.getKey().equals("minecraft:air")) {
                mismatch("item " + e.getKey() + " missing in the shim");
                continue;
            }
            itemCount++;
            try {
                compareItem(e.getKey(), oracle, shim);
            } catch (RuntimeException | LinkageError ex) {
                mismatch("item " + e.getKey() + " comparison aborted: " + ex);
            }
        }
        int tileCount = compareTiles(world);
        writeTable(server, blocks, items, world);

        int allowed = 0;
        StringBuilder report = new StringBuilder();
        for (Mismatch m : MISMATCHES) {
            if (m.allowed) allowed++;
            report.append(m.allowed ? "ALLOWED " : "").append(m.line).append('\n');
        }
        int shown = 0;
        for (Mismatch m : MISMATCHES) {
            if (m.allowed) continue;
            if (shown++ < 500) LOG.info("ORACLE MISMATCH {}", m.line);
        }
        try {
            Files.writeString(server.getServerDirectory().resolve("oracle-report-1122.txt"), report.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.warn("oracle report not written: {}", e.toString());
        }
        try {
            StringBuilder t = new StringBuilder();
            THROWS.forEach((key, trace) -> t.append("== ").append(key).append('\n').append(trace).append("\n\n"));
            Files.writeString(server.getServerDirectory().resolve("oracle-throws-1122.txt"), t.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.warn("oracle throws not written: {}", e.toString());
        }
        LOG.info("ORACLE SELF TEST 1.12.2: {} blocks, {} items, {} tile entities, {} answers compared; {} mismatches ({} allowed); report oracle-report-1122.txt",
                blockCount, itemCount, tileCount, compared, MISMATCHES.size() - allowed, allowed);
    }

    private static Random R() {
        return new Random(1234L);
    }

    /** The metadata 1.12.2 kept for the block: those whose state saves back as the same metadata (getMetaFromState(getStateFromMeta(m)) == m). */
    private static List<Integer> validMetas(Block b) {
        List<Integer> out = new ArrayList<>();
        for (int m = 0; m < 16; m++) {
            try {
                IBlockState st = b.getStateFromMeta(m);
                if (st != null && b.getMetaFromState(st) == m) out.add(m);
            } catch (RuntimeException | LinkageError ignored) {
                // not a metadata of the block
            }
        }
        if (out.isEmpty()) out.add(0);
        return out;
    }

    /**
     * The world as the oracle block sees it: its own state at the scratch position (the shim's block stands there in the real world, and
     * 1.12.2's code reads its own properties from the state it finds), everything else the real world.
     */
    private static IBlockAccess oracleView(World world, IBlockState own) {
        return (IBlockAccess) java.lang.reflect.Proxy.newProxyInstance(IBlockAccess.class.getClassLoader(), new Class<?>[] {IBlockAccess.class}, (proxy, method, args) -> {
            if (method.getName().equals("getBlockState") && args != null && args.length == 1 && at.equals(args[0])) return own;
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> "oracle view of " + world;
                };
            }
            try {
                return method.invoke(world, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        });
    }

    private static void compareBlock(String name, Block o, Block s, World world) {
        oracleSelf = o;
        shimSelf = s;
        oracleSelfItem = OracleRegistry1122.itemOf(o);
        shimSelfItem = Item.getItemFromBlock(s);
        String k = "block";
        check(k, name, "getRenderLayer", o::getRenderLayer, s::getRenderLayer);
        check(k, name, "getOffsetType", o::getOffsetType, s::getOffsetType);
        check(k, name, "isCollidable", o::isCollidable, s::isCollidable);
        check(k, name, "getTickRandomly", o::getTickRandomly, s::getTickRandomly);
        check(k, name, "requiresUpdates", o::requiresUpdates, s::requiresUpdates);
        check(k, name, "getEnableStats", o::getEnableStats, s::getEnableStats);
        check(k, name, "canSpawnInBlock", o::canSpawnInBlock, s::canSpawnInBlock);
        check(k, name, "canSilkHarvest", () -> call(o, "canSilkHarvest"), () -> call(s, "canSilkHarvest"));
        check(k, name, "getExplosionResistance", () -> o.getExplosionResistance((legacyconnector.v1_12_2.net.minecraft.entity.Entity) null),
                () -> s.getExplosionResistance((legacyconnector.v1_12_2.net.minecraft.entity.Entity) null));
        check(k, name, "getUnlocalizedName", o::getUnlocalizedName, s::getUnlocalizedName);
        check(k, name, "getCreativeTab", o::getCreativeTab, s::getCreativeTab);
        check(k, name, "getSoundType", o::getSoundType, s::getSoundType);
        check(k, name, "blockHardness", () -> field(o, "blockHardness"), () -> field(s, "blockHardness"));
        check(k, name, "slipperiness", () -> field(o, "slipperiness"), () -> field(s, "slipperiness"));
        check(k, name, "quantityDropped", () -> o.quantityDropped(R()), () -> s.quantityDropped(R()));
        check(k, name, "defaultState", o::getDefaultState, s::getDefaultState);

        List<Integer> metas = validMetas(o);
        check(k, name, "metadata", () -> metas, () -> validMetas(s));
        for (int meta : metas) {
            final int m = meta;
            String q = "#" + m;
            IBlockState os, ss;
            try {
                os = o.getStateFromMeta(m);
            } catch (RuntimeException | LinkageError e) {
                mismatch("block " + name + " getStateFromMeta" + q + ": 1.12.2=THROWS " + e.getClass().getSimpleName() + " shim=-");
                continue;
            }
            try {
                ss = s.getStateFromMeta(m);
            } catch (RuntimeException | LinkageError e) {
                mismatch("block " + name + " getStateFromMeta" + q + ": 1.12.2=" + stateText(os) + " shim=THROWS " + e.getClass().getSimpleName());
                continue;
            }
            check(k, name, "state" + q, () -> os, () -> ss);
            check(k, name, "getMetaFromState" + q, () -> o.getMetaFromState(os), () -> s.getMetaFromState(ss));
            check(k, name, "isOpaqueCube" + q, () -> o.isOpaqueCube(os), () -> s.isOpaqueCube(ss));
            check(k, name, "isFullCube" + q, () -> o.isFullCube(os), () -> s.isFullCube(ss));
            check(k, name, "isFullBlock" + q, () -> o.isFullBlock(os), () -> s.isFullBlock(ss));
            check(k, name, "isNormalCube" + q, () -> o.isNormalCube(os), () -> s.isNormalCube(ss));
            check(k, name, "isBlockNormalCube" + q, () -> o.isBlockNormalCube(os), () -> s.isBlockNormalCube(ss));
            check(k, name, "isTopSolid" + q, () -> o.isTopSolid(os), () -> s.isTopSolid(ss));
            check(k, name, "isTranslucent" + q, () -> o.isTranslucent(os), () -> s.isTranslucent(ss));
            check(k, name, "causesSuffocation" + q, () -> o.causesSuffocation(os), () -> s.causesSuffocation(ss));
            check(k, name, "getRenderType" + q, () -> o.getRenderType(os), () -> s.getRenderType(ss));
            check(k, name, "getLightValue" + q, () -> o.getLightValue(os), () -> s.getLightValue(ss));
            check(k, name, "getLightOpacity" + q, () -> o.getLightOpacity(os), () -> s.getLightOpacity(ss));
            check(k, name, "getUseNeighborBrightness" + q, () -> o.getUseNeighborBrightness(os), () -> s.getUseNeighborBrightness(ss));
            check(k, name, "getMaterial" + q, () -> o.getMaterial(os), () -> s.getMaterial(ss));
            // the state's own answer: 1.12's IBlockState.getMaterial asked the block (the shim's state read the material field: fences were ROCK)
            check(k, name, "stateMaterial" + q, os::getMaterial, ss::getMaterial);
            // what a structure piece places (StructureComponent.setBlockState turns every state): the metadata of the turned state
            for (var r : legacyconnector.v1_12_2.net.minecraft.util.Rotation.values()) {
                if (r == legacyconnector.v1_12_2.net.minecraft.util.Rotation.NONE) continue;
                check(k, name, "withRotation/" + r.name().toLowerCase(java.util.Locale.ROOT) + q,
                        () -> o.getMetaFromState(o.withRotation(os, r)), () -> s.getMetaFromState(s.withRotation(ss, r)));
            }
            for (var mi : legacyconnector.v1_12_2.net.minecraft.util.Mirror.values()) {
                if (mi == legacyconnector.v1_12_2.net.minecraft.util.Mirror.NONE) continue;
                check(k, name, "withMirror/" + mi.name().toLowerCase(java.util.Locale.ROOT) + q,
                        () -> o.getMetaFromState(o.withMirror(os, mi)), () -> s.getMetaFromState(s.withMirror(ss, mi)));
            }
            check(k, name, "getPushReaction" + q, () -> o.getPushReaction(os), () -> s.getPushReaction(ss));
            check(k, name, "canProvidePower" + q, () -> o.canProvidePower(os), () -> s.canProvidePower(ss));
            check(k, name, "hasComparatorInputOverride" + q, () -> o.hasComparatorInputOverride(os), () -> s.hasComparatorInputOverride(ss));
            check(k, name, "hasTileEntity" + q, () -> o.hasTileEntity(os), () -> s.hasTileEntity(ss));
            check(k, name, "canCollideCheck" + q, () -> o.canCollideCheck(os, false), () -> s.canCollideCheck(ss, false));
            check(k, name, "getAmbientOcclusionLightValue" + q, () -> o.getAmbientOcclusionLightValue(os), () -> s.getAmbientOcclusionLightValue(ss));
            check(k, name, "damageDropped" + q, () -> o.damageDropped(os), () -> s.damageDropped(ss));
            check(k, name, "getItemDropped" + q, () -> oracleDropped(o, os, R()), () -> s.getItemDropped(ss, R(), 0));
            check(k, name, "quantityDropped" + q, () -> o.quantityDropped(os, 0, R()), () -> s.quantityDropped(ss, 0, R()));
            check(k, name, "getMapColor" + q, () -> o.getMapColor(os, null, at), () -> s.getMapColor(ss, null, at));
            compareInWorld(name, q, o, s, os, ss, world);
        }
        // placement over stone at an empty position
        try {
            world.setBlockState(at.down(), legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState(), 2);
            check(k, name, "canPlaceBlockAt", () -> o.canPlaceBlockAt(world, at), () -> s.canPlaceBlockAt(world, at));
        } finally {
            clear(world);
        }
    }

    /** The queries 1.12.2 asked with a world: the shim's state stands at the scratch position over stone, air around. */
    private static void compareInWorld(String name, String q, Block o, Block s, IBlockState os, IBlockState ss, World world) {
        String k = "block";
        try {
            world.setBlockState(at.down(), legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState(), 2);
            world.setBlockState(at, ss, 2);
        } catch (RuntimeException | LinkageError e) {
            clear(world);
            return;
        }
        try {
            IBlockState placed = world.getBlockState(at);
            if (placed == null || placed.getBlock() != s || s.getMetaFromState(placed) != s.getMetaFromState(ss)) {
                mismatch("block " + name + " not placeable in the test world" + q + ": placed " + (placed == null ? "null" : blockName(placed.getBlock()) + stateText(placed)));
                return;
            }
            IBlockAccess ov = oracleView(world, os);
            check(k, name, "getActualState" + q, () -> o.getActualState(os, ov, at), () -> s.getActualState(placed, world, at));
            check(k, name, "getBoundingBox" + q, () -> o.getBoundingBox(os, ov, at), () -> s.getBoundingBox(placed, world, at));
            check(k, name, "getCollisionBoundingBox" + q, () -> o.getCollisionBoundingBox(os, ov, at), () -> s.getCollisionBoundingBox(placed, world, at));
            check(k, name, "isReplaceable" + q, () -> o.isReplaceable(ov, at), () -> s.isReplaceable(world, at));
            check(k, name, "isPassable" + q, () -> o.isPassable(ov, at), () -> s.isPassable(world, at));
            check(k, name, "getBlockHardness" + q, () -> o.getBlockHardness(os, world, at), () -> s.getBlockHardness(placed, world, at));
            check(k, name, "comparator" + q, () -> o.getComparatorInputOverride(os, world, at), () -> s.getComparatorInputOverride(placed, world, at));
            check(k, name, "getMapColorAt" + q, () -> o.getMapColor(os, ov, at), () -> s.getMapColor(placed, world, at));
            check(k, name, "isLadder" + q, () -> o.isLadder(os, ov, at, null), () -> s.isLadder(placed, world, at, null));
            // every collision box (stairs, fences, cauldrons and hoppers have several), from the actual state
            var mask = new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(at.getX() - 1, at.getY() - 1, at.getZ() - 1, at.getX() + 2, at.getY() + 2, at.getZ() + 2);
            check(k, name, "collisionBoxes" + q, () -> {
                List<legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB> boxes = new ArrayList<>();
                o.addCollisionBoxToList(o.getActualState(os, ov, at), world, at, mask, boxes, null, true);
                return boxes;
            }, () -> {
                List<legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB> boxes = new ArrayList<>();
                s.addCollisionBoxToList(placed, world, at, mask, boxes, null, false);
                return boxes;
            });
            for (EnumFacing f : EnumFacing.values()) {
                String side = q + "/" + f.name().toLowerCase(java.util.Locale.ROOT);
                // what an item placing the block against that face asks (logs take the axis, stairs and ladders the facing)
                check(k, name, "getStateForPlacement" + side, () -> o.getMetaFromState(o.getStateForPlacement(world, at, f, 0.5F, 0.5F, 0.5F, o.getMetaFromState(os), null)),
                        () -> s.getMetaFromState(s.getStateForPlacement(world, at, f, 0.5F, 0.5F, 0.5F, s.getMetaFromState(ss), null)));
                check(k, name, "canConnectRedstone" + side, () -> o.canConnectRedstone(os, ov, at, f), () -> s.canConnectRedstone(placed, world, at, f));
            }
            for (EnumFacing f : EnumFacing.values()) {
                String side = q + "/" + f.name().toLowerCase(java.util.Locale.ROOT);
                check(k, name, "getBlockFaceShape" + side, () -> o.getBlockFaceShape(ov, os, at, f), () -> s.getBlockFaceShape(world, placed, at, f));
                check(k, name, "isSideSolid" + side, () -> o.isSideSolid(os, ov, at, f), () -> s.isSideSolid(placed, world, at, f));
                check(k, name, "weakPower" + side, () -> o.getWeakPower(os, ov, at, f), () -> s.getWeakPower(placed, world, at, f));
                check(k, name, "strongPower" + side, () -> o.getStrongPower(os, ov, at, f), () -> s.getStrongPower(placed, world, at, f));
            }
        } finally {
            clear(world);
        }
    }

    private static void clear(World world) {
        try {
            world.setBlockState(at, legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR.getDefaultState(), 2);
            world.setBlockState(at.down(), legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR.getDefaultState(), 2);
        } catch (RuntimeException | LinkageError ignored) {
            // the next placement reports it
        }
    }

    /**
     * An oracle block's dropped item. A class that does not override getItemDropped inherits the shim's Block, whose default looks the block's
     * item up in the game's registries (no oracle object there): 1.12.2's default, the block's own item, comes from the oracle's registry.
     */
    private static Object oracleDropped(Block o, IBlockState state, Random r) {
        if (!oracleDeclares(o, "getItemDropped")) {
            // 1.12.2's Block.getItemDropped: Item.getItemFromBlock(this), the block's ItemBlock or air
            Item exact = OracleRegistry1122.exactItemOf(o);
            return exact != null ? exact : OracleRegistry1122.itemOf(o);
        }
        return o.getItemDropped(state, r, 0);
    }

    /** Whether one of the oracle's own classes (1.12.2's code) declares the method, as opposed to inheriting the shim's base class. */
    private static boolean oracleDeclares(Object o, String method) {
        for (Class<?> c = o.getClass(); c != null && c.getName().startsWith("lcoracle1122."); c = c.getSuperclass()) {
            for (var m : c.getDeclaredMethods()) if (m.getName().equals(method)) return true;
        }
        return false;
    }

    private static final String[] SAMPLE_BLOCKS = {"stone", "obsidian", "dirt", "log", "web", "wool", "leaves", "glass", "iron_ore", "diamond_ore",
            "planks", "sand", "pumpkin", "melon_block", "vine", "tallgrass", "snow_layer", "clay", "ladder", "anvil"};

    private static void compareItem(String name, Item o, Item s) {
        oracleSelf = o;
        shimSelf = s;
        oracleSelfItem = null;
        shimSelfItem = null;
        String k = "item";
        check(k, name, "getItemStackLimit", o::getItemStackLimit, s::getItemStackLimit);
        check(k, name, "getMaxDamage", o::getMaxDamage, s::getMaxDamage);
        check(k, name, "getHasSubtypes", o::getHasSubtypes, s::getHasSubtypes);
        check(k, name, "isFull3D", o::isFull3D, s::isFull3D);
        check(k, name, "isDamageable", o::isDamageable, s::isDamageable);
        check(k, name, "getItemEnchantability", o::getItemEnchantability, s::getItemEnchantability);
        // (the mappings name an item's override of func_77658_a getTranslationKey; the shim's getTranslationKey asks getUnlocalizedName)
        check(k, name, "getTranslationKey", o::getTranslationKey, s::getTranslationKey);
        check(k, name, "getCreativeTab", o::getCreativeTab, s::getCreativeTab);
        check(k, name, "getContainerItem", o::getContainerItem, s::getContainerItem);
        check(k, name, "getItemAttributeModifiers", () -> o.getItemAttributeModifiers(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.MAINHAND),
                () -> s.getItemAttributeModifiers(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.MAINHAND));
        check(k, name, "getSubItems", () -> subMetas(o), () -> subMetas(s));
        // the metadata 1.12.2 listed for the item (its subtypes), or 0
        List<Integer> metas = new ArrayList<>();
        try {
            if (o.getHasSubtypes()) metas.addAll(subMetas(o));
        } catch (RuntimeException | LinkageError ignored) {
            // just 0
        }
        if (!metas.contains(0)) metas.add(0, 0);
        for (int meta : metas) {
            final int m = meta;
            String q = "#" + m;
            // both answer about the shim's stack (the oracle reads damage and tags, not the item identity)
            Supplier<ItemStack> st = () -> new ItemStack(s, 1, m);
            check(k, name, "getUnlocalizedName" + q, () -> o.getUnlocalizedName(st.get()), () -> s.getUnlocalizedName(st.get()));
            check(k, name, "getItemUseAction" + q, () -> o.getItemUseAction(st.get()), () -> s.getItemUseAction(st.get()));
            check(k, name, "getMaxItemUseDuration" + q, () -> o.getMaxItemUseDuration(st.get()), () -> s.getMaxItemUseDuration(st.get()));
            check(k, name, "getRarity" + q, () -> o.getRarity(st.get()), () -> s.getRarity(st.get()));
            check(k, name, "hasEffect" + q, () -> o.hasEffect(st.get()), () -> s.hasEffect(st.get()));
            check(k, name, "isEnchantable" + q, () -> o.isEnchantable(st.get()), () -> s.isEnchantable(st.get()));
            check(k, name, "hasContainerItem" + q, () -> o.hasContainerItem(st.get()), () -> s.hasContainerItem(st.get()));
        }
        for (String b : SAMPLE_BLOCKS) {
            Block block = Block.getBlockFromName(b);
            if (block == null) continue;
            IBlockState state = block.getDefaultState();
            Supplier<ItemStack> st = () -> new ItemStack(s, 1, 0);
            check(k, name, "getDestroySpeed/" + b, () -> o.getDestroySpeed(st.get(), state), () -> s.getDestroySpeed(st.get(), state));
            check(k, name, "canHarvestBlock/" + b, () -> o.canHarvestBlock(state), () -> s.canHarvestBlock(state));
        }
    }

    /** The metadata of the stacks the item lists for the search tab (every tab it is in). */
    private static List<Integer> subMetas(Item item) {
        var list = legacyconnector.v1_12_2.net.minecraft.util.NonNullList.<ItemStack>create();
        item.getSubItems(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.SEARCH, list);
        List<Integer> out = new ArrayList<>();
        for (ItemStack st : list) out.add(st.getMetadata());
        return out;
    }

    // (the command block and the spawner build their logic objects around the game's class: their copies are not asked)
    private static final String[][] TILES = {
            {"TileEntityFurnace", "furnace"}, {"TileEntityChest", "chest"}, {"TileEntityDispenser", "dispenser"}, {"TileEntityDropper", "dropper"},
            {"TileEntityHopper", "hopper"}, {"TileEntityBrewingStand", "brewing_stand"}, {"TileEntityBeacon", "beacon"},
            {"TileEntityEnchantmentTable", "enchanting_table"}, {"TileEntityNote", "noteblock"}, {"TileEntitySign", "standing_sign"},
            {"TileEntitySkull", "skull"}, {"TileEntityFlowerPot", "flower_pot"}, {"TileEntityComparator", "unpowered_comparator"},
            {"TileEntityEnderChest", "ender_chest"}, {"TileEntityDaylightDetector", "daylight_detector"},
            {"TileEntityShulkerBox", "white_shulker_box"}, {"TileEntityBanner", "standing_banner"}, {"TileEntityBed", "bed"}};

    private static final String[] SAMPLE_ITEMS = {"coal", "iron_ore", "stick", "sand", "potion", "nether_wart", "blaze_powder", "glass_bottle",
            "lava_bucket", "sapling", "diamond", "iron_ingot", "emerald", "gold_ingot", "redstone", "gunpowder", "book", "dye", "shulker_box"};

    private static int compareTiles(World world) {
        int n = 0;
        for (String[] t : TILES) {
            Object oracle;
            try {
                oracle = Class.forName("lcoracle1122.tileentity." + t[0], true, loader).getConstructor().newInstance();
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                mismatch("tile " + t[0] + " oracle not constructed: " + e);
                continue;
            }
            Block block = Block.getBlockFromName(t[1]);
            if (block == null) continue;
            Object shim;
            try {
                world.setBlockState(at.down(), legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState(), 2);
                world.setBlockState(at, block.getDefaultState(), 2);
                shim = world.getTileEntity(at);
            } catch (RuntimeException | LinkageError e) {
                mismatch("tile " + t[0] + " not placeable in the test world: " + e);
                clear(world);
                continue;
            }
            n++;
            oracleSelf = oracle;
            shimSelf = shim;
            String k = "tile";
            String name = t[0];
            try {
                check(k, name, "present", () -> "TileEntity", () -> shim == null ? "null" : "TileEntity");
                if (oracle instanceof legacyconnector.v1_12_2.net.minecraft.inventory.IInventory oi) {
                    if (!(shim instanceof legacyconnector.v1_12_2.net.minecraft.inventory.IInventory si)) {
                        mismatch("tile " + name + " is not an IInventory in the shim");
                        continue;
                    }
                    check(k, name, "getSizeInventory", oi::getSizeInventory, si::getSizeInventory);
                    check(k, name, "getInventoryStackLimit", oi::getInventoryStackLimit, si::getInventoryStackLimit);
                    check(k, name, "getName", oi::getName, si::getName);
                    check(k, name, "getFieldCount", oi::getFieldCount, si::getFieldCount);
                    int size = Math.min(oi.getSizeInventory(), 32);
                    for (String itemName : SAMPLE_ITEMS) {
                        Item it = Item.getByNameOrId(itemName);
                        if (it == null || it == legacyconnector.v1_12_2.net.minecraft.init.Items.AIR) continue;
                        for (int slot = 0; slot < size; slot++) {
                            final int sl = slot;
                            check(k, name, "isItemValidForSlot/" + sl + "/" + itemName, () -> oi.isItemValidForSlot(sl, new ItemStack(it)),
                                    () -> si.isItemValidForSlot(sl, new ItemStack(it)));
                        }
                    }
                    if (oracle instanceof legacyconnector.v1_12_2.net.minecraft.inventory.ISidedInventory os) {
                        if (!(shim instanceof legacyconnector.v1_12_2.net.minecraft.inventory.ISidedInventory ss)) {
                            mismatch("tile " + name + " is not an ISidedInventory in the shim");
                            continue;
                        }
                        for (EnumFacing f : EnumFacing.values()) {
                            String sd = f.name().toLowerCase(java.util.Locale.ROOT);
                            check(k, name, "getSlotsForFace/" + sd, () -> os.getSlotsForFace(f), () -> ss.getSlotsForFace(f));
                            for (String itemName : SAMPLE_ITEMS) {
                                Item it = Item.getByNameOrId(itemName);
                                if (it == null || it == legacyconnector.v1_12_2.net.minecraft.init.Items.AIR) continue;
                                for (int slot = 0; slot < size; slot++) {
                                    final int sl = slot;
                                    check(k, name, "canInsertItem/" + sl + "/" + sd + "/" + itemName, () -> os.canInsertItem(sl, new ItemStack(it), f),
                                            () -> ss.canInsertItem(sl, new ItemStack(it), f));
                                    check(k, name, "canExtractItem/" + sl + "/" + sd + "/" + itemName, () -> os.canExtractItem(sl, new ItemStack(it), f),
                                            () -> ss.canExtractItem(sl, new ItemStack(it), f));
                                }
                            }
                        }
                    }
                }
            } finally {
                clear(world);
            }
        }
        return n;
    }

    /**
     * What 1.12.2's own vanilla blocks and items answered, per legacy name and metadata: {@code <run>/oracle-vanilla-1122.tsv}, the file the
     * shim's vanilla objects read as {@code legacyconnector/vanilla-1122.tsv} (VanillaTable1122; refresh: copy this file there). Rows are
     * {@code B|I <name> <meta|*> key=value...}: the {@code *} row holds the block- or item-wide values and metadata 0's, a metadata row only
     * what differs from it. Plain values only (names, numbers).
     */
    private static void writeTable(MinecraftServer server, OracleRegistry1122.Store blocks, OracleRegistry1122.Store items, World world) {
        StringBuilder sb = new StringBuilder();
        sb.append("# What 1.12.2's own vanilla blocks and items answered, written by the vanilla oracle (OracleSelfTest1122; wiki Development,\n");
        sb.append("# \"1.12.2 oracle\"). Read by VanillaTable1122. Rows: B|I <name> <meta|*> key=value...; the * row holds the wide values and\n");
        sb.append("# metadata 0's, a metadata row what differs. Values are 1.12.2's: names of Material/SoundType/enum constants, MapColor indexes,\n");
        sb.append("# creative tab labels, 1/0 for booleans; a key is missing where 1.12.2's answer was random or threw.\n");
        int nb = 0, ni = 0;
        for (var e : blocks.byName.entrySet()) {
            if (!(e.getValue() instanceof Block o)) continue;
            try {
                blockRows(sb, e.getKey(), o, world);
                nb++;
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("oracle table: block {} not written: {}", e.getKey(), ex.toString());
            }
        }
        for (var e : items.byName.entrySet()) {
            if (!(e.getValue() instanceof Item o)) continue;
            try {
                itemRows(sb, e.getKey(), o);
                ni++;
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("oracle table: item {} not written: {}", e.getKey(), ex.toString());
            }
        }
        try {
            Files.writeString(server.getServerDirectory().resolve("oracle-vanilla-1122.tsv"), sb.toString(), StandardCharsets.UTF_8);
            LOG.info("ORACLE 1.12.2: vanilla table oracle-vanilla-1122.tsv: {} blocks, {} items", nb, ni);
        } catch (IOException ex) {
            LOG.warn("oracle table not written: {}", ex.toString());
        }
    }

    /** A table value: null (left out) when 1.12.2's answer threw. */
    private static String tv(Supplier<Object> s) {
        Object v;
        try {
            v = s.get();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
        if (v == null) return null;
        if (v instanceof Boolean b) return b ? "1" : "0";
        if (v instanceof Float || v instanceof Double) return Float.toString(((Number) v).floatValue());
        if (v instanceof legacyconnector.v1_12_2.net.minecraft.block.material.Material m) return staticName(legacyconnector.v1_12_2.net.minecraft.block.material.Material.class, m);
        if (v instanceof legacyconnector.v1_12_2.net.minecraft.block.SoundType st) return staticName(legacyconnector.v1_12_2.net.minecraft.block.SoundType.class, st);
        if (v instanceof legacyconnector.v1_12_2.net.minecraft.block.material.MapColor c) return Integer.toString(c.colorIndex);
        if (v instanceof legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs t) return t.getTabLabel();
        if (v instanceof Enum<?> en) return en.name();
        if (v instanceof legacyconnector.v1_12_2.net.minecraft.item.EnumRarity r) return staticName(legacyconnector.v1_12_2.net.minecraft.item.EnumRarity.class, r);
        String s2 = String.valueOf(v);
        return s2.indexOf('\t') >= 0 || s2.indexOf('\n') >= 0 ? null : s2;
    }

    /** The same answer for several random seeds (else null: a random answer is left to the shim). */
    private static String steady(java.util.function.Function<Random, Object> f) {
        String first = null;
        for (long seed = 1; seed <= 8; seed++) {
            final long sd = seed;
            String v = tv(() -> f.apply(new Random(sd * 7919L)));
            if (v == null) return null;
            if (first == null) first = v;
            else if (!first.equals(v)) return null;
        }
        return first;
    }

    /**
     * A drop by registry name: "-" for air, else the item's name. By name, not object: the oracle's code answers its own items (its reads
     * of Items.X are the oracle's objects of those names), the shim answers the game's. Always the name, never "the block's own item": a
     * bed's or wheat's item only shares the block's name (1.12.2's getItemFromBlock gives air for them).
     */
    private static String droppedName(Block o, Object d) {
        if (!(d instanceof Item i)) return null;
        String name = itemName(i);
        return name.equals("minecraft:air") ? "-" : name;
    }

    private static void blockRows(StringBuilder sb, String name, Block o, World world) {
        Map<String, String> all = new TreeMap<>();
        put(all, "hardness", tv(() -> field(o, "blockHardness")));
        put(all, "resist", tv(() -> field(o, "blockResistance")));
        put(all, "slip", tv(() -> field(o, "slipperiness")));
        put(all, "lightField", tv(() -> field(o, "lightValue")));
        put(all, "opacityField", tv(() -> field(o, "lightOpacity")));
        put(all, "nbField", tv(() -> field(o, "useNeighborBrightness")));
        put(all, "translField", tv(() -> field(o, "translucent")));
        put(all, "fullField", tv(() -> field(o, "fullBlock")));
        put(all, "tick", tv(o::getTickRandomly));
        put(all, "stats", tv(o::getEnableStats));
        put(all, "sound", tv(o::getSoundType));
        String tab = tv(o::getCreativeTab);
        put(all, "tab", tab == null ? "-" : tab);
        put(all, "name", tv(o::getUnlocalizedName));
        put(all, "upd", tv(o::requiresUpdates));
        put(all, "offset", tv(o::getOffsetType));
        put(all, "layer", tv(o::getRenderLayer));
        put(all, "silk", tv(() -> call(o, "canSilkHarvest")));
        put(all, "spawn", tv(o::canSpawnInBlock));
        put(all, "collidable", tv(o::isCollidable));
        put(all, "qtyr", steady(o::quantityDropped));
        try {
            IBlockState def = o.getDefaultState();
            if (o.hasTileEntity(def)) {
                Object te = o.createTileEntity(world, def);
                if (te != null) put(all, "te", te.getClass().getSimpleName());
            }
        } catch (RuntimeException | LinkageError ignored) {
            // no tile entity class
        }
        int[] canon = new int[16];
        StringBuilder c = new StringBuilder();
        for (int m = 0; m < 16; m++) {
            final int mm = m;
            int k;
            try {
                k = o.getMetaFromState(o.getStateFromMeta(mm)) & 15;
            } catch (RuntimeException | LinkageError e) {
                k = 0;
            }
            canon[m] = k;
            c.append(m > 0 ? "," : "").append(k);
        }
        put(all, "canon", c.toString());

        Map<Integer, Map<String, String>> metas = new TreeMap<>();
        try {
            world.setBlockState(at.down(), legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState(), 2);
        } catch (RuntimeException | LinkageError ignored) {
            // the view still answers the oracle's own state
        }
        try {
            for (int m = 0; m < 16; m++) {
                if (canon[m] != m) continue;
                IBlockState os;
                try {
                    os = o.getStateFromMeta(m);
                } catch (RuntimeException | LinkageError e) {
                    continue;
                }
                metas.put(m, metaValues(o, os, world));
            }
        } finally {
            clear(world);
        }
        Map<String, String> zero = metas.getOrDefault(0, Map.of());
        all.putAll(zero);
        row(sb, "B", name, "*", all);
        for (var me : metas.entrySet()) {
            if (me.getKey() == 0) continue;
            Map<String, String> diff = new TreeMap<>();
            for (var kv : me.getValue().entrySet()) if (!kv.getValue().equals(zero.get(kv.getKey()))) diff.put(kv.getKey(), kv.getValue());
            // a key meta 0 has and this one lacks (it threw) must not fall back to meta 0's: left out of both is not expressible, so say so
            for (String k : zero.keySet()) if (!me.getValue().containsKey(k)) diff.put(k, "?");
            if (!diff.isEmpty()) row(sb, "B", name, Integer.toString(me.getKey()), diff);
        }
    }

    private static Map<String, String> metaValues(Block o, IBlockState os, World world) {
        Map<String, String> v = new TreeMap<>();
        IBlockAccess ov = oracleView(world, os);
        put(v, "mat", tv(() -> o.getMaterial(os)));
        String map = tv(() -> o.getMapColor(os, ov, at));
        put(v, "map", map != null ? map : tv(() -> o.getMapColor(os, null, at)));
        put(v, "opaque", tv(() -> o.isOpaqueCube(os)));
        put(v, "full", tv(() -> o.isFullCube(os)));
        put(v, "fullBlock", tv(() -> o.isFullBlock(os)));
        put(v, "normal", tv(() -> o.isNormalCube(os)));
        put(v, "bnormal", tv(() -> o.isBlockNormalCube(os)));
        put(v, "top", tv(() -> o.isTopSolid(os)));
        put(v, "transl", tv(() -> o.isTranslucent(os)));
        put(v, "suffoc", tv(() -> o.causesSuffocation(os)));
        put(v, "render", tv(() -> o.getRenderType(os)));
        put(v, "light", tv(() -> o.getLightValue(os)));
        put(v, "opacity", tv(() -> o.getLightOpacity(os)));
        put(v, "nb", tv(() -> o.getUseNeighborBrightness(os)));
        put(v, "push", tv(() -> o.getPushReaction(os)));
        put(v, "power", tv(() -> o.canProvidePower(os)));
        put(v, "cmp", tv(() -> o.hasComparatorInputOverride(os)));
        put(v, "collide", tv(() -> o.canCollideCheck(os, false)));
        put(v, "ao", tv(() -> o.getAmbientOcclusionLightValue(os)));
        // 1.12's BlockOre picks its drop by identity (this == Blocks.LAPIS_ORE), which the oracle's copies never are: every ore answered
        // "one of itself". Its drops are left to the shim's ore rules (BlockOre, Vanilla1122.VanillaBlock).
        if (!(o instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockOre)) {
            put(v, "dmg", tv(() -> o.damageDropped(os)));
            put(v, "drop", steady(r -> droppedName(o, oracleDropped(o, os, r))));
            put(v, "qty", steady(r -> o.quantityDropped(os, 0, r)));
        }
        put(v, "passable", tv(() -> o.isPassable(ov, at)));
        put(v, "replace", tv(() -> o.isReplaceable(ov, at)));
        put(v, "hard", tv(() -> o.getBlockHardness(os, world, at)));
        StringBuilder faces = new StringBuilder();
        for (EnumFacing f : EnumFacing.values()) {
            String s = tv(() -> o.getBlockFaceShape(ov, os, at, f));
            if (s == null) {
                faces = null;
                break;
            }
            faces.append(faces.length() > 0 ? "," : "").append(s);
        }
        if (faces != null) put(v, "face", faces.toString());
        // the boxes, only when 1.12.2 answered from the state alone (a box that reads the world, such as a door's or a fence's, is
        // left to the modern shape of the state in the world)
        put(v, "bb", stateBox(ov, (view) -> o.getBoundingBox(os, view, at)));
        put(v, "cbb", stateBox(ov, (view) -> o.getCollisionBoundingBox(os, view, at)));
        return v;
    }

    /** A box 1.12.2 computed without reading the world (x0,y0,z0,x1,y1,z1, "-" for none), or null when it read the world or threw. */
    private static String stateBox(IBlockAccess view, java.util.function.Function<IBlockAccess, legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB> box) {
        boolean[] read = {false};
        IBlockAccess watched = (IBlockAccess) java.lang.reflect.Proxy.newProxyInstance(IBlockAccess.class.getClassLoader(), new Class<?>[] {IBlockAccess.class},
                (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            default -> "watched oracle view";
                        };
                    }
                    read[0] = true;
                    try {
                        return method.invoke(view, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB bb;
        try {
            bb = box.apply(watched);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
        if (read[0]) return null;
        if (bb == null) return "-";
        return bb.minX + "," + bb.minY + "," + bb.minZ + "," + bb.maxX + "," + bb.maxY + "," + bb.maxZ;
    }

    private static void itemRows(StringBuilder sb, String name, Item o) {
        Item shim = Item.getByNameOrId(name);
        Item stackItem = shim != null && shim != legacyconnector.v1_12_2.net.minecraft.init.Items.AIR ? shim : null;
        Map<String, String> all = new TreeMap<>();
        put(all, "key", tv(o::getTranslationKey));
        put(all, "stack", tv(o::getItemStackLimit));
        put(all, "maxDamage", tv(o::getMaxDamage));
        put(all, "subtypes", tv(o::getHasSubtypes));
        put(all, "full3d", tv(o::isFull3D));
        put(all, "ench", tv(o::getItemEnchantability));
        put(all, "container", tv(() -> {
            Item c = o.getContainerItem();
            return c == null ? null : itemName(c);
        }));
        String tab = tv(o::getCreativeTab);
        put(all, "tab", tab == null ? "-" : tab);
        try {
            StringBuilder subs = new StringBuilder();
            for (int m : subMetas(o)) subs.append(subs.length() > 0 ? "," : "").append(m);
            put(all, "subs", subs.toString());
        } catch (RuntimeException | LinkageError ignored) {
            // the shim lists its own
        }
        Map<Integer, Map<String, String>> metas = new TreeMap<>();
        if (stackItem != null) {
            for (int m = 0; m < 16; m++) {
                final int mm = m;
                Map<String, String> v = new TreeMap<>();
                put(v, "name", tv(() -> o.getUnlocalizedName(new ItemStack(stackItem, 1, mm))));
                put(v, "rarity", tv(() -> o.getRarity(new ItemStack(stackItem, 1, mm))));
                put(v, "effect", tv(() -> o.hasEffect(new ItemStack(stackItem, 1, mm))));
                put(v, "enchantable", tv(() -> o.isEnchantable(new ItemStack(stackItem, 1, mm))));
                put(v, "use", tv(() -> o.getItemUseAction(new ItemStack(stackItem, 1, mm))));
                put(v, "useTicks", tv(() -> o.getMaxItemUseDuration(new ItemStack(stackItem, 1, mm))));
                metas.put(m, v);
            }
        }
        Map<String, String> zero = metas.getOrDefault(0, Map.of());
        all.putAll(zero);
        row(sb, "I", name, "*", all);
        for (var me : metas.entrySet()) {
            if (me.getKey() == 0) continue;
            Map<String, String> diff = new TreeMap<>();
            for (var kv : me.getValue().entrySet()) if (!kv.getValue().equals(zero.get(kv.getKey()))) diff.put(kv.getKey(), kv.getValue());
            if (!diff.isEmpty()) row(sb, "I", name, Integer.toString(me.getKey()), diff);
        }
    }

    private static void put(Map<String, String> m, String key, String value) {
        if (value != null && !value.isEmpty() || "subs".equals(key) && value != null) m.put(key, value);
    }

    private static void row(StringBuilder sb, String kind, String name, String meta, Map<String, String> values) {
        sb.append(kind).append('\t').append(name).append('\t').append(meta);
        values.forEach((k, v) -> sb.append('\t').append(k).append('=').append(v));
        sb.append('\n');
    }

    private static Object safe(Supplier<Object> s) {
        try {
            return s.get();
        } catch (RuntimeException | LinkageError e) {
            return "THROWS";
        }
    }
}
