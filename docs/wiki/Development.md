# Development

Building and testing Legacy Connector. Requires JDK 21 (newer JDKs fail with "Unsupported class file major version"). Back to [Home](Home.md).

Requires JDK 21.

```sh
./gradlew build                 # runtime mod + loader (also builds the distributable jar)
./gradlew test                  # self-contained unit tests; no local mod corpus is required
./gradlew actualModTest         # opt-in JUnit checks against locally supplied original jars
./gradlew bundleJar             # single distributable jar: build/dist/legacyconnector-<ver>.jar, the ONLY jar for a mods folder
                                # (build/libs/*-runtime-only.jar has no loader: every legacy mod is then rejected as built for an old Minecraft)
./gradlew runClient             # dev client, mods from run/mods
./gradlew runServerTest         # headless smoke test with run-servertest/mods; the fixture mod self-tests and stops
LEVELTYPE=biomesoplenty:biomesop tools/dev/run-subset.sh biomesoplenty   # same, in a mod's world type
tools/dev/run-subset.sh hbm thaumcraft     # server test over a few mods only, with the
                                # block/item/entity self tests; the whole corpus takes minutes
PARTS=blocks,entities tools/dev/run-subset.sh hbm   # only those self tests (-PselfTestParts=... on runServerSubTest): skips the
                                # dimension, worldgen and village tests, about 6 of the 11 minutes of a pack run
./gradlew runClientTest         # client smoke test (run-clienttest, mods linked from run/mods): reports per mod
                                # which models show the missing texture, then quits
tools/dev/run-screenshot-test.sh agricraft appliedenergistics   # graphical test: creates a world (WORLDTYPE=biomesoplenty:biomesop
                                # for BoP), builds block/item showcases, writes screenshots to run-screenshots/shots
SCENARIO=village tools/dev/run-screenshot-test.sh witchery agricraft   # flies over the nearest village (legacy village components)
SCENARIO=gui MODS=rftools tools/dev/run-screenshot-test.sh rftools mcjtylib   # right-clicks each block of the mods and
                                # screenshots the screens that open (custom GUIs); SCENARIO=portal tests a Twilight Forest portal
SCENARIO=machines WORLD=minecraft:flat tools/dev/quick-shots.sh   # machine audit: every recipe category whose machine is a legacy
                                # block (or placed by a legacy placer item) is placed, fed its first recipe through the item/fluid
                                # capabilities, powered (energy capability, coal, water, shaft power and per-element energy through the
                                # machine's own receiver methods) and run at tick rate 200, 16 machines side by side per batch
                                # (-Dlegacyconnector.machineAuditBatch); one MACHINE TEST PASS/MANUAL/FAIL line each, its GUI photographed.
                                # MACHINE_AUDIT_LIST=1 lists the categories only, MACHINE_AUDIT_MODS=ns,... and MACHINE_AUDIT_ONLY=item ids narrow it
tools/dev/docker-headless.sh run-screenshot-test.sh ...        # same, inside a Linux container with a virtual display
                                # (Xvfb + Mesa; needs `colima start`), so no window opens on the desktop;
                                # also works for run-client-test.sh
tools/dev/session.sh start <jar fragments>   # one long-lived headless client you drive without restarting it:
tools/dev/session.sh send cmd "legacyconnector dim 7"   # run a command / open GUIs / `mouse x y` / `click x y` / `useitem` / `inv` / `info` ...
tools/dev/session.sh shot name                 # screenshot -> ~/.cache/legacyconnector-docker/work/run-screenshots/control/out/name.png
tools/dev/survey.sh <namespace> <name>         # places every block of a mod on a sky platform and screenshots it
./gradlew checkLegacyMod -PlegacyJar=/path/a.jar,/path/b.jar   # e.g. every jar in test-mods/
                                # translate offline as one modset, list unlinkable references,
                                # generate + JVM-verify the synthesized API (no game launch)
```

Local builds use `<base>-snapshot.<UTC timestamp>` for the distributable JAR and the NeoForge mod version, for example
`legacyconnector-0.5.2-snapshot.20261126T061500Z.jar`. Pass `-Pmod_version=0.5.2` to `bundleJar` to use that exact version.

Normal `test`, `check` and `build` exclude JUnit tests tagged `actual-mod`. These checks run only through
`actualModTest`; unavailable local fixtures are reported as skipped. This task deliberately does not cache results because
it discovers developer-supplied archives and translated jars dynamically.

The current original-jar checks use the sibling `Minecraft Beta 1.7.3 Mods Archive - 1000+ Mods` directory for audio,
translated Mo' Creatures/More Creeps fixtures under `run-b173-single/` for renderer capture, and
`build/devtools/b1.7.3/client.jar` for Beta model comparisons. None of these files is required by the normal build or shipped
in the repository. The `testmods` fixture jar is generated from the API stubs and Forge/MCP metadata resolved by Gradle;
`build/devtools/legacy-1.7.10.sig` is not a build prerequisite.

In-game self-tests under the runtime sources are compiled normally, but execute only when their self-test flag is enabled.
The explicit server test tasks enable `legacyconnector.entitySelfTest`; ordinary builds do not launch them.

Development commands (operator, any world): `/legacyconnector mods` lists the loaded legacy mods;
`/legacyconnector dim list|<id> [pos]` switches to a legacy dimension; `/legacyconnector gui <mod> <id> [pos]` opens a mod
GUI by its `IGuiHandler` id; `/legacyconnector place <block> [meta]`, `give <item> [meta] [count]` and `spawn <entity> [count]`
create legacy content with metadata; `/legacyconnector list <blocks|items|entities> <mod>` prints a mod's ids; `/legacyconnector biome <id>` jumps to a legacy biome; `/legacyconnector inspect`
describes the block or entity you look at (legacy class, metadata, tile entity, render type). Ids tab-complete.

Project layout:

| Path | What |
|---|---|
| `loader/` | FML locator service: jar inspection, translation, linking, API synthesis, caching, report |
| `src/main/java/legacyconnector/v1_7_10/` | 1.7.10 shim (legacy package names, relocated) |
| `src/main/java/org/kylepitcock/legacyconnector/` | runtime: bootstrap, bridges to NeoForge, JDK/library compat, synth runtime |
| `testmods/` | fixture mod compiled against legacy API stubs, built like a real 2014 jar |
| `tools/` | developer scripts: reference data download, signature/hierarchy extraction, API lookup, shim hierarchy audit |
| `tools/docker/`, `tools/dev/` | headless-display container image; dev test scripts (subset server test, client/screenshot tests) |
| `test-mods/` | (not committed) local corpus of real legacy mods for `checkLegacyMod` / `runServerTest` |

Reference data (MCP mappings, Forge userdev sources, Mojang client jars) is downloaded into `build/devtools/` by
`tools/fetch_devtools.sh` and the extraction scripts; none of it is committed. Only class names and supertypes
(`hierarchy.txt`) and MCP name tables are shipped.

To regenerate the 1.7.10 hierarchy data:

```sh
tools/fetch_devtools.sh
python3 tools/extract_legacy_signatures.py 1.7.10   # needs build/devtools/mojang/client-1.7.10.jar
python3 tools/extract_legacy_hierarchy.py 1.7.10
```

## Test workflow notes

- `./gradlew compileJava` is the compile check. It is incremental (a change recompiles the changed sources and what depends on them):
  javac's output (`build/classes/java/main`) stays as compiled, and `widenShimClasses` copies it to `build/classes/java/widened` and makes
  the shim public and non-final there (`ShimAccessWidener`); that copy is the main source set's classes (runs, jars, the shim index).
  `--rerun` forces a full recompile, needed only if the incremental state is suspect. Then
  `./gradlew generateShimIndex`, which catches "phantom field access" errors: shim code must read legacy fields that exist only as virtual
  fields through the `mcc$get$`/`mcc$set$` accessors.
- `./gradlew checkShimMembers` (part of `check`) compares the public/protected members of the shim with `tools/dev/shim-members.txt.gz`:
  members may be added, never silently removed or changed (name, descriptor, static or instance), because a mod that linked against one turns
  into an unresolved reference (`gap_shim` in the probe). Accept an intended removal or record additions with
  `python tools/dev/check_shim_members.py --update` and say so in the commit.
- `tools/dev/run-corpus.sh [dir]` runs the server self test over a whole directory of jars. Run only one server at a time and never compile
  while one runs.
- Translation results are cached per jar and mod set (`run-*/.legacyconnector/cache`). The key holds the loader build id (the compiled
  loader plus every table under `loader/src/main/resources/legacyconnector`, so a new call, class or library row re-translates too), the runtime's
  digest and the shim index digest, so a rebuilt loader, linker, stubber or shim re-translates by itself and no cache has to be deleted by
  hand. Unused entries are pruned. Translation reads only the runtime classes that legacy coremods patch against
  (`LegacyCoreModTransformers.ShimLoader`) besides the shim index, so a translating launch records those entries in
  `cache/runtime-reads.txt` (`RuntimeReads`; a union over mod sets, kept by the pruning) and later launches hash just those entries, from the
  embedded runtime jar in a game ("runtime keyed on the N class files legacy coremods read") or from the build folders in a development run
  ("development runtime keyed on ..."), tens of ms. A new build that changes none of them and no shim member keeps every cached jar (before,
  every game build re-translated all legacy jars, about 2 minutes for an 85-jar pack). Without the list (a new cache folder) the whole
  embedded jar is hashed, or in a development run the `legacyconnector%%<dir>` entries of `fml.modFolders` ("development runtime hashed",
  about 1.3 s); the launch that writes the list and the one after it translate again, once. Versions without legacy coremods (1.20.1) leave
  the runtime part out of their keys: their translation reads no runtime class file.
- **1.20.1 translations are cached per jar, not per mod set.** Their key holds the jar and the launch-wide inputs (coremod and access
  transformer jars, cross-version packages, renamed ids, side-by-side plan, library fallback roots) but not the bytes of every other jar. What
  the translation asked about the rest of the set is written beside it as `<entry>.deps.txt` (`TranslationDeps`): each class of another
  legacy jar it looked up (with the jars that define it), each question to the native 1.21.1 mods (`NativeClasses1201`), each dependency it
  kept required. A later launch reuses the entry while every answer is the same, so adding or removing a mod re-translates only the jars that
  used it ("X is translated again: what it used of the mod set changed (...)"). A translation that walks the whole set is marked `whole` and
  keyed on the full set as before. `-Dlegacyconnector.translationDeps=false` keys every 1.20.1 translation on the whole set again. The
  shared cache (`LEGACYCONNECTOR_SHARED_CACHE`) carries the dependency file; `tools/dev/corpus_run_1201.py` points every start and shard at
  one shared cache (`--shared-cache`, default `legacyconnector-corpus-cache` in the temp folder), since its run folders are wiped per start.
- **API-only libraries beside native 1.12.2 replacements.** Put the original Forge 1.12.2 API jar under `mods/1.12.2/api/` and set
  `mods.alias.<legacy-id>=<native-id>` in `config/legacyconnector.properties` (for example, `mods.alias.tconstruct=modernfoundry`). The
  loader isolates classes under each declared mod's main package, strips Forge entrypoint/config annotations, and exposes the original
  API under relocated package names to legacy callers while the native mod owns runtime content. Duplicate legacy mod jars take precedence
  and disable the API-only copy. Keep these source jars user-supplied; do not commit them. This is a linkage/API bridge: content callbacks,
  native data formats and behavior still need explicit adapters and runtime verification.
- **Shared translation cache (optional, off by default).** Worktrees that run the same suites each retranslate the same jars. Set
  `LEGACYCONNECTOR_SHARED_CACHE=<dir>` (or `-Dlegacyconnector.sharedCache=<dir>`; `build.gradle` forwards the variable to every game run, so
  `verify.sh`, `run-subset.sh` and `quick-shots.sh` pick it up) and a local cache miss is first looked up there by the full 256-bit key (jar bytes, mod-set digest,
  loader build id, runtime and shim index digests, side, 1.2.5 hosting, and the compat/workaround/debug switches set to a non-default value); a
  local translation is published there. An entry is a directory `<key>/` with the translated jar, its `.synth.txt`/`.links.txt`/`.risk.txt` and a manifest of
  sizes and SHA-256 hashes; it is built under a `.tmp-` name and renamed into place atomically, never overwritten, verified on every read (a corrupt entry is
  logged and ignored) and restored by hard link when the volume allows it, else copy. Processes of several worktrees can share one directory (no lock is held
  while translating; the loser of a race discards its copy). Publishing runs on one low-priority background thread, so the game does not wait for the copy (after a loader
  rebuild every jar of a big pack is published again, which took about a minute in line); a launch that ends first leaves only `.tmp-` folders, which readers ignore.
  The log has one line per hit and publish and a summary line (`shared cache ...: N hit(s), M miss(es), K published`, plus the count still publishing)
  after the translation. The directory only grows: delete it to reset. To measure the gain: run one suite in worktree A, then the same suite in worktree B (both with the variable set); B logs hits instead of `translated ...` lines.
- On a Windows desktop (no Docker) `tools/dev/quick-shots.sh` runs the graphical test directly in about a minute (superflat world, short render
  distance, a dozen blocks and items per mod); mods go in `run-screenshots/mods`.
- **Pack mode (a whole modpack, one command).** `PACK=<mods folder or instance folder> tools/dev/pack-shots.sh` (Windows desktop, no Docker)
  runs the graphical test on every mod of a pack: a hidden, muted client, a superflat world, 6 blocks and 6 items per mod spread over each mod's
  registry, then `tools/dev/perf/shot_timeline.py` prints where the time went. Details:
  - The pack is only read. `tools/dev/pack_sync.py` mirrors its jars (sub folders kept, so `mods/1.20.1/` stays) into `run-pack-<name>/mods`, copying
    only changed jars (hard links on the same volume), and copies the files of its `config/`, `defaultconfigs/` and `kubejs/` that the game folder lacks.
    `MC=1.20.1` puts top-level jars that are not NeoForge mods into `mods/1.20.1/` (a plain Forge pack folder). The performance mods of `run-perfmods/`
    are added unless the pack already has them or a mod they cannot run beside (Embeddium keeps Sodium out; `perfmods_filter.py --skip-present`).
  - One Gradle run (`writeScreenshotTestLaunch`) writes the client's java command to `build/moddev/screenshotTestLaunch.txt`; every run after that
    starts java directly with its own heap and `legacyconnector.shot*` properties (`BUILD=1` writes the command again after code changes). It is
    written with `-PembeddedLibs`: the legacy-era libraries (Scala 2.11...) are read from `build/legacy-libs` as in the release jar, because on the
    class path they clash with a pack's own copies (`Modules kotori_scala and scala.library export package scala.runtime`).
  - The world is kept: the first run of a mod set creates `saves/pack-<hash of the mod set>`, later runs open it (`legacyconnector.shotLoadWorld`
    creates the named world when it does not exist yet). `FRESH_WORLD=1` makes a new one.
  - The translation cache of the game folder is reused, and the shared cache (`LEGACYCONNECTOR_SHARED_CACHE`, default `~/.cache/legacyconnector/translations`)
    fills a new game folder or worktree.
  - Settings: `BLOCKS`/`ITEMS` per mod, `MODS` (only these mod ids), `SKIP` (`shotSkip`), `TOUR`, `RD`, `WORLD`, `SEED`, `SCENARIO`, `WIDTH`/`HEIGHT`, `HEAP`
    (default 10G; the run does not start unless the heap plus 2 GB is free), `NOPERF=1`, `JVM_EXTRA` (for example a JFR recording), `PACE=fixed`.
    The client runs below normal priority and without a sound device (`ALSOFT_DRIVERS=null`; the test also sets every volume to zero for the session);
    it is stopped (by its logged process id only) on a failure marker, after `STALL` seconds without log output or after `MAXRUN` seconds.
  - **Tick-driven waits** (`legacyconnector.shotPace=ready`, the default for every screenshot test): a step waits until the client has every chunk within
    the render distance around the camera and every visible section is compiled (three ticks in a row), a showcase until the client has the placed
    blocks and the camera arrived, an item page until the inventory holds exactly the given items; each with a cap that is logged
    (`Screenshot wait: ...`). Screenshots are encoded and written off the render thread. `shotPace=fixed` restores the old fixed tick counts (to compare
    shots of both paces). The watchdog counts 25 minutes from the last screenshot, not from the start, so a long pack run is not cut off.
  - The shot list is the same in every run of a mod set: each mod's blocks and items are taken in registry id order (a registry's `entrySet()`
    follows identity hash codes, so the sample used to change from launch to launch), which makes screenshots of two runs comparable.
  - A test run marks Jade's development-only translation check as done (`compat/jade/JadeDevCheck`): in a development game a missing plugin
    config translation throws an `AssertionError` when the first screen opens, Minecraft rolls the resource packs back and loads every resource a
    second time (about 80 s in ATM 9). A production game never runs that check.
  - Every run tests the whole mod set: the script deletes `.legacyconnector/quarantine.tsv` before each launch, so a mod that failed in the previous
    run (which a player's game would leave out at the next launch) is loaded and reported again.
  - ATM 9 (1.20.1, 436 jars, 6 + 6 per mod, about 142 shots): 845 s before, 338 s after on the same desktop; the table is in
    `docs/agent-notes/atm9-visual-test-speed-2026-12-14.md`.
- `tools/dev/perf/shot_timeline.py <latest.log>` reads any graphical test log: time to mod construction, title screen, data packs, spawn, first and
  last shot, the time per shot kind, a resource reload rolled back after an error, recipe parse errors (and the time `StackOverflowError` ones
  took) and translation cache hits/misses.
- Headless server probing (no window): `./gradlew runServerSubTest -PautostopTicks=0 -PserverScript=probe -PserverScriptMod=<legacy mod id>` runs a long-lived server that executes
  the `*.js` files dropped into `run-subtest/probe` on the server thread (Nashorn, `core/ServerScript.java`); `tools/dev/server-script.sh -f file.js` submits one and prints the answer
  (globals persist; a function `onTick(n)` runs every tick). `tools/dev/fisk/lib.js` is a library for it: it joins fake clients (a captured connection that answers keep-alives and
  summarises every packet the server sends, so data syncing and custom packets can be checked), puts a hero suit on, drives data vars and interactions and runs multi-tick scenarios
  (`scenario([step, ...])`, a step may return the ticks to wait; `tools/dev/fisk/wait.sh` waits and prints). The `probe-*.js` and `*-sweep.js` files there are the Fisk's Heroes
  ability checks (damage, beams, web, shield throw, sizes, gravity, healing, recipes, machines, items). A fake client never moves its chunk view by itself: `tp()` tells the chunk map.
  `tools/dev/fisk/probe-client-keys.js` is the client-side counterpart (run with `tools/dev/js.sh -f` in a control session wearing the Mk50 chest piece): it records, per client tick, every change of the worn suit, the nanites data, sprint/sneak state, the ability keys and the key hint list the HUD draws, and `FLK.report()` prints them (the key hint flicker and the dead Iron Man blade/cannon of issue #118).
- Live probing: start a session with `SCENARIO=control tools/dev/quick-shots.sh`, then `tools/dev/js.sh '<JavaScript>'` evaluates in the running
  game (bindings `mc`, `server`, `log`; any class via `Java.type(...)`).
- Headless server probing: `./gradlew runServerSubTest -PserverTickScript=<file.js> [-PserverTickScriptFrom=200]` evaluates the file on every server tick
  (bindings `server`, `tick` counted from the first run, `log`; globals persist, so place on one tick and read on the next); output is logged as
  `SERVERSCRIPT:`. Example: count a mod's blocks per height over the loaded overworld chunks.
  `tools/dev/server-scripts/lib.js` (prepend it: `cat lib.js script.js > run.js`) adds `realPlayer(name)` (a real, non-fake `ServerPlayer` on an embedded
  channel, so mods that skip fake players keep progression data), `placeTile` (right-click placement with the item), `P(label, fn)` (catch + short stack) and
  `legacy(...)`/`lworld(...)` wrappers; `chromaticraft-*.js` there are worked examples (research walk and a finished casting-table cast, dimension 60 stay, machines).
- `tools/dev/thaumcraft/lib.js` (fake player, `scanAt` = what the Thaumometer computes for a block) and `scan-thaumometer.js` (real `ItemThaumometer.doScan` on placed blocks, PASS/FAIL per block) run on a `-PserverScript=run-subtest/probe -PserverScriptMod=thaumcraft` server (submit `lib.js` first; the directory is relative to `run-subtest`). Place blocks inside chunk 0,0 only: a block in an unloaded chunk makes the script block the server thread on chunk generation.
  `SERVERSCRIPT:`. Example: count a mod's blocks per height over the loaded overworld chunks. Ready-made gameplay rigs live in `tools/dev/server-scripts`
  (`lib.js` places items through a fake player's `useOn`, forceloads the area and reads tiles/fields; ElectriCraft generator -> wire -> motor/battery/RF cable
  chains and ReactorCraft fission reactor, steam turbine -> shaft and radiation rigs). Gotchas: `forceload add` takes block coordinates, not chunk coordinates
  (otherwise the rig unloads after one tick); legacy mods that kill entities outside y 0..256 (DragonAPI particle entities such as ReactorCraft neutrons) need
  rigs at y >= 0; calling methods on a tile whose class mentions an absent optional API (BuildCraft) from Nashorn throws `NoClassDefFoundError`, so read fields via `f()`.
- Gameplay scenarios without a window: `tools/dev/run-server-script.sh <scenario> [autostopTicks] [firstScriptTick] [--fresh]` runs a file of
  `tools/dev/server-scripts/scenarios` with the helpers of `lib.js` (platform, placement through the real item use with a fake player, field access,
  a task scheduler) and `rig.js` (engine, shafts, machine in a line, also machines fed from below through a bevel gear). The RotaryCraft set builds
  real engines, gearboxes, clutches and machines, powers them and asserts power, fluids, items, GUIs (containers and shift-click), capabilities
  (items, fluids, RF), persistence across a restart (`persist`, run twice) and the handbook data. Jars go in `run-subtest/mods/1.7.10`.
- Legacy mod jars are supplied by the developer and never committed (`test-mods/` is gitignored).

## Coremod probes

Server scripts that check the coremod places of [Coremods](Coremods.md) without a player (run one server at a time, with the coremod jars of one version in
the sub-test directory, and `-PcoremodReport` to list the places without equivalent):

- `tools/dev/coremod-sites-1122-probe.js` (1.12.2 round 4 and 5 places: AppleCore, AutoRegLib, Charm, Quark, RandomThings),
  `tools/dev/coremod-sites-1710-probe.js` (1.7.10 round 3, Fisk's Heroes first) and `coremod-sites-1710-probe2.js` (round 6: checks the hook mixins applied,
  drives collision boxes and the light probe, times the hot paths with `CoremodHotPathBench`, `-Dcm.bench=false` skips that). Each loads every mixin target
  (a mixin that does not apply throws there) and drives what a server can reach. Run:
  `./gradlew runServerSubTest -PsubTestDir=run-cm -PserverTickScript=<abs path of the script> [-PautostopTicks=1500]`. With no player in the world,
  chunks only tick when forced: the 1.12.2 probe calls `level.setChunkForced(0, 0, true)` first.
- `./gradlew probeCoremodHooks -PlegacyJar=a.jar,b.jar [-Psites=true] [-PvanillaJar=client-<mc>.jar] [-PforgeJar=forge-<ver>-universal.jar]` (with -PforgeJar the classes are scanned as Forge patched them, as at run time) lists what each coremod's transformers change; results
  go to `tools/dev/agent-tasks/coremod-sites-*.md` and `coremod-structural-additions.md`.
- Gameplay probes of single issues, in the same style (`-PserverTickScript`, optionally `-PserverTickScriptFrom=<tick>`; they load `lib.js` or
  `lib-reika.js` of their folder): `tools/dev/server-scripts/traincraft-diagonal.js`, `traincraft-slope.js`, `traincraft-fluids.js` (Traincraft, #105) and
  `tools/dev/thaumcraft/` (`bone-bow.js`, `node-jar.js`, `node-jar-create.js`, `crucible-*.js`, `golem-gather.js`, `scan-thaumometer.js`; submit `lib.js`
  first, read the result with `tools/dev/server-script.sh '<expression>'`; #152).
- The link probe checks its own run matching with `python tools/compat/probe.py --self-test` (see Link probe below).
- `run-perfmods/irisveil-0.4.0.jar` (Iris Veil Compat) crashes the client at start-up without the Veil library
  (`ClassNotFoundException foundry.veil...`). `quick-shots.sh` and `verify-client.sh` therefore copy the performance mods through
  `tools/dev/perfmods_filter.py`, which skips (with a printed line) every jar whose mandatory dependency (`neoforge.mods.toml`, `type="required"`)
  no jar of the set or the game's mods folder provides; Veil, which the jar's toml only lists as optional although its mixins need it, is
  listed in `EXTRA_REQUIRES`. Nothing is deleted from `run-perfmods/`. Unit tests: `python -m unittest test_perfmods_filter` in `tools/dev`.
- `quick-shots.sh` turns on ModernFix's dynamic resources (`mixin.perf.dynamic_resources=true`: models load when first needed, which cuts the
  longest part of a large pack's start) in the test folder's `config/modernfix-mixins.properties` whenever ModernFix is among the performance mods.
  `DYNRES=0` leaves the option alone, for example to tell a missing model caused by on-demand loading from one the layer caused.

## Quiet merge gate

`tools/dev/gate.sh [compile|index|check ...]` prints one line per step and ends with an unmistakable last line, `gate: ok` or
`gate: FAILED (<stage>)`, and exits non-zero on failure. Pipes hide exit codes (`bash tools/dev/gate.sh | tail -3 && next` runs `next` even when the
gate failed): check the last line, do not chain after a pipe (or use `set -o pipefail`).

## Headless NeoForge server smoke test

The `Check` workflow runs a separate **NeoForge Server Smoke Test** job for pull requests. It launches a dedicated NeoForge 1.21.1
development server with Legacy Connector, generates a fresh flat world, runs 100 ticks, and checks that the server saves and exits.
It needs no legacy mod jars. On failure, the workflow uploads the Gradle log, server log, and any crash reports.

To run the same check locally with JDK 21, review the [Minecraft EULA](https://aka.ms/MinecraftEULA) and, if you accept it, run
`MINECRAFT_EULA=true bash tools/dev/server-smoke.sh`. Each run keeps its world and logs in a fresh directory under
`build/devtools/server-smoke/`. Use the regression suites below to verify individual legacy mods.

## Dimension tour (would the watchdog have fired?)

`-Dlegacyconnector.dimensionTour=true` on a server run visits every dimension in turn for `legacyconnector.dimensionTourSeconds` (75)
the way a sprinting player would: a view-distance chunk ticket that moves 5.6 blocks a second in a straight line from spawn (0,0 outside
the overworld), so chunks generate, load and tick as on a visit. Every gap between two server ticks is timed against the watchdog limit
(`max-tick-time`, 60 s by default). While one tick runs past 10 s, 30 s and the limit, the server thread's stack is logged. At the end,
one line per dimension ("longest tick gap", chunks loaded, `ok` or `WOULD WATCHDOG`) and the server stops. Set `max-tick-time=-1` in the
run's server.properties, so a stall is measured instead of ending the run (`core/DimensionTour`).

## Regression suites

`tools/dev/verify.sh [--update] [suite ...]` runs the headless server self test unattended over named jar sets and compares the result with a
committed baseline (no argument runs every suite; about 2 to 5 minutes per suite, 15 minutes at most).

- **Suites** are `tools/dev/verify/suites/<name>.txt`, one `<version-folder> <jar-name-fragment>` per line (`1.7.10`, `1.12.2`, `1.6.4`, `1.5.2`,
  `1.4.7`, `1.20.1`, `b1.7.3`; the fragment is matched case-insensitively against jar file names; `#` starts a comment). Use a version in the
  fragment when other versions ship the same mod name (`CodeChickenCore-1.7.10`).
- **Jars** are never downloaded or committed. They are looked up in the gitignored folders of the main checkout
  (`JAR_ROOT`, default `Y:/Programming/Minecraft/Retrofit`: `test-mods*`, `run-subtest/mods`, `run-screenshots/mods`, ...; the list is `SEARCH` in the
  script) by `tools/dev/verify/picker.py`. Each jar has an inferred Minecraft version (a version token in its file name, else its folder such as
  `test-mods-164` or `1.12.2 test mods`); a line's version prefers jars of that version, never takes a jar of another version, and the picker
  reports SETUP (the suite is not run and counts as a failure) when the pick is ambiguous (differently named unlabelled jars compete, or a `lib` line
  matches several versions). `tools/dev/verify.sh --list [suite ...]` is the dry run that prints the pick per line without starting anything; a
  real run prints the picks into the suite log (`build/devtools/verify-<suite>-jars.txt`, `run-verify/<suite>/logs/verify-jars.txt`). A suite
  with a missing jar is reported as SKIP with the missing fragment, not as a failure. Fragments take `*` and `[`/`]` as wildcards.
- **Run:** each suite gets a fresh game directory `run-verify/<suite>` (mods copied into `mods/<version>/`, eula and `server.properties` taken from the
  main checkout's `run-subtest` with a free port, no world, no translation cache) and runs `./gradlew runServerSubTest -PsubTestDir=... -PautostopTicks=700`
  (`AUTOSTOP`, `SUITE_TIMEOUT` override). Only the server of this checkout is killed on a timeout (`verify/kill-server.ps1`).
  Gradle runs once per `verify.sh` call: `./gradlew writeServerSubTestLaunch` builds the game and writes the server's java command
  (`build/moddev/serverSubTestLaunch.txt`), and every suite starts that command in its game directory (a Gradle start per suite cost about 35 s).
  The ticks left after the self tests unfreeze the world run at full speed (`-PautostopSprint`, switch `legacyconnector.autostopSprint`): the same
  ticks, less waiting. `VERIFY_GRADLE=1` runs Gradle per suite as before, `VERIFY_SPRINT=0` turns the sprint off; 1.2.5 suites always go through Gradle.
- **Metrics** are parsed from `logs/latest.log` by `tools/dev/verify/verify.py` (`python verify.py parse <log> <crash-dir>`; unit tests:
  `python -m unittest discover -s tools/dev/verify`): failed mods, block self test (placed, still there, with problems), entity self test, silent
  failure checks, 1.12.2 item placement, legacy content counts, crash reports, `VerifyError` count and whether the block self test was reached.
  When the server stops, the self test logs one `LEDGER SUMMARY:` line (`LedgerSummary`) with the diagnostics ledgers' totals as
  `name=keys/occurrences` (swallowed exceptions, stub hits, missed classes/names, events never posted, dropped packets, generation writes
  dropped, tile entities lost and entity spawns refused during generation, empty renders and models, shaders) and the number of probes the
  self tests wrote (`logs/legacyconnector-probe-selftest/<label>.txt`, the `/legacyconnector probe` text of each failing entity or block,
  at most 40). verify.py reads them as `ledger_<name>` and `selftest_probes`.
- **Baseline:** `tools/dev/verify/baseline.json`. A suite FAILS when a "bad" metric (failed mods, problems, failed or unspawned entities, silent
  failures, crash reports, VerifyErrors) is higher than the baseline, when a "good" metric (blocks still there, entities alive, placed items, content
  counts) is more than 2 percent lower (10 percent for entities alive, which varies between identical runs; a drop of one entity never counts,
  since the self test places them at random spots), when a ledger other than missed reflection and missed names rises by more than
  max(2, 5 percent) keys, or when the self test was not reached. A suite without a baseline entry is NEW. After an intended change run
  `tools/dev/verify.sh --update [suite]` and commit `baseline.json`. The table is also written to `build/devtools/verify-report.txt`; the exit code is
  non-zero when a suite failed.
- **Resumable runs:** every run has an id (`YYYYMMDD-HHMMSS`, printed first with the git revision). Each suite writes
  `build/devtools/verify-<suite>-result.json` the moment it finishes, so a run that dies midway (Git Bash fork errors, RAM pressure) loses
  nothing. `tools/dev/verify.sh --resume <run-id> [same suites]` skips suites that finished in that run at the same revision (SETUP, SKIP
  and timed-out suites run again) and prints the table of all named suites at the end. `python tools/dev/verify/verify.py report [baseline.json]
  --run <id> [--dir build/devtools] [--update]` rebuilds the table of a run, also a dead one, without running anything. The old form
  `verify.py report <baseline.json> <results.json>` still works. Test hooks: `VERIFY_FAKE=<dir>` reads `<dir>/<suite>.log` instead of starting
  a server, `VERIFY_FAKE_DIE_AFTER=<n>` exits abruptly after n suites.
- **Watchdog:** `verify.sh`, `run-subset.sh` and `run-corpus.sh` write `max-tick-time=-1` into the `server.properties` of the run directory:
  the dimension self test of big packs blocks the main thread for more than the 60 s watchdog, which killed the run. (A hand-made run directory
  needs the same line.)
- **Entity self test determinism:** the test pins the world to night with the daylight/weather cycles and mob griefing off (undead no longer burn
  in sunlight, whose timing made `entOk` vary between identical runs); the AI still runs, so an entity that dies from its own code counts as removed.
- **Entity self test in a void level:** the entities spawn in `legacyconnector:selftest_void` (made at runtime: overworld dimension type, void
  biome, no terrain, features or structures) on a stone floor walled with barriers, at x 1000. Mods' explosives and bosses read and clear
  blocks far around them (a Shadow World asteroid's impact, Alfheim's Flügel arena around 0,0,0); in the real world that made the server
  generate each chunk they touched, with the whole pack's decoration, one at a time on the main thread. The overworld is the fallback when
  the level cannot be made.

### Release pre-flight and startup smoke suites

`tools/dev/release-preflight.sh [--quick] [--no-gate] [--suites "a b"]` runs the gate, then the `smoke-*` suites, then every regression suite
whose jars are on this machine, and prints one PASS/FAIL table (also `build/devtools/release-preflight.txt`); the exit code is non-zero when the gate or a suite failed.
A suite with a missing jar is listed as MISSING-JARS (`verify.sh --list <suite>` shows which), not silently skipped. `--quick` is gate plus smoke suites only.
A stable release needs a passing pre-flight (0.5.7 went out without one and shipped two startup regressions).

The startup smoke suites (`tools/dev/verify/suites/smoke-*.txt`) are small, stable jar sets that must come up cleanly, so a launch the layer itself broke fails loudly:
`smoke-coremods1710` (coremods that touch global state while jars are translated: INpureCore, CodeChickenCore, CoFHCore, NEI, AE2 rv3),
`smoke-old` (1.6.4, 1.5.2, 1.4.7 and 1.2.5 together), `smoke-small1710`, `smoke-small1122`, `smoke-small1201`. Two metrics make them strict:
`launcher_fatal` (lines with `!![Fatal]` or `Exception caught from launcher`; never allowed, with or without a baseline entry) and `server_done` (the server logged
`Done (...)!`); together with `mods_failed` 0 and the baselined block/item/entity counts they catch a launch that stops or a mod that no longer loads.

On Windows (Git Bash) nothing else is needed: `JAR_ROOT` defaults to the main checkout (the parent of the shared `.git`, also from a worktree), the picker searches
`test-mods*`, `test-mods-audit/<version>`, `test-mods-1201-corpus`, `run-servertest/mods`, ...; `ATM9_MODS` falls back to the 1.20.1 corpus folder. Each server start takes one of
the three shared slots `/tmp/legacyconnector-server.lock[.2|.3]` (`VERIFY_SLOTS` overrides, `VERIFY_NOLOCK=1` skips it) and releases it when the suite ends; the server is stopped by
`kill-server.ps1` (only the java of this checkout). Set `VERIFY_PORT_BASE` per worker. Baseline numbers depend on which jar versions the picker takes: when a jar name matches several files,
the first in folder order is used (the NOTE column of `--list`); differences of a few percent in one suite can be a different jar, so compare against a run of the previous release (`git worktree add ../x v0.5.6`) with the same jars.

## Re-rating stale rows (`tools/compat/rerate.py`)

Rows of `docs/data/mods.json` rated "fails" long ago often predate fixes, and probe results never override client or corpus rows. `rerate.py`
re-tests them: `python tools/compat/rerate.py --mc 1.12.2 --status fails [--source client,corpus,probe,none] [--name frag] [--limit N]`.
It selects the rows, finds each mod's jar with `tools/dev/verify/picker.py` (the folders of `verify.sh`, the same version rules) and the
dependencies the row's notes name (`requires X`, the package of a `NoClassDefFoundError`; `--deps file.tsv` adds `mod name<TAB>fragment,fragment`),
and plans groups of at most `--group-size` (3) mods of one Minecraft version. Each group becomes a temporary suite run by `tools/dev/verify.sh`
(own port, `run-verify/zz-rerate-*`), after waiting until `--min-free-gb` (6) of RAM is free; the log goes to `from_client.py` with the label
`rerate <date>` (new "client" rows; the old rows stay and rank lower). `--plan` prints the groups and the rows it cannot test (no jar, a required
dependency missing) and starts nothing; `--dry-run` runs but rates into a scratch copy. The old -> new table is printed and written to
`build/devtools/rerate-<date>.txt`. Unit tests: `python -m unittest tools/compat/test_rerate.py`.

## Practices learned on 2026-11-16

- **Wiki links.** `python tools/dev/check_wiki_links.py` checks every relative link and anchor in `docs/wiki` and `README.md` and lists pages Home.md does not link; run it after adding a page.
- **A client that fails mod loading stays open.** NeoForge shows its error screen and the process never exits, so a script that only waits for the game to quit hangs. Poll
  `logs/latest.log` (and the process) for the failure or success line, then stop the game yourself. `tools/dev/client-once.sh` is not on master yet; until it is,
  the rule applies to every ad hoc client script (`verify/client.py` already kills the game after its steps).
- **Combined suites find defects single suites miss.** `atm9-1201-all` (every mod of the ATM 9 batches together) found defects that the single suites (`atm9-1201-1` to `-7`) did not (for example a capability lookup recursing to a stack overflow in the server tick, commit 5bf6309c1).
  Run a combined suite before judging a batch of 1.20.1 changes; it has no baseline entry yet.
- **Port clashes between parallel runs.** `verify.sh` derives `server-port`, `query.port` and `rcon.port` from `VERIFY_PORT_BASE` (default 25570, plus the suite index). Two verify runs
  at once (two worktrees) must use different bases, for example `VERIFY_PORT_BASE=25770`, or the second server fails to bind.
- **The entity count of `mixed` varies.** `entities_alive` of that suite has been seen between 462 and 531 against a baseline of 526 on identical code (random spawns, AI deaths).
  Re-run once before reading a drop as a regression; the other metrics of the suite (failed mods, problems, crash reports) do not vary.
- **A server that exits with -1 during mod loading** (no crash report, log ends mid-load) may have been killed by another run: `pkill`-style cleanups, a timeout of a parallel
  `verify.sh`, or `kill-server.ps1` of a second checkout. Check for a concurrent run before looking for a defect, and run one java at a time per machine as far as memory allows.

## Client scenarios

`tools/dev/verify-client.sh [scenario ...]` runs scripted checks in a real client (a game window opens for a few minutes per scenario; one client at a
time; no argument runs every scenario). Scenarios are `tools/dev/verify/scenarios/<name>.txt`:

```
mods: 1.7.10 Thaumcraft-1.7.10        one line per jar: <version-folder> <jar fragment>, looked up like the server suites (SEARCH in verify/client.py)
world: minecraft:flat                 optional (default flat)
cmd /give @s thaumcraft:itemthaumonomicon   any RemoteControl verb as is (cmd, wait n, slot n, look yaw pitch, use, useitem, holduse n, ...)
reload                                    saves, closes and opens the singleplayer world again (what quit and rejoin does to chunks, entities and block entities); the step waits until the player is back
expect LegacyScreen :: mc.screen == null ? "none" : mc.screen.getClass().getName()
shot tc4-book                         screenshot
logabsent StackOverflowError          fails when logs/latest.log contains the pattern
```

`expect <regex> :: <JavaScript>` evaluates the JavaScript in the game (`js` verb, bindings `mc`, `server`, `log`, Nashorn: numbers come back as `15.0`)
and passes when `re.search(regex, answer)` matches; it is retried for 15 s. A step whose answer starts with `error:`, `unknown command` or
`use: no block` fails too. A missing jar gives SKIP; the first failing step gives `FAIL step line N '<step>': <answer>` and a `failure.png`.

The runner (`tools/dev/verify/client.py`, unit tests `python -m unittest discover -s tools/dev/verify`) prepares `run-verify-client/<scenario>`
(gitignored: jars in `mods/<version>/`, the jars of the main checkout's `run-perfmods/` except Iris Veil Compat, which needs the Veil library; `NOPERF=1`
leaves them out; no translation cache, no world), starts `tools/dev/quick-shots.sh` with `SCENARIO=control`, polls until the player is in the world
(8 minutes), runs the steps through `control/in/*.cmd`, then quits the game and kills only the java process of this checkout and game directory
(`verify/kill-client.ps1`). Results: `build/devtools/verify-client/<scenario>/` (screenshots, `latest.log`, `gradle.log`, and `report.txt` one level up);
exit code non-zero when a scenario failed. Shipped: `tc4-book`, `tc4-bow`, `villager-professions`, `fluid-bucket`, `te147-gauge`. The player spawns in
the air at y=150: scenarios that need ground fill a stone floor at y=148 and `tp @s 0.5 150 0.5` first.

## Silent-failure checks

The server self test (`-Dlegacyconnector.entitySelfTest=true`, on in `runServerSubTest`) also runs `core/SilentFailureChecks` once at server start. They are read-only and target bugs that crash nothing and log nothing, which link and translation checks cannot see (Sinytra Connector's "attribute registration bypassed, SWIM_SPEED stayed 0, nobody can swim" class). Output: `SILENT FAILURE CHECKS: N passed, M failed`, then one `SILENT FAILURE CHECK FAILED: <check>: <offenders by registry name>` line at ERROR level per failing check (`tools/dev/run-subset.sh` prints them). Add `-Dlegacyconnector.selfTestFailFast=true` to halt the JVM with exit code 3 on any failure.

What is asserted:

- Attributes: the default attribute map of every legacy living-entity host type of both versions (and the player map) exists and has a positive base value for max health, movement speed, step height, gravity, safe fall distance, fall damage multiplier, scale, NeoForge `SWIM_SPEED` and `NAMETAG_DISTANCE`, plus follow range and attack damage for mobs (attack damage and block break speed for the player).
- Network: no `legacyconnector` payload is registered for the configuration phase (login-phase payloads are not possible through NeoForge's registrar; a handler in either early phase would break proxies and vanilla-compatible joins), the play-phase `LegacyPayload` is registered, encoding a `LegacyPayload` twice gives identical bytes (NeoForge's packet splitter may run an encoder more than once), encoding does not mutate the payload, and decode(encode(p)) equals p.
- Registries: every host entity type is registered under its host id; every non-vanilla block has a default state, every non-vanilla item is not air and has a non-empty default stack, block items place registered blocks, and every non-vanilla sound event resolves to its own location.

Not covered: music and sound playback (client only; a global hook that cancels or swallows sound events cannot be seen on a dedicated server), proxy login (Velocity modern forwarding needs a real proxy), client rendering (missing models, renderers, textures; see the screenshot tests).

## Vanilla oracle (1.7.10's own classes against the shim)

`tools/dev/scan_vanilla_overrides.py` finds vanilla queries the shim does not override at all. It cannot see a method that exists
but answers differently from 1.7.10 (stairs that lost the model's explosion resistance). The oracle covers that: it runs 1.7.10's
**real** block, item and tile entity classes on top of the shim, and compares their answers with the shim's vanilla objects.

- Build: `sh tools/dev/oracle/build_oracle.sh` (needs the devtools: `tools/fetch_devtools.sh`; set `DEVTOOLS=` to use another checkout's
  `build/devtools`). `BuildOracle.java` remaps the vanilla client jar to SRG names and copies every `Block*`/`Item*`/`TileEntity*` class
  below its base (and their inner classes) to `lcoracle/...`. It points a copy's own calls (`this`, `super`, its statics) at the copies,
  while references to other game classes keep their API names. It copies `Block.registerBlocks` and `Item.registerItems` into
  `lcoracle/Registry`, so the oracle objects get vanilla's constructor arguments and setters. Their registries are collected by
  `OracleRegistry`, which also answers `getItemFromBlock`/`getBlockFromItem` for oracle objects. It adds an empty `@Mod` (`lcoracle`)
  so that the loader translates the jar like any 1.7.10 mod. Before writing, it verifies every method the way the JVM will, using
  1.7.10's hierarchy with the copies under their originals:
  - a setter that returns `this` under its 1.7.10 type gets the copy's type;
  - a method that hands the copy to game code typed with the original class (a rail's shape update, a chest's neighbour check) throws
    instead.

  The build prints both lists. The jar holds Mojang's code: it stays in `build/devtools/oracle`, is never committed and never shipped.
- Run: put `vanilla-oracle-1710.jar` in `<run>/mods/1.7.10/`, then run
  `./gradlew runServerSubTest -PsubTestDir=<run> -PselfTestParts=oracle`. `OracleSelfTest` asks every block, item and tile entity the
  same questions on both sides, with the same arguments:
  - pure queries: per metadata the block keeps;
  - world queries: at a scratch position over stone, after `setBlockBoundsBasedOnState`, as 1.7.10's callers did;
  - item queries: per subtype 1.7.10 listed;
  - inventory queries for the container tiles.

  Each difference becomes `ORACLE MISMATCH <kind> <name> <query>: 1.7.10=<value> shim=<value>` (first 500 in the log). The summary line
  is `ORACLE SELF TEST: N blocks, M items, T tile entities, A answers compared; X mismatches (Y allowed)`, and the full list goes to
  `<run>/oracle-report.txt`. Without the jar the test logs that it was skipped.
- Intended differences (the modern game's shapes, stack sizes, drops from loot tables) are regular expressions in
  `src/main/resources/legacyconnector/oracle-allow.txt`, each with its reason.
- The run also writes `<run>/oracle-vanilla-1710.tsv`, which is what 1.7.10's vanilla objects held:
  - per block: hardness, resistance, light, opacity, slipperiness, sound, material, tab, neighbour brightness, random ticks, and per
    metadata the map colour, dropped item and damage, plus the usual quantity, and whether it is an opaque cube and a normal block, its
    render type and render pass;
  - per item: tab, 3D, enchantability, and rarity per metadata.

  The shim's vanilla shells load it from `src/main/resources/legacyconnector/v1_7_10/vanilla-objects.tsv` (`VanillaObjects1710`).
  After changing what the table records, copy the file there and run again.
- Limits:
  - The oracle uses the vanilla jar without Forge's patches. Where Forge changed a vanilla class (stairs and top slabs solid on their
    full sides, logs `isWood`), the oracle side shows the shim base class's default; the allowlist names those.
  - It also uses the shim's `Material`/`MapColor` objects, so a mismatch can expose a shim constant (`Material.web` blocking movement
    was one).
  - Copies handed to game code under the original type (see the build) are not compared.
- State (2026-12-08): 71,288 answers compared, 753 allowed. The 37 left are item unlocalized names: records (`item.record`), skull per
  metadata, sandstone normal/carved, the tallgrass shrub, brewing stand, flower pot, cooked fish. They are open because the shim's
  display names depend on the modern names. Fixed through the oracle: the table above; `Material.web`; obsidian's map colour; carpet;
  carrot and potato drops (`BlockCarrot`, `BlockPotato`); dirt and stone brick drop damage; air, spawner and snow-layer answers;
  dropper and brewing stand names; weighted pressure plates; the ender chest and daylight detector
  tile views; armour render indices; beacon payments; and the lit redstone torch, which compared the bare legacy name with the
  namespaced one and gave no power.

### 1.12.2 oracle

The same test for the 1.12.2 shim: 1.12.2's real `Block*`/`Item*`/`TileEntity*` classes against the shim's vanilla objects.

- Inputs (never committed): `build/devtools/mojang/client-1.12.2.jar` and `build/devtools/mcp/srg1122.zip` (mcp_config-1.12.2,
  `config/joined.tsrg`).
- Build: `sh tools/dev/oracle/build_oracle_1122.sh` writes `build/devtools/oracle/vanilla-oracle-1122.jar`. `BuildOracle1122.java` works like
  the 1.7.10 builder, with these differences:
  - It reads TSRG and copies to `lcoracle1122/...`. Its `@Mod` is `net.minecraftforge.fml.common.Mod` (`lcoracle1122`,
    `acceptedMinecraftVersions="[1.12.2]"`), so the loader translates the jar as a 1.12.2 mod.
  - Inner classes are copied with their enums. 1.12.2's state properties need the real `BlockStone.EnumType`, because a `PropertyEnum` takes
    only `IStringSerializable` values. Every copy and the registration point at the copied inner classes. A copy's own statics move with
    it, its state properties among them, and so do the block registration's reads of them (`BlockPlanks.VARIANT`). The private
    constants of `Block`/`Item` that the registration reads (`Block.AIR_ID`) are made again in the Registry from their initializers.
  - `lcoracle1122/Registry` copies `Block.registerBlocks` and `Item.registerItems`, plus every static helper of the same class that is
    private or touches the registries (`registerBlock`, `registerItem`, `registerItemBlock`). It also copies the anonymous classes the item
    registration constructs (the `ItemMultiTexture` mappers).
  - `Block.REGISTRY`, `Block.BLOCK_STATE_IDS`, `Item.REGISTRY` and `Item.BLOCK_TO_ITEM` become fields of the Registry. The registries'
    calls (`register`, `putObject`, `getObject`, `getNameForObject`, `getIDForObject`, `getObjectById`, `containsKey`, `getKeys`,
    `iterator`, `validateKey`, `getRandomObject`) go to `OracleRegistry1122`. Because of this, no oracle block or state ever reaches the
    game's registries or state ids.
  - Synthetic accessors (`access$000`) read the copy's own members.
  - A cast to a class of the copy's own chain (`(BlockSlab) state.getBlock()`) casts to the copy, and an `instanceof` of such a class
    accepts the copy or the game's class.
- Run: put the jar in `<run>/mods/1.12.2/`, then run
  `./gradlew runServerSubTest -PsubTestDir=<run> -PselfTestParts=oracle`. `OracleSelfTest1122` (registered in `Platform1122.afterPostInit`)
  compares the following:
  - Per block, without a world: the metadata it keeps (`getMetaFromState(getStateFromMeta(m)) == m`). Per kept metadata it then compares
    each side's state by property names and values, the metadata round trip, the opaque/full/normal cube family, render type, light,
    opacity, material, map colour, push reaction, power, the comparator flag, `hasTileEntity` and drops (`getItemDropped`, `damageDropped`,
    `quantityDropped`).
  - Per block, in the world: the shim's state is placed over stone at a scratch position. The oracle sees its own state there (an
    `IBlockAccess` view over the real world), so 1.12.2's code reads its own properties. Compared: the actual state, bounding and collision
    boxes, replaceability, hardness, comparator output, and per face the block face shape, `isSideSolid` and weak and strong power.
  - Per item: stack size, damage, subtypes (search tab), enchantability, names, tab, container item, main-hand attribute modifiers, and per
    subtype the use action and duration, rarity, glint and enchantability. Dig speed and harvestability are compared against sample blocks.
  - Per tile entity: the inventory and sided-inventory queries, like the 1.7.10 test.

  The output takes the 1.7.10 forms with a 1.12.2 suffix:
  - `ORACLE MISMATCH <kind> <name> <query>: 1.12.2=<value> shim=<value>` lines;
  - the summary line `ORACLE SELF TEST 1.12.2: N blocks, M items, T tile entities, A answers compared; X mismatches (Y allowed)`;
  - the files `<run>/oracle-report-1122.txt` and `<run>/oracle-vanilla-1122.tsv`. The second holds what 1.12.2's objects answered per
    block and metadata, and per item and subtype (rows `B|I <name> <meta|*> key=value...`; the `*` row holds the wide values and metadata
    0's, a metadata row only what differs; plain values: constant names, map colour indexes, tab labels, 1/0).

  The first stack trace per query and exception (either side) goes to `<run>/oracle-throws-1122.txt`; it tells an oracle defect from a
  shim one. The allowlist is `src/main/resources/legacyconnector/oracle-allow-1122.txt`. Without the jar the test logs that it was skipped.
- The vanilla table. `src/main/resources/legacyconnector/vanilla-1122.tsv` is a copy of `<run>/oracle-vanilla-1122.tsv`.
  `bridge/VanillaTable1122` reads it, and the shim's vanilla blocks and items answer from it before their defaults; the table holds
  plain values only, no Minecraft code. `Vanilla1122` and `VanillaBlocks1122` give each vanilla object its row by its 1.12 name
  (`Block.mcc$vanilla`, `Item.mcc$vanilla`). The row also sets the fields 1.12.2's constructors set (hardness, resistance, light,
  sound, name, stack size...). Mod blocks and items have no row.
  - Per state from the table: material, map colour, the cube family, light, opacity, push reaction, power flag, face shapes, drops
    (only answers that are the same for every random seed) and passability.
  - Boxes: the table holds a state's outline and collision box (`bb`, `cbb`) only when 1.12.2 computed it without reading the world (the
    oracle watches the world view it hands over). Boxes that read the world (doors, fences, walls, panes) and redstone power come from
    `VanillaGeometry1122`, which asks the modern state the block and metadata flatten to (the world's own state at the position when it
    is that state). `isSideSolid` stays the modern sturdy face.
  - Items: translation keys, subtypes, tab, stack size, damage, rarity, glint, enchantability, use action and duration, and the
    container item. A block item's key is its block's key with the item's per-metadata suffix, as 1.12.2's `ItemBlock` asked its block.
  - Blocks that had a tile entity in 1.12.2 but have no block entity now (note block, flower pot): the table names the 1.12.2 class
    (`te`), and `World.getTileEntity` hands out a view of that class (`TileViews1122.blockView`).
  - Refresh after an oracle or shim change: rebuild the oracle jar, run the oracle, copy `<run>/oracle-vanilla-1122.tsv` over the
    resource, and run the oracle again; the second run measures the shim with the new table.
- Limits: the same as the 1.7.10 oracle (no Forge patches; oracle classes inherit the shim's `Block`/`Item` for what vanilla did not override;
  methods that hand the copy to game code throw). In addition, oracle code that casts its world argument to `World` sees the view, which
  is no `World`.
- State (2026-12-11, with the vanilla table): 254 blocks, 411 items, 18 tile entities, 128872 answers compared; 1902 mismatches, 1664
  allowed (block 1832, item 65, tile 5; before the table: 8561). Of the rest, 1252 are `isSideSolid` (the modern sturdy face, by design)
  and 137 are states the test world cannot place. The smaller groups: map colours of shulker boxes and of mushroom-block metadata the
  modern stem folds, boxes that read the world, leaves (opaque and solid on the oracle server, which renders fast graphics),
  and oracle copies that compare `this` with `Blocks.X` (ore drops, the axe on vines).

## Modern vanilla oracle (1.16.5 to 1.21.1)

What vanilla Minecraft itself answers, for every version from 1.16.5 to 1.21.1, so stand-ins of removed classes (enchantment classes, `Material`,
damage sources, creative tabs) are written from the version they replace instead of from memory, and so the differences between versions can be
looked up.

- Build: `sh tools/dev/oracle/build_modern_oracle.sh [version ...]` (default 1.16.5 1.18.2 1.19.2 1.20.1 1.21.1).
  - `fetch_modern.py` downloads Mojang's dedicated server jar and official server mappings of each version, checked against the SHA-1 of
    Mojang's version manifest, into `build/devtools/mojang/<version>/`. From 1.18 the jar is a bundler: its inner jar and libraries are unpacked.
  - `RemapMojang.java` remaps the jar to Mojang's names (members looked up along the class hierarchy).
  - `ModernOracle.java` boots it headless (`Bootstrap.bootStrap()`, no world) and writes `build/devtools/oracle/modern-<version>.tsv`, about
    10 s and 100,000 to 160,000 answers per version. It uses reflection only, so one source serves every version.
  - The jars and the answers are Mojang's game and data: they stay in `build/devtools`, are never committed and never shipped.
- What is asked:
  - Every public no-argument getter of the registry objects (blocks, block states, items, item stacks, enchantments, mob effects, entity
    types, attributes, potions, sound events, and the rest of the built-in registries) that returns a value. Getters that take only a level
    and a position get an empty level and the origin.
  - Their fields of value types, and one level into value objects (block properties, food, entity dimensions).
  - Enchantments: costs per level, compatibility, and the items each one can enchant.
  - The static tables of the classes 1.21.1 dropped or changed: `Material`, `MaterialColor`/`MapColor`, `SoundType`, `DamageSource`, `Foods`,
    `Tiers`, `ArmorMaterials`, `CreativeModeTab`/`CreativeModeTabs`, `EnchantmentCategory`, `MobType`.
  - The data files that replaced code (damage types, enchantments, trims, chat types, banner patterns), and the file count per data folder.
  - A registry object prints as its id and a named constant as `Material:STONE`, so a 1.19.2 block's material reads as one.
- Read it with `python -I tools/dev/oracle/compare_modern.py`:
  - `get <kind> <id> [query-regex]` shows one object across the versions (`get enchantment minecraft:looting Cost`,
    `get block minecraft:oak_planks material|destroyTime`, `get static:DamageSource IN_FIRE`).
  - `report <out.md>` lists, per neighbouring pair of versions, the objects added and removed, the getters and fields that appeared or went
    away, and the answers that changed.
  - `stand-ins <version> <file.tsv>` checks expected answers (same four columns) against one version.
- First result (2026-12-13): the 22 enchantment stand-ins added for 1.20.1 match vanilla 1.20.1. Three older ones did not and were fixed:
  knockback's minimum cost (20 per level, not 25), piercing's maximum cost (always 50) and loyalty's minimum cost (5 + 7 per level).
- Query names are Mojang's names of each version, so a renamed getter shows as one query gone and one new. The oracle is vanilla without
  Forge's patches, like the 1.7.10 and 1.12.2 oracles.

## Rendering oracle (GL emulation against a CPU reference)

The legacy GL calls go through an emulation (`RenderContext`, the shim's `GL11`..`GL30`, 1.12.2's `GlStateManager`, the Tessellators,
`Framebuffer`) that batches geometry into modern render types. The rendering oracle finds where that draws something different from what
real fixed-function OpenGL drew for the same calls. Code: `org.kylepitcock.legacyconnector.client.renderoracle`.

- **Recorder** (`RenderTrace`): every legacy GL entry point starts with a one-line hook `if (RenderTrace.on) RenderTrace.op(...)` (GL11 and
  `GL11Guard`, GL13, GL14, GL30, both `OpenGlHelper`s, `GlStateManager`, both Tessellators, 1.12's `WorldVertexBufferUploader` and
  `VertexBuffer.drawArrays`, both `TextureManager.bindTexture`s and both `Framebuffer`s; `tools/gen_gl_guard.py` emits the hooks of the
  generated files). Off, a hook is one static field read. On, only calls made from outside the emulation are kept (GlStateManager calling
  GL11 is the emulation's business), so a call the emulation drops still shows. `RenderContext.flushBatch` records an event (not drawn).
- **Reference** (`RefGl`, `RefDriver`): a CPU OpenGL 1.x pipeline (matrix stacks, immediate mode and client arrays, every filled primitive,
  clipping, perspective-correct texturing nearest/linear repeat/clamp, texgen object/eye linear with q, texture matrix, flat/smooth
  shading, culling, scissor, viewport, fog linear/exp/exp2, alpha test, blending with separate factors, equations and the constant colour,
  colour/depth masks, depth test stored as a 24 bit depth buffer stores it, clears, display lists, push/pop attrib). The legacy helpers are modelled after the original code (1.7.10
  Tessellator, 1.12.2 GlStateManager without its cache, both Framebuffers: creation leaves depth testing on and the window bound, a clear
  returns to the window, `framebufferRender` leaves its orthographic matrices). Lighting, stencil, logic ops, sphere maps, programs and
  other texture environments are not modelled: a scenario that needs them is reported SKIP.
- **Scenarios** (`OracleScenarios`): short legacy drawing sequences through the 1.7.10 path (`v7.*`) and the 1.12.2 path (`v12.*`), in a
  world frame and some also in a GUI frame (`@gui`) or a sky renderer's frame (`@sky`), each setting all the state it relies on. They
  include the regressions the oracle was built for: `texgen_screen*` (texgen through GlStateManager), `fb_alpha_carve*` (separate alpha
  blend factors), `fb_switch_batch`, `clear_after_batch`, `mask_clear_after_batch` (an alpha-only clear after batched geometry: the
  Betweenlands' sky rift), `texgen_projected_cube` (eye-linear texgen through a projective texture matrix, divided per fragment),
  `fog_linear_textured` (legacy fog parameters on textured geometry, also in a sky frame) and `program_units` (a GLSL program reading
  three texture units; the reference models it with the scenario's `RefGl.ProgramModel`, any other program is skipped).
- **Edge-case matrix** (`OracleMatrix`, `v7.m.*` and `v12.m.*`): each case is written once against a small `Leg` interface and runs through
  both legacy paths: every source blend factor against every destination factor, separate alpha factors into a framebuffer, every blend
  equation, every depth and alpha function with masks and references, the three fog modes and degenerate fog parameters, texgen modes and
  coordinates, every wrap mode pair under each filter (magnified and minified), every primitive mode with flat shading, culling and line
  widths, all sixteen colour masks (draws and clears), scissor and viewport boxes off screen or empty, colours and depths out of range,
  rotated, mirrored and sheared matrices, texture matrices, framebuffer variants, state changed between draws of one batch; 1.7.10 only:
  `glPushAttrib` per bit and display lists per kind of recorded state.
- **1.20.1 scenarios** (`v20.*`, frame `MODERN`): no trace; each scenario draws once with the native 1.21.1 API (the reference) and once
  through the 1.20.1 vertex adapters (`CompatBufferBuilder`, `VertexCompat`, `SharedBufferCompat`), and the two read-backs are compared. An
  exception in the adapters fails the scenario. `v20.m.*` covers every vertex format, primitive mode and writing style (chained, on the
  builder, raw element writes, bulk data, the one-call vertex), every colour overload, absent elements and the default colour.
- **Known differences** (failing scenarios that are not defects): wide lines land a pixel or two apart (the host draws lines as screen-space
  quads; `*.lines`, `*.prim_line*`); the host's shaders discard fragments with alpha 0 even with blending off (`*.color_range`);
  `glBlendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA)` writes vanilla's translucent alpha into a framebuffer (`*.blend_alpha_src_src_alpha`);
  minification without mipmaps differs by a few levels (`*.wrap_min_*`); a one pixel seam on a shared triangle edge (`v12.buffer_modes`).
- **Run**: `SCENARIO=renderoracle NOPERF=1 EXTRA="-PshotDir=run-shots-renderoracle" tools/dev/quick-shots.sh` (title screen, scenarios,
  quit; `-PrenderOracle=<name fragments>` in `EXTRA` runs a subset). The log line is `RENDER ORACLE: N scenarios, M passed, K failed`;
  `<game dir>/render-oracle/report.txt` lists each scenario, and each failing one has `main-` / `fbN-` `reference.png`, `emulated.png` and
  `diff.png` (magenta = differs). Pixels count as equal within 6/255 per channel or when a neighbour matches (edges); the main target is
  compared in RGB, framebuffers in RGBA; a scenario fails above max(16 pixels, 0.2 %). In a control session the same runs with
  `tools/dev/js.sh "Java.type('org.kylepitcock.legacyconnector.client.renderoracle.RenderOracle').run('')"`.
- **Live trace of a real frame**: in a control session, `tools/dev/js.sh "Java.type('org.kylepitcock.legacyconnector.client.renderoracle.RenderOracle').traceFrames(1)"`
  writes the legacy calls of the next frame to `<game dir>/render-oracle/trace-<time>.txt`, each with the bound draw framebuffer, colour mask,
  viewport and emulated quad count at that moment, and every batch flush with its callers.
- Not covered yet: real vanilla renderers through the oracle jars (the 1.7.10 client jar is not in `build/devtools`; `tools/fetch_devtools.sh`).

## Link probe (automated compatibility results)

Like the Sinytra Connector checker, `tools/compat/probe.py` translates mod jars offline, without starting the game, and records whether every
reference links:

```
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
python3 tools/compat/probe.py test-mods2 --mc 1.7.10 --version 0.3.18      # --dry-run to preview, --json out.json keeps the raw records
python3 tools/compat/probe.py --from-json out.json --mc 1.7.10             # convert an earlier run
```

- `--mc 1.20.1` (Forge 1.20.1 jars) runs `./gradlew gap1201` instead (no shim to link against: the jar is renamed like the layer does and every reference is resolved against Minecraft 1.21.1 + NeoForge + the other jars) and records the same kinds; corpus: `tools/compat/corpus1201.py test-mods-1201`, ranking: `tools/compat/gap1201_rank.py`, results in [Legacy-1.20.1-Corpus](Legacy-1.20.1-Corpus.md).
- It runs `./gradlew checkLegacyMod -PlegacyJar=... -PcheckJson=<file>` on all jars as ONE mod set (mods that extend each other link), then
  merges the per-jar records into `docs/data/mods.json` with source `probe`.
- `links` (every reference resolves; missing legacy API is synthesized) becomes status `loads`, `unresolved` becomes `fails` with the first
  unresolved references in the note. Library jars without a mod are not listed.
- **Three more kinds, in no percentage or two of them** (since 0.5.2; the site shows `native` and `engine` as non-rating statuses, left out of every
  percentage, every card's mod count and the pie chart's total, but still searchable and filterable):
  - `engine` ("Engine mod: not needed"): a renderer, performance, bug-fix, ID-extender, mixin-loader or profiler mod the layer never hosts, on ANY version. The list is
    `loader/src/main/resources/legacyconnector/engine-mods.tsv` (id, Minecraft versions, display names, modern replacement, reason): `LibraryBridges` skips those jars by it
    and `tools/compat/engine_mods.py` feeds the site, so the two cannot drift. Client conveniences (Inventory Tweaks, JourneyMap...) are never in it. To add one, add a row
    (check it is engine-only), then `python tools/compat/migrate_engine_status.py` applies it to the existing `docs/data` files. An `engine` entry outranks a probe or startup-test
    result; a maintainer, client or community rating of works/partial (the mod really runs when hosted) outranks it.
  - `native` ("Use the native 1.21.1 version", 1.20.1 only for now: `native_lookup.NATIVE_MC`): a NeoForge 1.21.1 build exists on Modrinth (lookup by file hash, then by project slug = mod
    id; `loaders=neoforge`, `game_versions=1.21.1`). Answers are cached in `tools/compat/native-modrinth.tsv` (sha1 or `id:<modid>` to project, slug, yes/no), so a probe
    runs offline with `--no-native` and does not hammer the API (one request at a time, own User-Agent); `--refresh-native` asks again. A mod that has a better-sourced rating keeps
    it and only gets the `nativeUrl` hint (shown on its page).
  - `soft` (1.20.1, shown as status `loads` with a note): every unresolved reference sits where nothing runs. `tools/compat/soft_links.py` reads the class files of the translated jar
    (`-Pgap.translated.dir`, the names the report uses), walks class references from the entry points (`@Mod` classes, event subscriber classes, service providers and mixin
    classes, which always count as reachable) and calls a symbol hard when a reachable class that is not an integration class holds it; another mod's API is soft only when `mods.toml`
    declares that mod as not mandatory. A Minecraft/Forge member no class holds is hard (cannot be shown to sit in dead code). `probe.py --detail <file>` also writes `<file>.soft.tsv`: per
    unresolved reference its holder class and verdict. The layer's `SoftLink1201` stand-ins only throw when executed, which is why such a jar can start.
  The soft verdict was checked on a server with 10 jars (8 loaded; the two failures were not unresolved-reference failures, see [Legacy-1.20.1-Failure-Classes](Legacy-1.20.1-Failure-Classes.md)).
  `python tools/compat/test_rating.py` tests the rules, `python tools/compat/card_numbers.py` prints the numbers of the site's version cards from `mods.json`.
- A probe proves only that a jar translates and links, never that it works in game. The site ranks it below player reports, maintainer, client
  and startup-test results, and the script never overwrites those. Re-running refreshes earlier probe entries.
- **Player reports and which entry decides a row** (site data, 2026-12-11). `tools/compat/build_reports.py` (workflow `compat-data.yml`) turns the issues labelled `compatibility`
  into `docs/data/reports.json`. The status is the issue's LABEL: `status: works|partial|loads|fails|crashes`; without one, an issue closed as completed counts as works ("closed as fixed"),
  else the status chosen in the form; closed as duplicate or not planned is left out. The label `awaiting retest` (a fix is released, the reporter has not confirmed) becomes
  `awaiting_retest` and a badge on the row. Name, version and Minecraft version come from the form, else from the `[Compat] <Name> <Version> (<MC>)` title;
  `tools/compat/report_names.py` resolves the name to the one listed for that version (rules in its docstring; special cases in `tools/compat/report-aliases.tsv`), the reporter's text is kept as
  `reported_as`, so several issues about one mod are entries of one row. `tools/compat/propose_issue_labels.py` proposes labels for existing issues (read-only, writes `build/devtools/issue-status-labels.tsv`).
  Rule of `merge()` in `docs/assets/site.js`: best tier first (player report, maintainer, in-game, startup test, offline check), except that a maintainer or in-game entry NEWER than the newest report
  decides instead; inside the winning tier the newest entry decides (same date: the better status). The row shows that entry's date, Legacy Connector version and kind of check.
  `tools/compat/compact_mods.py` (called by `probe.py`, `from_corpus.py`, `from_client.py`) keeps one `mods.json` entry per (mod, Minecraft version, source, mod version), the newest, and one spelling per mod.
  Tests: `python3 -I tools/compat/test_report_names.py`, `node tools/compat/test_site_merge.js`, `python3 -I tools/compat/test_site_data.py`.
- Every run is also appended to `docs/data/probe.json` (counts per result plus the per-mod list of the last 10 runs per version), which the
  pie chart page `docs/probe.html` ("Automated results" on the compatibility site) shows with a run selector and a history table.
  Site routes (hash, `docs/assets/site.js`): `#/` search across all versions (filters in the query: `#/?q=thaum&mc=1.7.10&s=works`), `#/mod/<mc>/<name>` one mod with every result and a prefilled report link, `#/automated[/<mc>]`, `#/resources[/<mc>]`, `#/about`; the old `#/mods[/<mc>]` and `#<mc>` links redirect to the search.
  Runs carry a `source` (the jar population: `modrinth` in CI, `mcarchive`, none = the maintainer's local corpus). The page shows one source per
  Minecraft version with a source switch (default: the source whose latest run has the most mods), and `probe.py` compares a run (`vs`,
  `--fail-on-regression`) only with the previous run of the same version and source. Scheduled and manual CI runs record a nightly-style version
  (`<latest release>-nightly.<run>.<sha>`); the workflow skips `b1.7.3` when Modrinth yields fewer than 20 jars. `python tools/compat/probe.py --self-test` checks the run matching.
- **1.2.5** (`--mc 1.2.5`, alpha) passes `-Pmappings125` to `checkLegacyMod`; the jars are hosted through the 1.4.7 chain, so the records come back labelled 1.4.7 and `probe.py`
  relabels them. Its history runs carry `stubCounts` (per mod: synthesized empty members it uses), `stubMembers` and `stubDistinct`, which the site shows in the Detail column and in a note on the 1.2.5 tab:
  "Ready to test" there includes calls of empty placeholders, so it is weak evidence. `python -I tools/compat/test_site_data.py` checks that every version in the data files is known to `site.js`, the issue template and the probe workflow.
- **Corpus results.** `tools/compat/from_corpus.py <report> <latest.log> <mc> [date] --dry-run` prints what a run would change; without `--force` it refuses to write when entries of other mod versions would be
  refreshed (a run of another mod set once overwrote about 150 entries).
- **Jar sources.** `tools/compat/fetch_probe_mods.py <mc> <dir> [--limit N]` downloads the most downloaded Forge mods of a version from Modrinth's
  public API (SHA-1 checked). The jars are only for the probe: keep them in a gitignored or temporary folder, never commit or redistribute them.
- **CI.** `.github/workflows/probe.yml` runs fetch + probe for every supported version (1.2.5 in a separate, non-failing step: MCArchive jars, mapping download at build time) on every published release, weekly and on demand
  (`workflow_dispatch`, input `limit`), then commits `docs/data/mods.json` and `docs/data/probe.json`. The jars exist only on the runner.
  Local runs against your own corpus (`test-mods2`) work the same way, only the committed results matter.

## Migrating item IDs in scripts and quest books

When a pack replaces a 1.12.2 mod with a native mod, a stack such as `old:material` with metadata 0 can refer to a different item from metadata 1. Build a shared map from the original stack variants and the installed native item registry. The provider policy can include several successors for a single original mod. Every comparison uses one locale, English (`en_us`) by default.

```sh
python tools/compat/localized_item_ids.py --legacy legacy.tsv --modern modern.tsv \
    --providers providers.tsv --output item-map.tsv
```

| TSV | Required column headings | Evidence |
| --- | --- | --- |
| Legacy | `legacy_id`, `metadata`, `translation_key`, `display_name`, `locale`, `source`, `provider` | Record the registry stack, including metadata 0, and its localized name. Add a `stack_kind` column with `variant`, `plain`, `damageable`, `nbt` or `unknown`. Positive metadata requires evidence that it denotes a variant. |
| Modern | `native_id`, `translation_key`, `display_name`, `locale`, `source`, `provider` | Record item registry IDs and their localized default names. Asset or language keys alone cannot establish item registration. |
| Providers | `legacy_provider`, `modern_provider` | Use the provider identifiers from the two evidence tables. Each row authorizes one pair. |
| Optional reviewed overrides (`--overrides`) | `legacy_id`, `metadata`, `modern_id`, `reason` | The target must exist in a listed provider. Record the source of the manual decision. An empty target explicitly holds an unsafe match for review. |

The output keeps one row per input stack, including candidates and source evidence for review. Only rows marked `resolved` contain a modern ID. Duplicate translated names on either side require review. Dynamic names, formatting placeholders, wildcard ingredients and durability or NBT conversion need separate treatment. Name resolution does not prove equivalent behavior or convert a stack's components.

Python consumers can load the table with `localized_item_ids.read_resolved(path)` and call `resolve_stack(mapping, legacy_id, metadata, has_nbt=...)`. Pass zero when the source format defines omitted damage as zero. Pass `None` for unknown metadata. A missing result preserves the original reference for review. Run `python tools/compat/test_localized_item_ids.py` to check these rules.


For a successor that delegates one material to a different mod or vanilla, the provider policy also accepts optional `legacy_id` and `metadata` columns. A row with both columns filled grants provider scope to that single concrete stack.

Pack tools can provide a separate, reviewed stack selector TSV with columns `legacy_id`, `metadata`, `legacy_tag`, `modern_id`, `components`, and `reason`. Store the complete source tag as Better Questing's typed JSON, including suffixes such as `:3` and `:8`. The components column holds a JSON object in the native item stack codec format. Confirm dynamic registry values against the target pack. Load the table with `read_stack_selectors(path)` and use `resolve_tagged_stack(selectors, legacy_id, metadata, typed_tag)`. A match returns the target ID and its components. A known empty source tag is `{}`. Additional keys, different NBT types and missing metadata require another explicit match.

## Mixins next to performance mods

Every mixin of the layer was checked against the mixin targets of Sodium, Iris, FerriteCore, ModernFix, C2ME and the other perf mods of `run-perfmods/`; the table, the rules for new mixins and the open points are in [Mixin-Audit](Mixin-Audit.md).

**Rule for new mixins (learned 2026-11-16):** a mixin into a vanilla class must not name a type or member that a performance mod retypes or replaces: a handler
parameter or `@Shadow` typed `Reference2ObjectArrayMap` crashed every pack with FerriteCore at boot (JVM verification), because FerriteCore changes the field's type.
Prefer injectors that need no such type (inject at `RETURN`/`NEW`, public accessors, MixinExtras `WrapOperation`) and check the table in the audit. The suite
`atm9-1201-stable` carries FerriteCore as a guard, so a regression of this kind fails `tools/dev/verify.sh` without a manual pack test.

## State across world loads

A single-player session keeps its JVM when the player quits to the title and opens another world, so every static field of the layer and of the
shim lives on into the next world. A static that holds, or was derived from, something of one world is wrong in the next. Issue 113 was one case:
vanilla's component `EncoderCache` kept the failed encode of a holder of the first world's enchantment registry and served it for the equal, valid
holder of the second. Server stops and client logouts are therefore the lifecycle points to reset at.

**Rule.** A static (or a field of a singleton) must be (a) world-independent: registrations mods made while loading, built-in registry entries (items,
blocks, mob effects, potions), names, resource keys, log throttles, scratch `ThreadLocal`s of one call; or (b) keyed weakly or per level/server and
removed when that level unloads or that server stops (`LevelReleases.onLevelUnload`/`onServerStopped`, or a `LevelEvent.Unload` listener); or
(c) reset by one `WorldStateReset` action. Holders of datapack registries (enchantments, biomes, dimension types, damage types, structures, features,
trim materials, banner patterns, jukebox songs, painting variants), `RegistryAccess`/`HolderLookup` objects, ids derived from a running server's
levels and anything caching a result computed from them are world-dependent. Do not scatter `ServerStoppedEvent` listeners:

- `core/WorldStateReset`: `onServerStopped(Runnable)`, `onClientLogout(Runnable)`, `onWorldLeft(Runnable)` (both); register from the owner's static
  initializer; actions run on the thread that fires the event, one failing action does not stop the others.
- A `ThreadLocal` that holds world state (the render thread's copy cannot be cleared from the server thread) carries a generation counter bumped by
  the reset and ignores older entries (`MigrateContext`).
- Reset on stop/logout, not on server start: the data pack reload of an integrated server runs before `ServerAboutToStartEvent`, so state remembered
  there belongs to the new world and a start-time clear would erase it.

**Scanner.** `python tools/dev/static_state_audit.py [--summary]` reads the sources (no build needed, 6 s) and writes
`tools/dev/agent-tasks/static-state-audit.tsv` (class, field, type, category, lifecycle, cleared-where) for every static whose type or name suggests
per-world state (level, server, registry/holder, block entity, entity, player, storage, scoreboard, recipe, scheduler, item stack, dimension map,
cache). `lifecycle` is `weak` (weak keys/values), `cleared` (some code clears or reassigns it: check it is a lifecycle point), `none` (never cleared) or
`reviewed-<verdict>` from `tools/dev/agent-tasks/static-state-reviewed.tsv` (hand verdicts: ok, keyed, fixed, left, with the reason). After adding a
static of these kinds, rerun it: a new `none` row is a decision to take (make it world-independent, key it, or add a reset) and a line in the reviewed file.
Limits: it sees `static` fields only (not the instance fields of singletons held in a static), matches clears by name, and cannot tell a clear at
the right moment from one in a method nobody calls on a stop.

Audit of 2026-11-24 (267 candidates): 145 world-independent, 23 keyed per level/server with an unload or stop hook, 42 weak, 37 cleared in the owner (reviewed
by hand), 10 fixed, 8 left. Fixed: the remembered registry access of `MigrateContext` (a fallback and the render thread's local both outlived the
world), the dimension ids of the 1.12.2 `DimensionManager` (numbered in order of first sight, so a second world got other ids than after a restart),
`EntityTracker.REMOVED` (returned the first world's entities by id), `VanillaVillageBuildings`/`VanillaOreGate`/`VanillaOreGate1122` caches (answers
from the first world's data packs, an empty answer before any server cached for good), `ArrivalUnstick` and the 1.6.4 `ModLoader` command bookkeeping.
Left: client statics that keep the old `ClientLevel` or player until the next client tick (Beta presentation classes; memory only, they compare by identity
and reset on a change).
Client check after a change here: scenario `reload-twice` (create a world, quit to title, open another, act with enchanted and modded items), plus a
`jmap -histo:live` that shows no old `ServerLevel`/`ClientLevel`.

## Keeping the core mod-agnostic

Fixes are generic first (see `CLAUDE.md`). `tools/dev/check_mod_specific.py` enforces it: it scans the Java sources (comments ignored) for the
names in `tools/dev/mod-names.txt` and fails when one appears outside the designated places, which are any `compat/` package and the shim of
another mod's API (`legacyconnector/v*/codechicken`, `cofh`, `baubles`, `thaumcraft`, ...). Mentions that existed when the check was added are frozen
in `tools/dev/mod-specific-baseline.txt` per file and can only go down: `python3 tools/dev/check_mod_specific.py --update` lowers the numbers after you
remove some. A new mod-specific fix goes under a `compat/` package, labelled and keyed by mod id, so it stays easy to remove. If outside contributors
start sending per-mod fixes, the next step is a plugin interface plus a separate optional jar for them (how Sinytra Connector does it with ConnectorExtras).

**Unbounded world scans.** `tools/dev/ScanUnboundedScans.java` lists loops in legacy mod jars that step a coordinate by one, read the
world there (1.7.10 and 1.12.2 block getters) and end only on what the world answers, with no counter bound: they relied on 1.7.10's
bedrock floor and air above the top. Run it on the pack's jar folders (ASM, asm-tree and asm-analysis 9 on the class path):
`java -cp "asm.jar;asm-tree.jar;asm-analysis.jar" tools/dev/ScanUnboundedScans.java mods/1.7.10 mods/1.12.2`. Upward scans end at the top (air,
as in 1.7.10); downward ones end at the floor the shim worlds emulate below the lowest build height (one bedrock layer, air under it), so
a new hit is a bug only if it reads the world through a path that does not emulate that floor.

## Bytecode check (VerifyError smoke test without the game)

`checkLegacyMod` also runs `loader/.../tools/BytecodeCheck` on every translated jar (on by default; `-Pverify=false` skips it): ASM's data-flow analyzer
over each method of every class, client-only classes included, with type relations answered by `Hierarchy` from class files (nothing is loaded or
initialised): the translated jar and the other jars of the set, the shim, the synthesized API, and the classpath the task runs on (JDK, libraries,
Minecraft/NeoForge client classes, the layer's runtime). It finds what the JVM rejects as a `VerifyError` when the class first loads, which the link check
(owner/name/descriptor of references) cannot see: a value of one type passed where another is required (a 1.20.1 `ModelResourceLocation` handed to a
`ResourceLocation` parameter, a mixin handler typed with a field's old type), a wrong slot kind, a stack underflow.

- Findings are grouped by (expected type, found type): `found is not assignable to expected` once, with a site count and up to three example sites
  (`class.method(desc) insn #N (line L) INVOKEVIRTUAL owner.name(desc)`; `N` is the instruction index in the method, not the byte offset; the analyzer
  reports the first failing instruction per method).
- Unresolvable types are not errors (the link check owns missing classes): they count as assignable and are tallied as "unknown types"; a method whose
  control-flow merge needs an unknown class is skipped and tallied as "methods skipped".
- Output per jar: `verify: N classes, M methods, K findings in J groups (...)`, then the groups; a closing `verify: ... (all jars)` line sums the set.
  The JSON record (`-PcheckJson`, read by `tools/compat/probe.py`) gets `verify` (counts and `groups[]` with `problem`, `expected`, `found`, `sites`,
  `examples`) next to the older `verifyFailures` (failing methods) and `verifyErrors` (first 25 messages).
- `-PverifyFail=true` makes the task exit 1 when anything was found (CI). The check of a 100-jar set is bounded by the translation itself; the library
  class index is cached across jars.
- `./gradlew verifyClasses [-PverifyPath=dir,a.jar]` runs the same verifier over class directories or jars (default: the layer's own compiled classes), so
  a defect in the shim or bridges is found the same way. Unit tests: `loader/src/test/.../tools/BytecodeCheckTest` (synthetic ASM classes).

- Class structure (what the JVM raises as `IncompatibleClassChangeError` while linking): a class that `implements` a non-interface, `extends` an
  interface, or `extends` a final class (1.20.1 `BlockSource` is an interface, 1.21.1's a record). `final` is ignored for game classes that an access
  transformer opens (`public-f net.minecraft...` lines of the layer's own `accesstransformer.cfg`, of the set's jars, and of the checked jar), so
  TerraBlender's `OverworldBiomeBuilder` subclass and the layer's `$LegacyItemPredicate` stand-in are clean.
- The closing report groups over the whole set (the same type pair in several jars is one group, with the jars listed), then prints the number of
  distinct unknown types by package: those are the places the verifier is blind. The non-legacy jars of the set (Curios, GeckoLib...) are read into the
  hierarchy, so what remains unknown is mostly optional integrations with mods that are not in the set (JEI/REI/Jade/Waila/TOP APIs).
- Negative control used when the verifier was validated (2026-11-16; the switch and the `ModelLocation1201` pass are gone since legacy model locations are a
  `ResourceLocation` subclass again, see [1.20.1 client events](Legacy-1.20.1-Client-Events.md)): with the id() conversion pass left out,
  `checkLegacyMod` on ChemLib, SuperMartijn642 core lib and Wireless Chargers reports exactly one group `ModelResourceLocation is not assignable to
  ResourceLocation` (3 sites in 3 jars: `ChemLib ClientEventHandler.onModelRegister`, `ClientRegistrationHandler.registerModelOverwrite`,
  `WirelessChargersClient.register`); without the switch it is silent.

Measured (2026-11-16, Windows, `-Xmx3g`): the 108 ATM 9 jars and libraries of `atm9-1201-all` (22,801 classes, 157,263 methods) take about 85 s in
total, of which the verification is roughly 10 to 25 s over the translation alone; 110 1.12.2 jars (37,215 classes, 242,738 methods) about 2 minutes;
the `mixed` suite (1.7.10 and one 1.12.2 jar, 6,338 classes) about a minute. Findings on that data are in `tools/dev/agent-tasks/1.20.1-client-verify-findings.md`.
Shim-hosted versions are quiet (0 findings on 1.7.10 and `mixed`) apart from the synthesized LWJGL GLU classes in 1.12.2.

What it cannot see (so a clean run is not "the game works"):

- **Runtime casts.** A `checkcast` is accepted by the verifier whatever the type; a `ModelResourceLocation` cast to `ResourceLocation` out of a generic
  container (`Map<?, ResourceLocation>.get`), an `instanceof` that is never true after a type change, a `ClassCastException` from an unchecked
  generic, reflection and `MethodHandle` lookups by name: all fail only when the code runs.
- **Registration order, duplicate registrations**, event bus ordering, missing registry entries, mixin target changes and failed injections (the mixin
  check is `-PmixinExport`), `NoSuchMethodError`/`NoSuchFieldError` of members that exist in the link index but not on the real class.
- **Rendering and data**: models, textures, shaders, GUI layout, recipes and loot (see the resource check below).
- Stack-map frames (recomputed by the analyzer, not read), access checks (private/package access across classes), and types the verifier cannot
  resolve (unknown types count as assignable; an unresolved class in a control-flow merge skips that method).
- Methods the analyzer skips because of its limits are counted in `methods skipped`; none were skipped in the sets above.

## Resource check (rendering smoke test without the game)

`./gradlew checkLegacyMod` (and so `tools/compat/probe.py`) also runs `loader/.../tools/ResourceCheck` on the converted assets of every jar, against the
jars of the same set and the vanilla 1.21.1 client jar (found in the Gradle cache, or `-Dlegacyconnector.check.vanillaJar=...`; switch off with
`-Dlegacyconnector.check.assets=false`). It finds the references that point at nothing, which is how nearly every purple-and-black texture and invisible
block starts: a model's `parent`, a literal texture, an item model override, a blockstate variant's model, and an element face's `#variable` that the parent
chain never defines (checked only for models a blockstate or the item folder uses directly, since templates are completed by their children); plus JSON that
does not parse and PNGs without a readable header.

Every problem gets a verdict so the layer is not blamed for the mods' own defects: **layer** (the original jar ships the file, or it is a vanilla file the
rename tables miss, but it is not there after translation) and **mod** (no original jar ships it, so the game showed it missing in 1.12 too). References into
the namespace of a mod that is not in the set are ignored (optional integrations). The probe record keeps both counts and the first examples (`[layer]` ones
first); the site shows them in the run summary and in each mod's detail, and `tools/compat/missing_report.py` lists the mods that lose the most.

What it cannot see: what a texture looks like, animations, lighting, translucency order, shaders, anything drawn by code, and 1.12 Forge-format blockstates
(translated at runtime, so they are skipped; blockstate models in the vanilla namespace that the runtime generates can show up as possible layer problems).
For those use the headless client tests (`tools/dev/survey.sh`, `quick-shots.sh`).


## Runtime problems (report section and `/legacyconnector problems`)

Besides the offline resource check above, the layer records broken content while the game runs, for every supported legacy version, attributed to the owning mod by registry namespace (never by mod name). One shared, thread-safe collector (`core/problems/LegacyProblems`) keeps at most 40 distinct subjects per mod and kind (later new ones only count as overflow), nothing is logged per record, and the result is one line in `latest.log` ("Legacy Connector problems (...): N in M mod(s)") plus a section at the end of `logs/legacyconnector-report.txt`, rewritten when the world is joined, when a dedicated server has started, and at exit.

| Kind (report token) | Meaning | Recorded by |
|---|---|---|
| `missing_texture` | a baked model's particle or face uses the missing texture (the sprite did not resolve in the atlas) | client, `ModelEvent.BakingCompleted` |
| `missing_model` | a blockstate or item model of the mod baked as the missing model | client, same event |
| `no_item_model`, `no_block_model` | a registered item has no inventory model, or a visible block has a blockstate without a model | client, same event |
| `no_lang_name` | the display name equals the raw translation key (blocks, items, entity types) | client, same event |
| `dropped_recipe` | a generated recipe was left out because an ingredient is a missing item (or its translation threw) | `RecipeBridge`, `RecipeBridge1122` (client and server) |
| `nbt_failure` | a legacy tile entity or entity threw (or produced a tag the chunk writer rejects) while saving its NBT; the chunk saved normally with that object's last good data | `NbtSaveGuard` (hosts of every version; server) |
| `dropped_data` | a data pack registry entry (damage type, biome, feature...) of a translated 1.20.1 mod that Minecraft 1.21.1 cannot decode was left out, with the entries that reference it, so that the registry load (and the world) survives; the reason is in the detail | `RegistryDataLoaderContainmentMixin`, `DataContainment1201` |
| `shader_fallback` | a core shader of a translated 1.20.1 mod was replaced by a no-op program so that the resource reload completes | `ShaderContainmentMixin` |
| `stand_in` | a block, item or mob effect of a translated 1.20.1 mod could not be created on 1.21.1 and is only a plain stand-in under its id (it does nothing in game; the player sees missing content, not an error); the subject is the id, the detail the registry and the reason | `ForgeApi1201.standIn` |
| `runtime_error` | an exception thrown in a translated mod's code that is not a missing API (FailureAttribution1201, LoadGuard1201): the mod is kept, not quarantined; the cause may also be another mod or the layer | `FailureAttribution1201`, `LoadGuard1201` |
| `late_registration` | a hosted mod whose classes native 1.21.1 mods call runs its postInit after every mod's common setup (`LegacyLifecycle`); what it registers there comes after the registries are frozen and is left out; the subject is the id and the registry | `LegacyRegistrar` |
| `workaround` | the layer did something another way than the mod did (it works, but not exactly as before): a registry a 1.19.2 mod made after the registries were frozen was added to the frozen root registry late | `Common1192.register` |
| `mixin_dropped` | a mixin injection, injection point or mixin class of a translated 1.20.1 mod was dropped at translation because its 1.21.1 target is gone or changed shape (a name-only `@Inject` whose `CallbackInfoReturnable<T>` no longer fits the method's return type counts too); that part of the mod does nothing. The subject is the dropped entry, as listed in the jar's `META-INF/legacyconnector/mixin-dropped.txt`; neutralised members that still answer are not counted |

Only plain vanilla-loader models are scanned for textures; models that draw by code (legacy renderers, wrappers) are not asked. Blocks with more than 64 states are sampled.

Section format (one `census` line per mod with registry counts, a `problems` line per mod with problems, indented example lines, a total line):

```
Runtime problems (written 2026-11-16T12:00:00; ...)
  census examplemod: blocks=12 blocks_with_model=11 block_entities=2 block_entities_with_renderer=1 entities=3 entities_with_renderer=3 items=30 items_with_model=29
  problems examplemod: missing_texture=1 missing_model=0 no_item_model=1 no_block_model=1 no_lang_name=0 dropped_recipe=2 nbt_failure=0 dropped_data=0 shader_fallback=0 load_failure=0 runtime_error=0 mixin_dropped=0 stand_in=0 late_registration=0 workaround=0 total=5
    missing_texture examplemod:thing#facing=north: a face uses the missing texture
    dropped_recipe examplemod:gizmo: an ingredient cannot be expressed (missing item or empty ore name)
total: 5 problem(s) in 1 mod(s)
```

`blocks`, `items`, `entities` and `block_entities` come from the registries (also on a dedicated server); the `*_with_*` values only exist in a client session. `/legacyconnector problems` (any player, no cheats needed) prints the same numbers per mod in chat, worst mods first, and names the report file. `tools/compat/from_client.py` reads the `problems` lines: it appends them to a mod's note and rates a mod with problems in 10% or more of its content `partial` instead of `works`.


## Mod survey (per-mod evidence from a real client)

`tools/survey/survey.py` turns mods that are only rated "loads" (they translate offline, nobody looked at them in the game) into evidence-based ratings. Design goal: roughly 5 seconds per mod, so the whole set (about 1,400 jars on 1.7.10 and 1.12.2) fits in two hours.

- **Batches.** One real client (the `runScreenshotTest` control session, perf mods included, `--noperf` opts out) loads 30-60 jars at once into one superflat world; the translation cache is reused between batches. A batch that never reaches the world is bisected down to the offending jar (rated "fails", with the log line). Library jars listed in `tools/survey/libs.txt` are added to every batch. A batch is capped (`--budget`, default 8 minutes of staging, `--load-timeout`); mods not reached are "unknown" and retried by the next run.
- **Bulk scripts.** `enumerate.js` reads the block, item, entity, biome and dimension registries once per batch (attributed by namespace; the namespace-to-jar map comes from `legacyconnector-report.txt`). Per mod, `showcase.js.tpl` runs once on the server thread: it clears the stage, places up to 27 sampled blocks in a grid (exceptions are counted) or spawns up to 12 entity types in a ring, then a control `shot` follows. All commands of a batch are queued at once as control files, so there are no per-item waits.
- **Rating.** From the log scan per namespace (missing texture/model lines, exceptions with the mod's packages in the stack, load failures), placement and spawn exceptions, and a cheap image check against the empty stage (share of changed pixels, share of missing-texture magenta). `works` = content present and no evidence of trouble; `partial` = any problem; `fails` = load failure or the batch crash isolated to this jar; `loads` = no content of its own (nothing to show); `unknown` = not reached. Results are one JSON per jar in `run-survey/results/<mc>/`, JPEG q90 shots in `run-survey/shots/<mc>/` (both gitignored).
- **Commands.** `python tools/survey/survey.py run --mc 1.12.2 --jars "<dir>" [--group 40]` (resumable: jars with a result are skipped; run it again in a loop for unattended use), `stats`, and `merge [--dry]` which adds source "client" rows to `docs/data/mods.json` (never touching maintainer or player entries; "loads" results add nothing). It waits for a free game slot (`--max-games`, default 2 machine-wide) and kills only its own client.
`tools/survey/` turns mods that are only rated "loads" (they translate offline, nobody looked at them in the game) into evidence-based ratings, unattended and without an agent. Goal: about 5 seconds per mod, so all jars (1.12.2, then 1.7.10) fit in a couple of hours.

- **Start**: `python tools/survey/survey.py run --all` starts a fully detached background process (survives closing the terminal and the agent session) and returns at once. It loops over all 1.12.2 jars (`1.12.2 test mods`, `test-mods-1122`, `run-subtest/mods/1.12.2`) and then the 1.7.10 jars (`test-mods*`), skips jars that already have a result, restarts crashed or hung games itself (hard per-batch time limits), kills only its own client (by exact PID; the command line carries `run-survey-main`), waits politely while other agents already run 3 games (`--max-games`), and exits when done (file `DONE`). A single instance only (`lock`).
- **Stop / progress**: `python tools/survey/survey.py stop` writes the `STOP` file the driver polls (delete it before starting again); `status` prints `heartbeat.json` (updated every 10 s: phase, jars done, jars/min, own game PIDs), `progress.log` is the driver's log, `timing.csv` the batch timings.
- **Where things land** (`run-survey-main/` beside the main checkout, gitignored): `results/<mc>/<jar>.json` (raw evidence per jar), `shots/<mc>/` (JPEG q90 per mod), `client-rows.json` (the rated rows), `game/` (the client's run directory and `logs/latest.log`, `last-batch.log` the previous batch's log). The scripts are copied to `run-survey-main/tools` at start, so removing a worktree does not stop a run.
- **Apply**: `python tools/survey/apply.py [--all|--mc 1.12.2] [--dry]` rates the evidence and merges source "client" rows into `docs/data/mods.json` (idempotent; the driver runs it every ~50 jars and at the end; maintainer and player entries are never touched; "loads"/unknown results add nothing). Rating: `works` = content present and nothing wrong; `partial` = a placement or spawn threw, missing texture/model or error log lines for the mod, missing-texture magenta or nothing visible in its shot; `fails` = a load phase failed with nothing to show, or the jar alone crashes the client before the world; `crashes` = the client crashed while showing its sample.
- **Method.** One real client (the `runScreenshotTest` control session, perf mods included, `--noperf` opts out) loads 30-60 jars at once into one superflat world, the translation cache is reused between batches, and a batch that never reaches the world is bisected down to the jar. Library jars listed in `libs.txt` are added to every batch. `enumerate.js` reads the registries once per batch (namespace to jar from `legacyconnector-report.txt`); per mod `showcase.js.tpl` runs once on the server thread (clears the stage, places up to 27 sampled blocks or spawns up to 12 entity types) and one control `shot` follows; all commands of a batch are queued as control files, so there are no per-item waits. The latest.log is scanned per namespace (missing texture/model lines, exceptions with the mod's packages in the stack) and each shot is compared with the empty stage (changed pixels, missing-texture magenta).

## 1.20.1 data census (codec validation without the game)

`./gradlew codecCensus1201 -PcensusJars=<dir of 1.20.1 jars> [-PcensusMode=raw] [-PcensusLimit=n]` converts the data of every jar with `DataConverter1201`, then decodes it with the
1.21.1 codecs: data pack registries through the game's `RegistryDataLoader` (per element), recipes/advancements/loot tables/item modifiers/predicates/tags per file, and
core shader stage references. Mod content is stubbed by id; errors naming mod ids or types are counted as "needs mod". Output: `build/devtools/census1201/summary.md` (per type: ok, failing,
needs mod, top error shapes with file and mod counts) and `results.tsv`. Regression fixtures: `RegistryKillersTest` (loader). Containment of what still fails at run time:
`RegistryDataLoaderContainmentMixin` (registry elements of legacy mods are dropped with their dependents, `dropped_data`) and `ShaderContainmentMixin` (`shader_fallback`).
