package org.kylepitcock.legacyconnector.core;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * User settings, read from {@code config/legacyconnector.properties}. The file is written with its defaults and comments on
 * first start; missing or malformed keys fall back to the defaults. It is a plain properties file (not a NeoForge config)
 * because the resource pack is generated before NeoForge configs are loaded.
 */
public final class LegacyConfig {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Config");
    private static final String FILE = "legacyconnector.properties";
    private static final String DEFAULTS = """
            # Legacy Connector settings. Delete a line to restore its default.

            # Replace the old stone / netherrack / end stone behind legacy ore textures with a modern block texture.
            oreBackgrounds.enabled = true
            # The vanilla block texture (textures/block/<name>.png) that replaces each old host rock, or "legacy" to keep it.
            # Any block texture works, e.g. deepslate, tuff, andesite, blackstone, basalt_side.
            oreBackgrounds.stone = stone
            oreBackgrounds.netherrack = netherrack
            oreBackgrounds.endStone = end_stone

            # Replace old vanilla art inside legacy mod textures with the modern vanilla textures: exact copies of old block, item
            # and GUI textures, and old backgrounds (smooth stone, cobblestone, planks, ...) that mods painted their art on.
            modernizeTextures = true
            # Rebuild legacy leaf textures that are recolours of the old vanilla leaves (most mod trees) from the modern vanilla
            # leaves, in the mod's colours (fancy and fast variants). Hand-drawn leaves and animated textures stay as they are.
            textures.modernLeaves = true

            # Legacy worlds ended at y=0. When enabled, legacy world generators (ores, caves, ...) run a second time shifted
            # down so that they also fill the modern world below y=0 (legacy y=0 is modern y=-64).
            deepLayer.enabled = true
            # Comma separated class name prefixes of legacy world generators that must not run below y=0.
            deepLayer.excludeGenerators =
            # How the deep layer is generated. shifted (default): each ore generator runs ONE extra full-height pass with legacy y=0 at the
            # world bottom (-64), and the normal pass keeps everything but the ores, so a vein is never cut by a pass boundary. split: the
            # older two-pass scheme (a pass for y>=0, one below it, ores of the shared band chosen per 8x8x8 cell).
            deepLayer.mode = shifted
            # Per-mod overrides, comma separated mod ids or generator class prefixes: these use the other mode than deepLayer.mode.
            deepLayer.splitMods =
            deepLayer.shiftedMods =
            # Shifted mode only: spread the ores of legacy y 0-63 over the whole world (-64..63) instead of moving them all down: each ore vein is
            # kept as a whole either at its own height or moved down to the bottom, and veins that start at or above y=64 stay where they are.
            # false: every ore moves down by 64 (the older behaviour; ores meant for y 64+ then sit 64 lower).
            deepLayer.spread = true
            # How many heights a vein can land at (2-9): 2 = its own height or the bottom of the world, more = evenly spaced heights between (each
            # one is another run of the mod's generator per chunk, which costs generation time; see World-Generation.md).
            deepLayer.spreadSteps = 5

            # What legacy world generators build in place (shrines, towers, huts) is recorded as a modern structure where it is
            # built, so /locate structure <mod>:legacy/<name> finds the ones in chunks that have generated.
            structures.locatable = true

            # Legacy block subtypes (metadata variants with an item of their own) become blocks of their own, as in the 1.13
            # flattening: the item mod:name_3 places and names the block mod:name_3, so modern mods that use an item's block
            # (display stands, framed and copycat blocks) get the right subtype. false: one block per legacy block, as before
            # (the subtype blocks stay registered, and their blocks in saved worlds turn back into the base block on chunk load).
            blocks.flattenSubtypes = true

            # The game's raw ores (raw iron, gold, copper) count as ores in the 1.12.2 ore dictionary (oreIron, ...), so legacy machines take them
            # like the ore block: a pulverizer makes 2 dust of each raw ore, on top of the extra raw ores Fortune drops. false: raw ores only
            # smelt 1:1 in legacy furnaces (deepslate and copper ores count as ores either way).
            oreDictionary.rawOresAsOres = true

            # true: a legacy mod's plant, flower, sapling, leaves, log, planks, food or seed and another mod's (or the game's) of the same
            # kind with the same English name share a tag (legacyconnector:same/<kind>/<name>), and legacy recipes that ask for one of them
            # take any of them. Tools, armor, machines, ores and materials are never joined. false (default): each mod's item stays its own.
            oreDictionary.sameThings = false

            # The same thing from different mods counts as one, as packs did with the ore dictionary: a legacy mod's plant, flower, sapling,
            # leaves, log, planks, food or seed and another mod's (or vanilla's) with the same English name share a tag
            # (legacyconnector:same/<kind>/<name>), and legacy recipes take any of them. Tools, armor, machines, ores and materials are never
            # joined (no progression changes). false: each mod's item stays its own.

            # Texture style. modern: legacy mods' copies of old vanilla art become the modern textures (modernizeTextures, oreBackgrounds,
            # textures.modernLeaves). legacy: the reverse, legacy textures keep their old art and modern mods' ores get Programmer Art's
            # stone behind them. auto (default): legacy while the Programmer Art resource pack is on, modern otherwise.
            textures.style = auto

            # Legacy emulation mode: vanilla 1.21 features that 1.7.10 and 1.12.2 did not have, turned back for every mod (keyed on the c: tags
            # and the game's own world generation, so modern mods' ores follow too). Off by default; each switch below needs it on. New chunks
            # only; restart after a change.
            legacyEmulation.enabled = false
            # Ores (c:ores) drop themselves instead of raw materials, and smelt like their raw material did; ore veins have no raw ore blocks.
            legacyEmulation.noRawOres = true
            # World generation makes stone instead of deepslate, and stone-layer ores instead of deepslate ores (an ore without a stone version
            # keeps its deepslate ore). Structures such as ancient cities keep their deepslate.
            legacyEmulation.noDeepslate = true
            # No tuff blobs or tuff in ore veins (trial chambers keep theirs).
            legacyEmulation.noTuff = true
            # No vanilla copper: no copper ores or veins, recipes that make or use the game's copper items, copper in loot or the creative tabs.
            # Mods' own copper stays.
            legacyEmulation.noCopper = true

            # A mod that replaced the End's world provider (an End overhaul) generates the End: the central area is the mod's own,
            # the game's outer islands and end cities stay, and the vanilla dragon fight is off. false: the game's End.
            dimensions.replacedEnd = true

            # Legacy mod dimensions have weather of their own (their own rain and thunder cycle, saved with the dimension; /weather run
            # there sets it). false: they rain when the overworld does, as secondary dimensions do in vanilla.
            dimensions.ownWeather = true

            # true (default): worn 1.7.10 armor pieces reduce damage by their own rule, as Forge 1.7.10 did (a flat 4% per armor point, up to all of
            # it, limited by the pieces' durability), and only the other armor goes through the current formula (capped at 30 points, weaker
            # against big hits). Mods balanced for 1.7.10 armor (a boss hitting for 350 against 42 armor points) need it. false: all armor
            # uses the current formula.
            combat.legacyArmor = true

            # true (default): legacy weapons (swords, tools and any other item that deals damage, from 1.7.10 and older mods) hit as they did
            # in the old game: full damage on every click, no attack cooldown or recharge bar, no sweep attack (the victim's own 10 tick
            # invulnerability after a hit still limits the hit rate, as it did). Vanilla and modern items keep the current rules. false:
            # legacy weapons swing at the bare hand's speed with the current recharge, as before this option existed. items.modernCombat = true
            # wins over this: it gives legacy weapons the 1.9 cooldown (sword 1.6, pickaxe 1.2, axe and shovel 1.0) whatever this says.
            combat.legacyAttacks = true

            # Names of legacy mod dimensions, comma separated modid:dimensionId:name entries: lotr:100:middle_earth makes LOTR's dimension 100
            # the dimension lotr:middle_earth. Dimensions without a name are legacyconnector:dim/<id>. "default" stands for the built-in names
            # of popular mods (their default ids); "none" names nothing. The older key legacyconnector:dim_<id> keeps working everywhere
            # (commands, existing worlds). Client and server need the same setting.
            dimensions.names = default

            # Names of legacy mod biomes (biomes.names) and blocks/items (blocks.names), the same way: comma separated
            # modid:legacyIdOrName:name entries rename one mod's biome or block (and its item) to <mod namespace>:<name>; "default" stands
            # for the shipped mapping lists (legacyconnector/names/*.tsv, docs/wiki/Name-Mappings.md), "none" uses the mods' own names.
            # The names used before stay aliases, so existing worlds keep their biomes, blocks and items. Client and server need the same setting.
            # Every server start writes the names in force (all kinds, with their legacy ids) to config/legacyconnector/names.txt.
            biomes.names = default
            blocks.names = default
            # Status effects of legacy potions (<mod>:legacy_potion_<id> without a name): modid:potionId:name entries.
            effects.names = default

            # Modern terrain for legacy mod dimensions: the terrain is built from the game's modern noise, driven by each legacy biome's
            # heights and surface blocks, with heights blended smoothly across biome borders and chunks generated in parallel. The
            # mod's biome layout, decoration, structures and world generators stay as they are. Existing chunks keep their old terrain.
            # false (default): every dimension keeps its mod's own terrain. eligible: dimensions whose generator follows the standard
            # height-noise algorithm (checked at startup); map-driven or hand-shaped ones keep their own terrain. true: every mod
            # dimension, also map-driven or hand-shaped ones, which then lose their own shape. The log line "modern terrain" gives each
            # dimension's verdict.
            worldgen.modernDimensionTerrain = false
            # Per-dimension overrides, comma separated legacy dimension ids: "7=off" keeps that dimension's own terrain, "7" or "7=on"
            # turns it on when the dimension's generator qualifies, "7=force" also when not.
            worldgen.modernDimensionTerrain.dimensions =
            # Extra relief for legacy mod dimensions that keep their own terrain: the mod's terrain rises and falls by up to N blocks over
            # smooth hills, before its decoration runs (water fills back to the water line). default: the built-in table
            # (legacyconnector/dimension-relief.tsv); otherwise comma separated "<dimension id>=<blocks>" entries that replace it,
            # 0 turns one off; empty (the default): no extra relief. New chunks only.
            worldgen.dimensionRelief =

            # Library bridges replace an outdated legacy library by its modern equivalent when that mod is installed.
            # Set one to false to load the legacy library itself instead (read by the loader at startup).
            bridges.baubles.enabled = true
            bridges.waila.enabled = true
            bridges.nei.enabled = true
            bridges.cofhEnergy.enabled = true
            bridges.patchouli.enabled = true

            # Runtime diagnostics ledgers (counters and first-occurrence records written to logs/legacyconnector-degraded.txt and the bug
            # report bundle; near-zero cost; see docs/wiki/Diagnostics.md). diag.ledgers = false turns all off; a single ledger
            # (diag.swallowed, diag.census, diag.worldgen, diag.render) set to true or false overrides it.
            diag.ledgers = true

            # Performance. perf.* switches of Legacy Connector's own work are on by default (they change nothing but its speed);
            # see docs/wiki/Performance.md.
            # The generated legacy data and asset packs are not built when the game only reads their metadata (once per pack scan).
            perf.lazyPackMetadata = true
            # The vanilla biome templates and biome tags that legacy biomes are generated from are read from the game's jars once per
            # session instead of on every data pack build.
            perf.biomeJarCache = true
            # The diagnostic sample of legacy biomes around spawn ("Biome sample around spawn" in the log) runs in the background
            # instead of on the server thread while the player joins.
            perf.asyncBiomeSample = true

            # Scales the land legacy mod biomes take in the overworld (1.0 is about their 1.7.10 share, 0.5 half as much, 0 none).
            legacyBiomeFrequency = 1.0

            # Legacy mods (Minecraft 1.4.7 to 1.12.2 and Forge 1.20.1 jars) found directly in mods/ are moved into mods/<version>/ on
            # launch (read by the loader at startup).
            legacy.autoSortMods = true
            # Forge 1.20.1 mods are remapped in place and loaded as NeoForge mods (alpha; read by the loader at startup).
            experimental.forge1201 = true
            # Minecraft 1.2.5 mods (mods/1.2.5/; ModLoader and early Forge, translated to the 1.4.7 layer; alpha). false leaves such jars alone
            # (read by the loader at startup; the older key experimental.minecraft125 is still read when this one is absent).
            versions.minecraft125 = true
            # Minecraft 1.11.2 mods (mods/1.11.2/; translated as 1.12.2 with the 1.11.2 names and signatures; alpha). false runs such jars as plain
            # 1.12.2 (read by the loader at startup).
            versions.minecraft1112 = true
            # Minecraft 1.19.2 Forge mods (mods/1.19.2/; translated in place with the 1.19.2 to 1.20.1 tables, then as Forge 1.20.1 mods; alpha). false
            # translates such jars as if they were 1.20.1 jars, as before (read by the loader at startup; needs experimental.forge1201).
            versions.minecraft1192 = true
            # Minecraft 1.18.2 Forge mods (mods/1.18.2/; translated in place with the 1.18.2 to 1.19.2 and 1.19.2 to 1.20.1 tables, then as Forge
            # 1.20.1 mods; alpha). false translates such jars as if they were 1.20.1 jars (read by the loader at startup; needs experimental.forge1201).
            versions.minecraft1182 = true
            # Minecraft 1.17.1 Forge mods (mods/1.17.1/; translated in place with the 1.17.1 to 1.18.2 tables, then as Forge 1.18.2 mods;
            # alpha). false translates such jars as if they were 1.18.2 jars (read by the loader at startup; needs experimental.forge1201).
            versions.minecraft1171 = true
            # Minecraft 1.16.5 Forge mods (mods/1.16.5/; MCP names renamed to Mojang's, translated in place with the 1.16.5 to 1.17.1 tables, then
            # as Forge 1.17.1 mods; alpha). false leaves such jars alone (read by the loader at startup; needs experimental.forge1201).
            versions.minecraft1165 = true
            # A reference to a missing Minecraft 1.21.1 class, method or field no longer keeps a Forge 1.20.1 mod from loading; the
            # stand-in throws only when it runs (read by the loader at startup).
            experimental.forge1201.softlink = true
            # A legacy library that clashes with a native 1.21.1 jar (Citadel) or another legacy version's copy runs next to it as an isolated
            # unit (own mod id, relocated packages) instead of being skipped. experimental.forge1201.sideBySideLibraries is an alias.
            # Per-library overrides: experimental.sideBySideLibraries.include / .exclude = comma separated mod ids (read by the loader at startup).
            experimental.sideBySideLibraries = true

            # Pack maker switches, read by the loader at startup.
            # Legacy mods to leave out entirely (their legacy ids, comma separated; the whole jar is skipped when all its mods are listed).
            # mods.skip = examplemod, othermod
            # Treat a dependency on one legacy id as satisfied by another (ordering and the generated mod metadata), e.g. when a mod was
            # renamed or a library is provided under another id. One line per id.
            # mods.alias.oldid = newid

            # Energy conversion for legacy tiles and items exposed as NeoForge energy (FE). RF is 1:1 with FE.
            # FE per IC2 EU (IC2 machines accept energy from modern cables at this rate).
            energy.fePerEu = 4
            # FE per BuildCraft MJ (BuildCraft's own rule: 1 MJ = 10 RF).
            energy.fePerMj = 10
            # Per direction (each defaults to the single key above; 0 turns that direction off). "in" = FE received by a legacy tile
            # or item (modern cables/generators powering legacy machines), "out" = FE extracted from one (legacy generators feeding
            # modern cables). Stored/capacity readouts keep using the single key.
            # energy.fePerEu.in = 4
            # energy.fePerEu.out = 4
            # energy.fePerMj.in = 10
            # energy.fePerMj.out = 10

            # Memory optimizations (see the Performance page of the wiki). Each can be switched off on its own.
            # Release the legacy views of unloaded levels and stopped servers (old client levels after a dimension change).
            perf.releaseUnloadedLevels = true
            # Release the legacy views of players that died or left (after two sweeps, so a respawn in progress keeps its view).
            perf.sweepRemovedPlayers = true
            # Release cached legacy views of closed connections and of inventories whose block was removed or unloaded.
            perf.sweepDeadViews = true
            # 1.12.2 item stack views without capabilities are held weakly (off: a tag kept without its stack could lose changes).
            perf.weakStackViews1122 = false
            # 1.12.2 mods can read and change blocks below y=0 (down to the modern world bottom): a quarry mines the deepslate layers. Off: 1.12's world floor at y=0
            # (a mod that indexes chunk sections with y>>4 then never sees a negative y).
            legacy.deepWorld1122 = true
            # The loader drops its translation tables after mod discovery (read by the loader at startup).
            perf.releaseLoaderData = true
            # One loading warning listing translated mods with unresolved references or heavy stub use, shown once per set of mods.
            warnings.riskyMods = true
            # Tick performance of the legacy layer. Each switch turns one optimization off (false) if it ever misbehaves;
            # all of them are on by default because they keep 1.7.10/1.12.2 behaviour. See the Performance wiki page.
            # Legacy tile entities that never tick (1.7.10 canUpdate() false or no updateEntity, 1.12.2 not ITickable) get no ticker.
            perf.staticTileEntities = true
            # The legacy block (and vanilla metadata) of a modern block state is remembered on the block and the state.
            perf.blockLookupCache = true
            # The legacy item of a modern item (every legacy view of a vanilla or modern-mod stack) is remembered on the item.
            perf.itemLookupCache = true
            # The legacy world view of a level is remembered on the level.
            perf.worldViewCache = true
            # The legacy entity view of a modern entity is remembered on the entity.
            perf.entityViewCache = true
            # Legacy block reads (getBlock, getBlockMetadata) reuse one position object per thread instead of allocating one.
            perf.reuseBlockPos = true
            # "Does this legacy entity class override hook X" answers are cached per class without allocating per call.
            perf.hookOverrideCache = true
            # Client performance switches (see the Performance page of the wiki). Each can be turned off on its own.
            # Legacy particles drawn by the built-in particle classes are skipped outside the view (they look the same).
            perf.cullLegacyParticles = true
            # The same for particles that mods draw themselves (beams can reach into the view from outside: off by default).
            perf.cullModParticles = false
            # Legacy code reads the vanilla particle setting (All / Decreased / Minimal) as 1.7.10's particleSetting.
            perf.particleSetting = true
            # Metadata values of a legacy block whose models are identical share one model (baked once, not per value).
            perf.shareBlockModels = true
            # Legacy items with identical item models keep one baked model (skipped with ModernFix, which bakes on demand).
            perf.shareItemModels = true
            # Generated resource and data pack files are kept on disk (.legacyconnector/pack-spill) once read, not in memory.
            perf.packSpill = true
            # A legacy mod texture location remembers the modern one it binds (no new location per bind and frame).
            perf.cacheTextureLocations = true
            # Common tags for legacy content, derived from what the legacy objects say: c:bosses (and the capture and teleport exclusions) for
            # bosses, minecraft:undead / arthropod / aquatic for mobs of those kinds, c:foods and its kinds, c:tools/*, c:buckets, c:gaseous,
            # c:milk, c:honey, c:experience. Data only; false leaves the legacy items, mobs and fluids out of these tags.
            tags.common.enabled = true
            # Legacy commands and 1.12.2 permission nodes are NeoForge permission nodes (a permission mod such as LuckPerms or FTB Ranks can grant or
            # deny them; without one the answer is the legacy check). Commands registered after the server started become nodes from the next start.
            permissions.native.enabled = true
            # Better Combat data for legacy swords, axes and pickaxes (weapon_attributes files naming Better Combat's presets; inert without it).
            compat.betterCombatWeapons = true
            # Automatically quarantine translated 1.16.5-1.20.1 mods that fail during loading into .legacyconnector/quarantine.tsv so the next launch skips them.
            # Off by default; set to true to skip broken mods automatically on subsequent launches.
            quarantine.enabled = false
            """;
    private static Properties values;
    private static volatile long modAliasRevision;

    /** Changes whenever a live config edit changes a mod dependency alias. */
    static long modAliasRevision() {
        return modAliasRevision;
    }

    private LegacyConfig() {}

    /** One setting of the file for the in-game editor: its key, default and the comment text above it in the template. */
    public record Entry(String key, String defaultValue, String description) {
        public boolean isBoolean() {
            return defaultValue.equals("true") || defaultValue.equals("false");
        }
    }

    /** The settings the template defines (uncommented {@code key = value} lines, with the comment block above each). */
    public static List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        StringBuilder comment = new StringBuilder();
        for (String line : DEFAULTS.split("\n")) {
            String t = line.strip();
            if (t.isEmpty()) {
                comment.setLength(0);
            } else if (t.startsWith("#")) {
                String text = t.substring(1).strip();
                // "# key = value" example lines are not settings
                if (!text.matches("[A-Za-z0-9_.]+ = .*")) comment.append(comment.length() == 0 ? "" : " ").append(text);
            } else {
                int eq = t.indexOf('=');
                if (eq > 0) {
                    out.add(new Entry(t.substring(0, eq).strip(), t.substring(eq + 1).strip(), comment.toString()));
                    comment.setLength(0);
                }
            }
        }
        return out;
    }

    /** The current value of a setting (the file's, else the given default). */
    public static String currentValue(String key, String defaultValue) {
        return string(key, defaultValue);
    }

    /**
     * Writes settings to the file (replacing the key's line, else appending it) and updates the values read from now on. Many are
     * read once at startup, so the editor tells the player to restart.
     */
    public static synchronized void save(java.util.Map<String, String> changes) throws IOException {
        Path file = FMLPaths.CONFIGDIR.get().resolve(FILE);
        List<String> lines = Files.exists(file) ? new ArrayList<>(Files.readAllLines(file)) : new ArrayList<>(List.of(DEFAULTS.split("\n")));
        for (var change : changes.entrySet()) {
            String key = change.getKey();
            boolean done = false;
            for (int i = 0; i < lines.size(); i++) {
                String t = lines.get(i).strip();
                if (!t.startsWith("#") && t.startsWith(key) && t.substring(key.length()).strip().startsWith("=")) {
                    lines.set(i, key + " = " + change.getValue());
                    done = true;
                    break;
                }
            }
            if (!done) lines.add(key + " = " + change.getValue());
            Object previous = values().setProperty(key, change.getValue());
            if (key.startsWith("mods.alias.") && !java.util.Objects.equals(previous, change.getValue())) modAliasRevision++;
        }
        Files.write(file, lines);
    }

    private static synchronized Properties values() {
        if (values != null) return values;
        Properties p = new Properties();
        try {
            Path file = FMLPaths.CONFIGDIR.get().resolve(FILE);
            if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file)) {
                    p.load(r);
                }
            } else {
                Files.writeString(file, DEFAULTS);
            }
        } catch (IOException | RuntimeException e) {
            LOG.warn("Could not read {}; using the defaults: {}", FILE, e.toString());
        }
        return values = p;
    }

    private static String string(String key, String fallback) {
        String v = values().getProperty(key);
        return v == null || v.isBlank() ? fallback : v.trim();
    }

    /** {@code diag.<ledger>} (on; {@code diag.ledgers = false} switches every diagnostics ledger off): see {@code Degraded.Ledger}. */
    public static boolean diagLedger(String name) {
        return bool("diag." + name, bool("diag.ledgers", true));
    }

    /** {@code legacy.deepWorld1122} (on): 1.12.2 code can access blocks below y=0 (see World.isOutsideBuildHeight). */
    public static boolean deepWorld1122() {
        return bool("legacy.deepWorld1122", true);
    }

    /** {@code permissions.native.enabled} (on): legacy commands and 1.12.2 permission nodes are NeoForge permission nodes (LuckPerms, FTB Ranks). */
    public static boolean nativePermissions() {
        return bool("permissions.native.enabled", true);
    }

    /** {@code tags.common.enabled} (on): common and vanilla category tags for legacy bosses, mobs, foods, tools, buckets and fluids. */
    public static boolean commonTags() {
        return bool("tags.common.enabled", true);
    }

    private static boolean bool(String key, boolean fallback) {
        String v = string(key, null);
        if (v == null) return fallback;
        if (v.equalsIgnoreCase("true")) return true;
        if (v.equalsIgnoreCase("false")) return false;
        LOG.warn("{}: '{}' is not true or false; using {}", key, v, fallback);
        return fallback;
    }

    /**
     * {@code compat.<name>}: a switch of one mod's compatibility code (code under a {@code compat/} package reads its own key, so the mod's
     * name stays out of the core). Documented in docs/wiki/Configuration.md.
     */
    public static boolean compat(String name, boolean fallback) {
        return bool("compat." + name, fallback);
    }

    /** {@code bridges.<name>.enabled}: whether a library bridge (see {@code LibraryBridges} in the loader) is switched on; default true. */
    public static boolean bridgeEnabled(String name) {
        return bool("bridges." + name + ".enabled", true);
    }

    private static int positiveInt(String key, int fallback) {
        String v = string(key, null);
        if (v == null) return fallback;
        try {
            int n = Integer.parseInt(v);
            if (n > 0) return n;
        } catch (NumberFormatException e) {
            // reported below
        }
        LOG.warn("{}: '{}' is not a positive whole number; using {}", key, v, fallback);
        return fallback;
    }

    /**
     * {@code perf.<name>}: one tick-performance optimization (see {@code core.perf.Perf}, which reads these once). Unknown or
     * malformed values keep the default.
     */
    public static boolean perf(String name, boolean fallback) {
        return bool("perf." + name, fallback);
    }

    /** {@code mods.alias.<id> = <other id>}: a legacy dependency on the first id is satisfied by the second (the id itself when none). */
    public static String modAlias(String legacyId) {
        String other = string("mods.alias." + legacyId.toLowerCase(java.util.Locale.ROOT), null);
        return other != null ? other : legacyId;
    }

    /** FE per IC2 EU for the energy capability of IC2 tiles and items. */
    public static int fePerEu() {
        return positiveInt("energy.fePerEu", 4);
    }

    /** FE per BuildCraft MJ for the energy capability of BuildCraft power receptors. */
    public static int fePerMj() {
        return positiveInt("energy.fePerMj", 10);
    }

    /** FE per EU for FE received by a legacy IC2 tile or item (modern -> legacy); 0 = off. Defaults to {@link #fePerEu()}. */
    public static int fePerEuIn() {
        return nonNegativeInt("energy.fePerEu.in", fePerEu());
    }

    /** FE per EU for FE extracted from a legacy IC2 tile or item (legacy -> modern); 0 = off. Defaults to {@link #fePerEu()}. */
    public static int fePerEuOut() {
        return nonNegativeInt("energy.fePerEu.out", fePerEu());
    }

    /** FE per MJ for FE received by a BuildCraft power receptor; 0 = off. Defaults to {@link #fePerMj()}. */
    public static int fePerMjIn() {
        return nonNegativeInt("energy.fePerMj.in", fePerMj());
    }

    /** FE per MJ for FE extracted from a BuildCraft tile; 0 = off. Defaults to {@link #fePerMj()}. */
    public static int fePerMjOut() {
        return nonNegativeInt("energy.fePerMj.out", fePerMj());
    }

    private static int nonNegativeInt(String key, int fallback) {
        String v = string(key, null);
        if (v == null) return fallback;
        try {
            int n = Integer.parseInt(v.trim());
            if (n >= 0) return n;
        } catch (NumberFormatException e) {
            // reported below
        }
        LOG.warn("{}: '{}' is not a whole number of 0 or more; using {}", key, v, fallback);
        return fallback;
    }

    public static boolean modernizeTexturesEnabled() {
        return bool("modernizeTextures", true) && !org.kylepitcock.legacyconnector.core.pack.TextureStyle.old();
    }

    /** Whether legacy leaf textures that recolour the old vanilla leaves are rebuilt in the modern leaf pattern. */
    public static boolean modernLeavesEnabled() {
        return bool("textures.modernLeaves", true) && !org.kylepitcock.legacyconnector.core.pack.TextureStyle.old();
    }

    public static boolean oreBackgroundsEnabled() {
        return bool("oreBackgrounds.enabled", true) && !org.kylepitcock.legacyconnector.core.pack.TextureStyle.old();
    }

    /** Vanilla block texture name (no folder or extension) replacing the given legacy host, or null to keep the old rock. */
    public static String oreBackground(String key, String fallback) {
        String v = string("oreBackgrounds." + key, fallback).toLowerCase(Locale.ROOT);
        if (v.equals("legacy")) return null;
        if (!v.matches("[a-z0-9_/]+")) {
            LOG.warn("oreBackgrounds.{}: '{}' is not a texture name; using {}", key, v, fallback);
            return fallback;
        }
        return v;
    }

    /**
     * {@code events.skip}: legacy event handlers that are not registered, comma separated, as {@code full.ClassName#method} or
     * {@code full.ClassName#*} (for finding which legacy handler draws or does something unwanted).
     */
    public static java.util.Set<String> skippedEventHandlers() {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (String s : string("events.skip", "").split(",")) if (!s.isBlank()) out.add(s.trim());
        return out;
    }

    /** A name mapping list ({@code dimensions.names}, {@code biomes.names}, {@code blocks.names}; {@code default}), see {@link NameMappings}. */
    public static String names(String key) {
        return string(key, "default");
    }

    /** {@code textures.style}: auto (default), modern or legacy; see core/pack/TextureStyle. */
    public static String textureStyle() {
        return string("textures.style", "auto");
    }

    /** {@code legacyEmulation.enabled} (off): legacy emulation mode (core/emulation/LegacyEmulation). */
    public static boolean legacyEmulation() {
        return bool("legacyEmulation.enabled", false);
    }

    /** One switch of legacy emulation mode, {@code legacyEmulation.<name>} (on; only counts with the mode on). */
    public static boolean legacyEmulation(String name) {
        return bool("legacyEmulation." + name, true);
    }

    /** {@code dimensions.replacedEnd} (on): a mod that replaced the End's world provider generates the End (ReplacedEnd). */
    public static boolean replacedEnd() {
        return bool("dimensions.replacedEnd", true);
    }

    /**
     * {@code worldgen.modernDimensionTerrain}: false (default), eligible or true. For {@code ModernTerrain1710} false is "off", true
     * is "all" (every mod dimension); "off" and "all" are read as such. Anything unrecognised is the default.
     */
    public static String modernDimensionTerrain() {
        String v = string("worldgen.modernDimensionTerrain", "off").trim().toLowerCase(Locale.ROOT);
        if (v.equals("true") || v.equals("on") || v.equals("yes") || v.equals("all")) return "all";
        if (v.equals("false") || v.equals("off") || v.equals("no")) return "off";
        return v.equals("eligible") ? "eligible" : "off";
    }

    private static volatile java.util.Map<String, Integer> relief;

    /** {@code worldgen.dimensionRelief}: the extra relief (blocks) of a dimension, by its modern id; 0 for none. */
    public static int dimensionRelief(String dimension) {
        java.util.Map<String, Integer> table = relief;
        if (table == null) {
            table = new java.util.HashMap<>();
            String v = string("worldgen.dimensionRelief", "").trim();
            if (v.equalsIgnoreCase("default")) {
                try (var in = LegacyConfig.class.getResourceAsStream("/legacyconnector/dimension-relief.tsv")) {
                    if (in != null) {
                        for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                            if (line.isBlank() || line.startsWith("#")) continue;
                            String[] cols = line.split("\t");
                            if (cols.length >= 2) putRelief(table, cols[0], cols[1]);
                        }
                    }
                } catch (java.io.IOException e) {
                    // no built-in relief
                }
            } else {
                for (String part : v.split(",")) {
                    int eq = part.indexOf('=');
                    if (eq > 0) putRelief(table, part.substring(0, eq), part.substring(eq + 1));
                }
            }
            relief = table;
        }
        return table.getOrDefault(dimension, 0);
    }

    private static void putRelief(java.util.Map<String, Integer> table, String id, String blocks) {
        try {
            table.put(id.trim(), Math.max(0, Math.min(32, Integer.parseInt(blocks.trim()))));
        } catch (NumberFormatException e) {
            // ignored entry
        }
    }

    /**
     * The per-dimension override of {@code worldgen.modernDimensionTerrain.dimensions} for a legacy dimension id: "on", "force",
     * "off", or null when the dimension is not listed.
     */
    public static String modernDimensionTerrain(int dimension) {
        for (String part : string("worldgen.modernDimensionTerrain.dimensions", "").split(",")) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            int eq = t.indexOf('=');
            String id = (eq < 0 ? t : t.substring(0, eq)).trim();
            String mode = eq < 0 ? "on" : t.substring(eq + 1).trim().toLowerCase(Locale.ROOT);
            try {
                if (Integer.parseInt(id) != dimension) continue;
            } catch (NumberFormatException e) {
                continue;
            }
            return mode.equals("force") || mode.equals("off") ? mode : "on";
        }
        return null;
    }

    /** {@code oreDictionary.rawOresAsOres} (on): raw iron, gold and copper are in the 1.12.2 ore dictionary as oreIron, oreGold, oreCopper (VanillaOres). */
    public static boolean rawOresAsOres() {
        return bool("oreDictionary.rawOresAsOres", true);
    }

    /**
     * {@code oreDictionary.sameThings} (off): a legacy mod's plant, sapling, leaves, log, planks, food or seed and another mod's (or vanilla's) with the
     * same name share a tag, and legacy recipes take any of them (core/recipe/SameThings).
     */
    public static boolean sameThings() {
        return bool("oreDictionary.sameThings", false);
    }

    /** {@code combat.legacyArmor} (on): worn 1.7.10 armor pieces reduce damage by Forge 1.7.10's rule (see LegacyArmor1710). */
    public static boolean legacyArmor() {
        return bool("combat.legacyArmor", true);
    }

    /**
     * {@code combat.legacyAttacks} (on): legacy weapons hit with the old game's rules, no attack cooldown (ItemBridge). Ignored while
     * {@link #modernWeaponCombat()} is on.
     */
    public static boolean legacyAttacks() {
        return bool("combat.legacyAttacks", true);
    }

    /** {@code dimensions.ownWeather} (on): legacy mod dimensions keep weather of their own (core/DimensionWeather). */
    public static boolean dimensionOwnWeather() {
        return bool("dimensions.ownWeather", true);
    }

    /** Whether legacy block subtypes are flattened into blocks of their own (see BlockFlattening1710). */
    public static boolean flattenBlockSubtypes() {
        return bool("blocks.flattenSubtypes", true);
    }

    /**
     * {@code structures.locatable}: what legacy world generators build in place is recorded as modern structure starts, so
     * {@code /locate structure <mod>:legacy/<name>} finds it (LegacyGeneratorStructures).
     */
    public static boolean structuresLocatable() {
        return bool("structures.locatable", true);
    }

    /**
     * {@code villagers.jobSites}: job site blocks for the professions of 1.7.10 mods, {@code <profession id>=<block id>,...} (for example
     * {@code 243=minecraft:lectern}). 1.7.10 professions declare no block, so without an entry a modded villager has no job site (it keeps
     * its profession through its experience but does not work at one).
     */
    public static java.util.Map<Integer, String> villagerJobSites() {
        java.util.Map<Integer, String> out = new java.util.LinkedHashMap<>();
        for (String entry : string("villagers.jobSites", "").split(",")) {
            int eq = entry.indexOf('=');
            if (eq <= 0) continue;
            try {
                out.put(Integer.parseInt(entry.substring(0, eq).trim()), entry.substring(eq + 1).trim());
            } catch (NumberFormatException e) {
                // ignored entry
            }
        }
        return out;
    }

    /** {@code villages.legacyBuildings}: legacy mods' village buildings join the vanilla village house pools. */
    public static boolean villageLegacyBuildings() {
        return bool("villages.legacyBuildings", true);
    }

    /**
     * {@code legacyBiomeFrequency}: scales how much land legacy mod biomes take in the overworld (their TerraBlender region's weight
     * and their share of the vanilla biome they are modelled on). 1.0 is roughly their 1.7.10 share; 0 removes them from new chunks.
     */
    public static double legacyBiomeFrequency() {
        try {
            return Math.max(0.0, Math.min(10.0, Double.parseDouble(string("legacyBiomeFrequency", "1.0").trim())));
        } catch (NumberFormatException e) {
            return 1.0;
        }
    }

    /** {@code compat.rocketnautics.plasmaEveryTicks}: how often Rocketnautics' star plasma texture is rebuilt (1 = every tick, as the mod does). */
    public static int rocketnauticsPlasmaEveryTicks() {
        try {
            return Math.max(1, Integer.parseInt(string("compat.rocketnautics.plasmaEveryTicks", "4").trim()));
        } catch (NumberFormatException e) {
            return 4;
        }
    }

    /** {@code compat.hbm.fastTagStacks}: HBM's TagStack lists a tag's items from the tag, not by scanning the whole item registry. */
    public static boolean hbmFastTagStacks() {
        return bool("compat.hbm.fastTagStacks", true);
    }

    /** {@code compat.auroras.irisPackCheck}: Auroras asks Iris whether a shader pack is in use instead of whether shaders are switched on. */
    public static boolean aurorasIrisPackCheck() {
        return bool("compat.auroras.irisPackCheck", true);
    }

    /**
     * {@code render.irisCompat}: legacy rendering adapts to an Iris shader pack in use (sky, particle and glow geometry through
     * the programs Iris has for them, overlays and glows left out of the shadow map, no particles spawned by the shadow pass).
     */
    public static boolean renderIrisCompat() {
        return bool("render.irisCompat", true);
    }

    /**
     * {@code render.legacyShaders}: the GLSL programs of legacy mods are translated to GLSL 1.50 core and run (see
     * docs/wiki/Rendering.md, "Legacy shader programs"). Off: programs "link" but are never used and legacy code is told the
     * context has no shader support (the old behaviour).
     */
    public static boolean renderLegacyShaders() {
        return bool("render.legacyShaders", true);
    }

    public static boolean deepLayerEnabled() {
        return bool("deepLayer.enabled", true);
    }

    /** How a generator's deep layer is produced. */
    public enum DeepMode { OFF, SPLIT, SHIFTED }

    /** The deep layer mode of one generator (its mod id may be null): {@code deepLayer.mode} with the per-mod override lists applied. */
    public static DeepMode deepLayerMode(String modId, String generatorClass) {
        return deepLayerMode(modId, generatorClass, false);
    }

    /** As above; {@code numericIdVersion}: a 1.4.7 to 1.6.4 generator, which defaults to split unless {@code deepLayer.shiftedMods} lists it. */
    public static DeepMode deepLayerMode(String modId, String generatorClass, boolean numericIdVersion) {
        if (!deepLayerEnabled() || !deepLayerAllows(generatorClass)) return DeepMode.OFF;
        boolean shifted = !numericIdVersion && !"split".equalsIgnoreCase(string("deepLayer.mode", "shifted").trim());
        if (listed("deepLayer.splitMods", modId, generatorClass)) shifted = false;
        else if (listed("deepLayer.shiftedMods", modId, generatorClass)) shifted = true;
        return shifted ? DeepMode.SHIFTED : DeepMode.SPLIT;
    }

    private static boolean listed(String key, String modId, String generatorClass) {
        for (String s : string(key, "").split(",")) {
            s = s.trim();
            if (s.isEmpty()) continue;
            if (modId != null && s.equalsIgnoreCase(modId) || generatorClass.startsWith(s)) return true;
        }
        return false;
    }

    /** {@code deepLayer.spreadSteps}: see {@code OreSpread}. */
    public static int deepSpreadSteps() {
        return nonNegativeInt("deepLayer.spreadSteps", 5);
    }

    /** {@code deepLayer.spread} (on): see {@code OreSpread}. */
    public static boolean deepSpread() {
        return bool("deepLayer.spread", true);
    }

    public static boolean deepLayerAllows(String generatorClass) {
        for (String prefix : excluded()) if (generatorClass.startsWith(prefix)) return false;
        return true;
    }

    private static List<String> excluded;

    private static synchronized List<String> excluded() {
        if (excluded == null) {
            List<String> out = new ArrayList<>();
            for (String s : string("deepLayer.excludeGenerators", "").split(",")) if (!s.isBlank()) out.add(s.trim());
            excluded = out;
        }
        return excluded;
    }

    // ------------------------------------------------------------------ perf.* (memory and speed switches)

    /** {@code perf.releaseUnloadedLevels}: legacy views of unloaded levels and stopped servers are released (see LevelReleases). */
    public static boolean perfReleaseUnloadedLevels() {
        return bool("perf.releaseUnloadedLevels", true);
    }

    /** {@code perf.sweepRemovedPlayers}: views of players removed for good (died and respawned, logged out) are swept. */
    public static boolean perfSweepRemovedPlayers() {
        return bool("perf.sweepRemovedPlayers", true);
    }

    /** {@code perf.sweepDeadViews}: views of closed connections and of removed or unloaded inventories are swept. */
    public static boolean perfSweepDeadViews() {
        return bool("perf.sweepDeadViews", true);
    }

    /** {@code perf.weakStackViews1122} (off): 1.12.2 item stack views without capabilities are held weakly (see Stacks1122). */
    public static boolean perfWeakStackViews1122() {
        return bool("perf.weakStackViews1122", false);
    }

    /** Legacy particles of the built-in particle classes are not drawn outside the view frustum. */
    public static boolean perfCullLegacyParticles() {
        return perf("cullLegacyParticles", true);
    }

    /** Mod particles that draw themselves are culled too (a beam from outside the view may disappear: off by default). */
    public static boolean perfCullModParticles() {
        return perf("cullModParticles", false);
    }

    /** 1.7.10's {@code GameSettings.particleSetting} follows the vanilla particle option. */
    public static boolean perfParticleSetting() {
        return perf("particleSetting", true);
    }

    /** Identical generated block models of a legacy block's metadata values are written once and shared. */
    public static boolean perfShareBlockModels() {
        return perf("shareBlockModels", true);
    }

    /** Legacy items with identical generated item models share one baked model. */
    public static boolean perfShareItemModels() {
        return perf("shareItemModels", true);
    }

    /** A legacy mod texture location keeps the modern location it binds. */
    public static boolean perfCacheTextureLocations() {
        return perf("cacheTextureLocations", true);
    }

    /**
     * {@code debug.dumpPacks} (JVM flag {@code -Dlegacyconnector.dumpPacks=<folder>}, which wins): every generated resource and data pack is
     * written to {@code <folder>/<pack id>/} each time it is built (assets, recipes, tags, ...), for checking what the layer generated.
     * {@code true} means {@code .legacyconnector/pack-dump} in the game folder; empty or {@code false}: off (default).
     */
    public static java.nio.file.Path dumpPacksDir() {
        String v = org.kylepitcock.legacyconnector.core.flags.Flags.DUMP_PACKS.get();
        if (v == null || v.isBlank()) v = string("debug.dumpPacks", "");
        v = v.trim();
        if (v.isEmpty() || v.equalsIgnoreCase("false")) return null;
        if (v.equalsIgnoreCase("true")) return java.nio.file.Path.of(".legacyconnector", "pack-dump");
        return java.nio.file.Path.of(v);
    }

    /** Generated pack files move to a disk file once read instead of staying in memory for the session. */
    public static boolean perfPackSpill() {
        return perf("packSpill", true);
    }

    // ------------------------------------------------------------------ perf.* (world load and other performance switches)

    /**
     * {@code perf.lazyPackMetadata}: the generated packs opened only for their metadata (once per pack repository scan) generate no
     * content (they built every file each time: about 0.2 to 0.7 s per scan for the data pack in ATM10).
     */
    public static boolean perfLazyPackMetadata() {
        return bool("perf.lazyPackMetadata", true);
    }

    /**
     * {@code perf.biomeJarCache}: the vanilla biome templates and the vanilla/NeoForge biome tags legacy biomes are generated from are
     * read from the jars once per session (every data pack build read them again: about 0.2 to 0.4 s per build in ATM10).
     */
    public static boolean perfBiomeJarCache() {
        return bool("perf.biomeJarCache", true);
    }

    /**
     * {@code items.modernCombat}: legacy swords and tools join 1.21's attack cooldown as 1.9 fitted vanilla's (a sword swings at 1.6 and
     * deals 1 less, pickaxes 1.2, shovels and axes 1.0). Off: they keep the bare-hand speed (no cooldown), as before.
     */
    public static boolean modernWeaponCombat() {
        return bool("items.modernCombat", false);
    }

    /**
     * {@code perf.asyncBiomeSample}: the "Biome sample around spawn" diagnostic (1089 biome source lookups after the server started)
     * runs on a background worker instead of the server thread that the joining player waits for.
     */
    public static boolean perfAsyncBiomeSample() {
        return bool("perf.asyncBiomeSample", true);
    }

    /**
     * {@code quarantine.enabled}: when true, translated 1.16.5-1.20.1 mods that fail during loading are written to
     * {@code .legacyconnector/quarantine.tsv} and skipped on the next launch. Off by default.
     */
    public static boolean quarantineEnabled() {
        return bool("quarantine.enabled", false);
    }
}
