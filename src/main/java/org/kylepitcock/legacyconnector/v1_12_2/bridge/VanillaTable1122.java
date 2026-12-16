package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * What 1.12.2's own vanilla blocks and items answered, per legacy registry name and metadata: {@code legacyconnector/vanilla-1122.tsv},
 * written by the vanilla oracle (OracleSelfTest1122, see the wiki's Development page) and read here. The shim's vanilla objects (the
 * wrappers of Vanilla1122 and the typed vanilla blocks of Blocks) answer from it where they would otherwise answer the base class's
 * defaults; a block or item without a row, or a key the row lacks, keeps the shim's own answer.
 *
 * <p>The table holds plain values only (names of materials, sounds, enums, numbers): rows are {@code B|I <name> <meta|*> key=value...},
 * the {@code *} row holds the block- or item-wide values and metadata 0's, a metadata row only what differs from it.
 */
public final class VanillaTable1122 {
    private VanillaTable1122() {}

    private static volatile Map<String, Row> blocks;
    private static volatile Map<String, Row> items;

    /** The row of a vanilla block by its 1.12 registry path ("stone"), or null. */
    public static Row block(String path) {
        if (blocks == null) load();
        return path == null ? null : blocks.get(path);
    }

    /** The row of a vanilla item by its 1.12 registry path ("coal"), or null. */
    public static Row item(String path) {
        if (items == null) load();
        return path == null ? null : items.get(path);
    }

    private static synchronized void load() {
        if (blocks != null) return;
        Map<String, Row> b = new HashMap<>(), i = new HashMap<>();
        try (InputStream in = VanillaTable1122.class.getResourceAsStream("/legacyconnector/vanilla-1122.tsv")) {
            if (in != null) {
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.isEmpty() || line.charAt(0) == '#') continue;
                    String[] p = line.split("\t");
                    if (p.length < 3) continue;
                    Map<String, Row> target = p[0].equals("B") ? b : p[0].equals("I") ? i : null;
                    if (target == null) continue;
                    String name = p[1].startsWith("minecraft:") ? p[1].substring("minecraft:".length()) : p[1];
                    Row row = target.computeIfAbsent(name, Row::new);
                    Map<String, String> values = new HashMap<>();
                    for (int k = 3; k < p.length; k++) {
                        int eq = p[k].indexOf('=');
                        if (eq > 0) values.put(p[k].substring(0, eq), p[k].substring(eq + 1));
                    }
                    if (p[2].equals("*")) row.all.putAll(values);
                    else {
                        int meta = Integer.parseInt(p[2]);
                        if (meta >= 0 && meta < 16) row.metas[meta] = values;
                    }
                }
            }
        } catch (java.io.IOException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Vanilla1122").warn("vanilla 1.12.2 table not read: {}", e.toString());
        }
        for (Row row : b.values()) row.finish();
        for (Row row : i.values()) row.finish();
        items = i;
        blocks = b;
    }

    /** Parsed values are cached per key and metadata; this marks "no value". */
    private static final Object NONE = new Object();

    /** One block's or item's answers. */
    public static final class Row {
        public final String name;
        final Map<String, String> all = new HashMap<>();
        @SuppressWarnings("unchecked")
        final Map<String, String>[] metas = new Map[16];
        /** The metadata 1.12.2 saved a metadata's state back as (getMetaFromState(getStateFromMeta(m))). */
        private final int[] canon = new int[16];
        private final Map<String, Object[]> parsed = new ConcurrentHashMap<>();

        Row(String name) {
            this.name = name;
        }

        void finish() {
            for (int m = 0; m < 16; m++) canon[m] = m;
            String c = all.get("canon");
            if (c != null) {
                String[] parts = c.split(",");
                for (int m = 0; m < 16 && m < parts.length; m++) {
                    try {
                        canon[m] = Integer.parseInt(parts[m]) & 15;
                    } catch (NumberFormatException e) {
                        // identity
                    }
                }
            }
        }

        /** The metadata 1.12.2 saved this metadata's state back as: a metadata it never wrote (a torch's 0) answers another one. */
        public int canonical(int meta) {
            return canon[meta & 15];
        }

        /** A block- or item-wide value, or null. */
        public String get(String key) {
            return all.get(key);
        }

        /** The value for a metadata (its saved metadata's row, else the wide row), or null. */
        public String get(int meta, String key) {
            var row = metas[canon[meta & 15]];
            String v = row == null ? null : row.get(key);
            if ("?".equals(v)) return null; // 1.12.2's answer for this metadata threw: no value, not the wide one
            return v != null ? v : all.get(key);
        }

        /** The parsed value for a metadata, or null; parsing happens once per key and metadata. */
        @SuppressWarnings("unchecked")
        public <T> T value(int meta, String key, Function<String, T> parse) {
            Object[] slots = parsed.computeIfAbsent(key, k -> new Object[16]);
            int m = meta & 15;
            Object v = slots[m];
            if (v == null) {
                String raw = get(m, key);
                Object p = null;
                if (raw != null) {
                    try {
                        p = parse.apply(raw);
                    } catch (RuntimeException | LinkageError e) {
                        p = null;
                    }
                }
                v = p == null ? NONE : p;
                slots[m] = v;
            }
            return v == NONE ? null : (T) v;
        }

        public Boolean bool(int meta, String key) {
            return value(meta, key, VanillaTable1122::parseBool);
        }

        public Integer integer(int meta, String key) {
            return value(meta, key, Integer::valueOf);
        }

        public Float decimal(int meta, String key) {
            return value(meta, key, Float::valueOf);
        }

        /** A constant of a shim class by its static field name (Material.ROCK, SoundType.WOOD, EnumPushReaction.DESTROY). */
        public <T> T constant(int meta, String key, Class<T> type) {
            return value(meta, key, s -> constantOf(type, s));
        }
    }

    static Boolean parseBool(String s) {
        return s.equals("1") || s.equals("true") ? Boolean.TRUE : s.equals("0") || s.equals("false") ? Boolean.FALSE : null;
    }

    /** The public static field of {@code type} named {@code name} that holds a {@code type}, or null. */
    public static <T> T constantOf(Class<T> type, String name) {
        try {
            Object v = type.getField(name).get(null);
            return type.isInstance(v) ? type.cast(v) : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The creative tab with the label (1.12.2's labels: buildingBlocks, materials, ...), or null for "-" or an unknown label. */
    public static legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs tab(String label) {
        if (label == null || label.equals("-")) return null;
        for (var t : legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.mcc$TABS) if (label.equals(t.getTabLabel())) return t;
        // a 1.12.2 tab the shim folds into another one (materials -> misc): its constant
        String field = label.replaceAll("([a-z])([A-Z])", "$1_$2").toUpperCase(java.util.Locale.ROOT);
        return constantOf(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.class, field);
    }

    /** The metadata of a state of a block, 0 when the block cannot say. */
    public static int meta(legacyconnector.v1_12_2.net.minecraft.block.Block block, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        if (state == null) return 0;
        try {
            return block.getMetaFromState(state) & 15;
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }
}
