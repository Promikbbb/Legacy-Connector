package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixUtils;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.WorldVersion;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.storage.DataVersion;

/**
 * The game's data version as a legacy mod sees it. A mod of an older Minecraft compares the running game's data version with what it knows
 * (Structurize refuses to start on a game newer than its list of versions, and walks that list to upgrade its blueprints) and upgrades its own
 * data "to the current version" with the game's DataFixer. Here the running game is the mod's own version, as it was where the mod ran:
 * <ul>
 *   <li>{@code WorldVersion.getDataVersion()} of the running game answers the mod's version ({@link #dataVersion});</li>
 *   <li>{@code DataFixers.getDataFixer()} is a view ({@link #dataFixer}) whose newest schema is the mod's version and whose updates to the mod's
 *       version (or later) go on to the real current version, so the data the mod upgrades arrives in the running game's format.</li>
 * </ul>
 * Data a mod saved after such an upgrade carries the mod's version in its own files and is upgraded again when read (the fixers key on old names
 * and fields, which current data does not have).
 */
public final class LegacyDataVersion {
    private LegacyDataVersion() {
    }

    /** Minecraft 1.20.1's data version. */
    public static final int V1_20_1 = 3465;
    /** Minecraft 1.19.2's data version. */
    public static final int V1_19_2 = 3120;

    private static volatile DataFixer view1201;
    private static volatile DataFixer view1192;

    /** {@code version.getDataVersion()} in a 1.20.1 mod. */
    public static DataVersion dataVersion(WorldVersion version) {
        return dataVersion(version, V1_20_1);
    }

    /** {@code version.getDataVersion()} in a 1.19.2 mod. */
    public static DataVersion dataVersion1192(WorldVersion version) {
        return dataVersion(version, V1_19_2);
    }

    static DataVersion dataVersion(WorldVersion version, int era) {
        DataVersion real = version.getDataVersion();
        // only the running game is the mod's version; a version read from elsewhere (a world's level.dat) stays as it is
        if (version != SharedConstants.getCurrentVersion() || real.getVersion() <= era) return real;
        return new DataVersion(era, real.getSeries());
    }

    /** {@code DataFixers.getDataFixer()} in a 1.20.1 mod. */
    public static DataFixer dataFixer() {
        DataFixer v = view1201;
        if (v == null) view1201 = v = view(DataFixers.getDataFixer(), V1_20_1, SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        return v;
    }

    /** {@code DataFixers.getDataFixer()} in a 1.19.2 mod. */
    public static DataFixer dataFixer1192() {
        DataFixer v = view1192;
        if (v == null) view1192 = v = view(DataFixers.getDataFixer(), V1_19_2, SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        return v;
    }

    /** The DataFixer {@code real} as seen by a mod of data version {@code era} on a game of data version {@code current}. */
    static DataFixer view(DataFixer real, int era, int current) {
        if (current <= era) return real;
        // the newest schema of the mod's version (its sub-versions included): DataFixUtils keys are version * 10 + sub-version
        int lastEraKey = DataFixUtils.makeKey(era + 1) - 1;
        // a DataFixerUpper, as the game's own fixer was: mods test "instanceof DataFixerUpper" to tell the vanilla fixer from a replaced one (and
        // turn their structure data fixing off when it is not); every call goes to the real fixer
        if (real instanceof com.mojang.datafixers.DataFixerUpper) return new UpperView(real, era, current, lastEraKey);
        return new DataFixer() {
            @Override
            public <T> Dynamic<T> update(DSL.TypeReference type, Dynamic<T> input, int version, int newVersion) {
                return real.update(type, input, version, newVersion >= era ? current : newVersion);
            }

            @Override
            public Schema getSchema(int key) {
                return real.getSchema(key > lastEraKey ? lastEraKey : key);
            }

            @Override
            public String toString() {
                return "LegacyDataFixer[" + era + " -> " + current + "]";
            }
        };
    }

    /** The era view as a {@link com.mojang.datafixers.DataFixerUpper} (its own schema tables stay empty; update and schemas come from the real fixer). */
    static final class UpperView extends com.mojang.datafixers.DataFixerUpper {
        private final DataFixer real;
        private final int era;
        private final int current;
        private final int lastEraKey;

        UpperView(DataFixer real, int era, int current, int lastEraKey) {
            super(new it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap<>(), java.util.List.of(), new it.unimi.dsi.fastutil.ints.IntAVLTreeSet());
            this.real = real;
            this.era = era;
            this.current = current;
            this.lastEraKey = lastEraKey;
        }

        @Override
        public <T> Dynamic<T> update(DSL.TypeReference type, Dynamic<T> input, int version, int newVersion) {
            return real.update(type, input, version, newVersion >= era ? current : newVersion);
        }

        @Override
        public Schema getSchema(int key) {
            return real.getSchema(key > lastEraKey ? lastEraKey : key);
        }

        @Override
        protected com.mojang.datafixers.types.Type<?> getType(DSL.TypeReference type, int version) {
            return getSchema(DataFixUtils.makeKey(version)).getType(type);
        }

        @Override
        public String toString() {
            return "LegacyDataFixer[" + era + " -> " + current + "]";
        }
    }
}
