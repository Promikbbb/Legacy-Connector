#!/bin/bash
# Graphical test of a whole modpack in one command: hidden, muted client; shots of every mod's blocks and items (capped per mod).
#   PACK=<mods folder or instance folder> tools/dev/pack-shots.sh
#
# The pack is only read: its jars are mirrored into the game folder run-pack-<name>/mods (tools/dev/pack_sync.py; changed jars only, hard
# links on the same volume), its config/ is copied once (files the game folder lacks). One Gradle run writes the launch command
# (writeScreenshotTestLaunch, again only when BUILD=1 or the command is missing); every run after that starts java directly.
# What makes a pack run fast (docs/wiki/Development.md, "Pack mode"):
#   - the world is kept: the first run creates saves/pack-<mod set hash> (its terrain generated once), later runs of the same mod set open it;
#   - the translation cache of the game folder is reused, and a shared one (LEGACYCONNECTOR_SHARED_CACHE, default ~/.cache/legacyconnector/
#     translations) fills a new game folder or worktree;
#   - the shots wait for the world to be loaded and drawn (legacyconnector.shotPace=ready), not for fixed tick counts; PACE=fixed restores them.
#
# Env (defaults in brackets): PACK (required), NAME [pack folder name], MC [] (put top-level non-NeoForge jars into mods/<MC>/, e.g. 1.20.1),
# CONFIG [] (another config folder; the pack's config/, defaultconfigs/, kubejs/ are copied anyway), BLOCKS [6] ITEMS [6] STANDS [6] (per mod; STANDS=0 leaves the armor stand shots out), MODS [] (comma list of mod ids), SKIP [] (shotSkip), SKIP_BLOCKS [] (shotSkipBlocks: mods whose block showcase is left out), TOUR [0], RD [4],
# WORLD [minecraft:flat], SEED [20241022], SCENARIO [full], PACE [ready], WIDTH/HEIGHT [640x360], HEAP [10G], NOPERF [] (no performance mods),
# PERFMODS [run-perfmods], JAVA [] (java executable for the client, default the captured one), GC_ARGS [-XX:+UseG1GC] (collector flags), HEAP_MIN [1G] (initial heap), JVM_EXTRA [] (more JVM arguments, e.g. -XX:StartFlightRecording=...), STALL [600] (s without log growth before the
# game is stopped), MAXRUN [7200] (s), FRESH_WORLD [] (1: a new world even if one is kept), BUILD [] (1: Gradle writes the launch command again).
set -u
cd "$(dirname "$0")/../.." || exit 1
ROOT="$(pwd)"
[ -n "${PACK:-}" ] || { echo "PACK=<mods folder or instance folder> is required" >&2; exit 2; }
[ -d "$PACK" ] || { echo "no such folder: $PACK" >&2; exit 2; }
export JAVA_HOME="${JAVA_HOME:-C:/Program Files/Java/jdk-21}"
NAME="${NAME:-$(basename "$PACK" | tr -c 'A-Za-z0-9._-' '_' | sed 's/_*$//')}"
GAME="run-pack-$NAME"
mkdir -p "$GAME/mods" "$GAME/config"
LAUNCH=build/moddev/screenshotTestLaunch.txt
ENVFILE=build/moddev/screenshotTestLaunchEnv.txt
T0=$SECONDS

# ---- build once
if [ "${BUILD:-}" = 1 ] || [ ! -s "$LAUNCH" ] || grep -q "scala-library" "$LAUNCH"; then
  echo "writing the launch command (one Gradle run)"
  # -PembeddedLibs: the legacy-era libraries (Scala 2.11...) are read from build/legacy-libs like the release jar's, not put on the class path,
  # where they clash with a pack's own copies ("Modules kotori_scala and scala.library export package scala.runtime")
  ./gradlew writeScreenshotTestLaunch -PembeddedLibs --max-workers=2 -q > build/pack-shots-gradle.log 2>&1 || { echo "Gradle failed: build/pack-shots-gradle.log" >&2; exit 1; }
fi

# ---- mods and config
# the instance's config, defaultconfigs and kubejs folders (files the game folder lacks); CONFIG=<dir> names another config folder
copies=()
for base in "$PACK" "$PACK/minecraft" "$PACK/.minecraft"; do
  for d in config defaultconfigs kubejs; do [ -d "$base/$d" ] && copies+=(--copy "$base/$d"); done
done
[ -n "${CONFIG:-}" ] && copies+=(--copy "$CONFIG")
sync=$(python tools/dev/pack_sync.py "$PACK" "$GAME" ${MC:+--mc "$MC"} ${copies[@]+"${copies[@]}"}) || exit 1
echo "$sync"
set_hash="${sync##* set }"
# performance mods (as quick-shots.sh): never a second copy of a mod the pack has, never one whose mandatory dependency is missing
# (the ones the last run copied are listed in .perf-mods.txt and taken out first, so they do not count as the pack's own)
if [ -f "$GAME/.perf-mods.txt" ]; then while IFS= read -r f; do [ -n "$f" ] && rm -f "$GAME/mods/$f"; done < <(tr -d '\r' < "$GAME/.perf-mods.txt"); fi
: > "$GAME/.perf-mods.txt"
PERFMODS="${PERFMODS:-run-perfmods}"
if [ -d "$PERFMODS" ] && [ -z "${NOPERF:-}" ]; then
  while IFS= read -r j; do
    [ -f "$j" ] || continue
    b="$(basename "$j")"; [ -e "$GAME/mods/$b" ] && continue
    cp -f "$j" "$GAME/mods/$b" && echo "$b" >> "$GAME/.perf-mods.txt"
  done < <(python tools/dev/perfmods_filter.py --skip-present "$PERFMODS" "$GAME/mods" | tr -d '\r')
  echo "performance mods: $(wc -l < "$GAME/.perf-mods.txt") added"
fi

# ---- unattended client settings (hidden, muted, no first-launch screens); the test also mutes in code, for the session only
toml="$GAME/config/fml.toml"; touch "$toml"
if grep -q '^\s*earlyWindowControl' "$toml"; then sed -i 's/^\(\s*earlyWindowControl\s*=\s*\).*/\1false/' "$toml"; else echo 'earlyWindowControl = false' >> "$toml"; fi
opts="$GAME/options.txt"; touch "$opts"
for kv in onboardAccessibility:false pauseOnLostFocus:false narrator:0 soundCategory_master:0.0 soundCategory_music:0.0 tutorialStep:none; do
  k="${kv%%:*}"; sed -i "/^$k:/d" "$opts"; echo "$kv" >> "$opts"
done

# ---- every run tests the whole set: a crash of the previous run quarantined the mods that failed in it (left out silently at the next launch)
rm -f "$GAME/.legacyconnector/quarantine.tsv"

# ---- the kept world
world="pack-$set_hash"
if [ -n "${FRESH_WORLD:-}" ] && [ -d "$GAME/saves/$world" ]; then rm -rf "$GAME/saves/$world"; fi
if [ -d "$GAME/saves/$world" ]; then echo "world: $world (kept, opened)"; else echo "world: $world (created now, kept for the next runs of this mod set)"; fi

# ---- memory: the heap plus 2 GB must be free
HEAP="${HEAP:-10G}"
need_mb=$(( ${HEAP%[Gg]} * 1024 + 2048 ))
free_mb=$(powershell -NoProfile -Command "[int]((Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory/1024)" 2>/dev/null | tr -d '\r')
if [ -n "$free_mb" ] && [ "$free_mb" -lt "$need_mb" ]; then
  echo "only ${free_mb} MB free, the client needs about ${need_mb} MB (HEAP=$HEAP + 2 GB): not started" >&2; exit 3
fi

# ---- the java command: the captured one, with this run's heap and shot properties after the captured argument file
shots_dir="$GAME/shots"; rm -rf "$shots_dir"; mkdir -p "$shots_dir"
sc="${LEGACYCONNECTOR_SHARED_CACHE:-$HOME/.cache/legacyconnector/translations}"; mkdir -p "$sc"
# GC_ARGS replaces the collector flags (e.g. "-XX:+UseZGC" on Java 21+), HEAP_MIN the initial heap; JVM_EXTRA adds anything else
# shellcheck disable=SC2206
gc=(${GC_ARGS:--XX:+UseG1GC})
props=(-Xmx"$HEAP" -Xms"${HEAP_MIN:-1G}" "${gc[@]}"
  -Dlegacyconnector.screenshotTest=true -Dlegacyconnector.shotScenario="${SCENARIO:-full}" -Dlegacyconnector.shotWorldType="${WORLD:-minecraft:flat}"
  -Dlegacyconnector.shotTour="${TOUR:-0}" -Dlegacyconnector.shotRenderDistance="${RD:-4}" -Dlegacyconnector.shotBlocksPerMod="${BLOCKS:-6}"
  -Dlegacyconnector.shotItemsPerMod="${ITEMS:-6}" -Dlegacyconnector.shotStandsPerMod="${STANDS:-6}" -Dlegacyconnector.shotPace="${PACE:-ready}" -Dlegacyconnector.shotSeed="${SEED:-20241022}"
  -Dlegacyconnector.shotLoadWorld="$world" -Dlegacyconnector.sharedCache="$sc")
[ -n "${MODS:-}" ] && props+=(-Dlegacyconnector.shotMods="$MODS")
[ -n "${SKIP:-}" ] && props+=(-Dlegacyconnector.shotSkip="$SKIP")
[ -n "${SKIP_BLOCKS:-}" ] && props+=(-Dlegacyconnector.shotSkipBlocks="$SKIP_BLOCKS")
# shellcheck disable=SC2206
[ -n "${JVM_EXTRA:-}" ] && props+=($JVM_EXTRA)
mapfile -t base < <(tr -d '\r' < "$LAUNCH")
cmd=()
for a in "${base[@]}"; do
  [ "$a" = "-cp" ] && cmd+=("${props[@]}")
  cmd+=("$a")
done
cmd[0]="$(cygpath -u "${cmd[0]}")"
# JAVA=<java executable> runs the client on another Java than the captured one (e.g. a newer JDK; Minecraft 1.21.1 needs 21 or later)
[ -n "${JAVA:-}" ] && cmd[0]="$(cygpath -u "$JAVA")"
cmd+=(--width "${WIDTH:-640}" --height "${HEIGHT:-360}")

LOG="$GAME/logs/latest.log"
rm -f "$LOG"
echo "starting the client in $GAME ($(( SECONDS - T0 )) s of preparation)"
( cd "$GAME" && while IFS= read -r kv; do [ -n "$kv" ] && export "$kv"; done < <(tr -d '\r' < "$ROOT/$ENVFILE" 2>/dev/null)
  export ALSOFT_DRIVERS=null   # no sound device at all, whatever the options say
  MSYS2_ARG_CONV_EXCL='*' exec "${cmd[@]}" ) > "$GAME/pack-shots-stdout.log" 2>&1 < /dev/null &
jpid=$!
start=$SECONDS; last_size=0; last_change=$SECONDS; gpid=""; status=0
MARKERS='Preparing crash report|Screenshot test timed out|Failed to encode packet|Failed to decode packet'   # LC contains a legacy mod's load failure and goes on: not a marker
while kill -0 $jpid 2>/dev/null; do
  sleep 5
  if [ -z "$gpid" ] && [ -f "$LOG" ]; then
    gpid=$(grep -a -o "Legacy Connector: process id [0-9]*" "$LOG" 2>/dev/null | head -1 | grep -o "[0-9]*$")
    # the user's programs stay responsive: the test client runs below normal priority
    [ -n "$gpid" ] && powershell -NoProfile -Command "(Get-Process -Id $gpid).PriorityClass = 'BelowNormal'" >/dev/null 2>&1
  fi
  size=$(stat -c %s "$LOG" 2>/dev/null || echo 0)
  if [ "$size" != "$last_size" ]; then last_size=$size; last_change=$SECONDS; fi
  if grep -a -q -E "$MARKERS" "$LOG" 2>/dev/null; then echo "failure marker in the log:"; grep -a -m1 -E "$MARKERS" "$LOG"; status=2; break; fi
  if [ $((SECONDS - last_change)) -ge "${STALL:-600}" ]; then echo "no log output for ${STALL:-600} s: stopped"; status=3; break; fi
  if [ $((SECONDS - start)) -ge "${MAXRUN:-7200}" ]; then echo "running for ${MAXRUN:-7200} s: stopped"; status=3; break; fi
done
if kill -0 $jpid 2>/dev/null; then
  # only the process this run started (its logged process id), never one found by name
  [ -n "$gpid" ] && powershell -NoProfile -Command "Stop-Process -Id $gpid -Force -ErrorAction SilentlyContinue" >/dev/null 2>&1
  kill $jpid 2>/dev/null
fi
wait $jpid 2>/dev/null
echo "shots: $(ls "$shots_dir" 2>/dev/null | wc -l) in $shots_dir; wall time $(( SECONDS - T0 )) s"
[ -f "$LOG" ] && python tools/dev/perf/shot_timeline.py "$LOG"
exit $status
