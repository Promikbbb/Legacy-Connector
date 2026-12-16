#!/usr/bin/env python3
"""Run-time measurement of a folder of Forge 1.20.1 jars: which mods load on the headless server, and what the first failure of each one is.

usage: corpus_run_1201.py <jar-dir> [<jar-dir> ...] [--batch 1] [--only frag,frag] [--skip-done] [--out build/devtools/c1201] [--autostop 60]
                          [--native-dir DIR] [--timeout 600] [--limit N] [--port P] [--min-free-gb G]

Runs on macOS/Linux and Windows (gradlew.bat; the server of this checkout is stopped through tools/dev/verify/kill-server.ps1). Gradle runs with
--priority low --max-workers=2. On a shared machine pass --port (or set VERIFY_PORT_BASE: port = base + 1) and --min-free-gb 5.

Portable (macOS/Linux; measure_1201.py + verify.sh need Windows and the ATM 9 folder). The jars are only read. For every mod (a jar of the jar dirs that is
not only a library of another) it builds an isolated server directory `run-corpus1201/r<n>` with the mod, the 1.20.1 jars of its required dependencies
(closure over mods.toml, newest version) in mods/1.20.1/ and, for the libraries in loader/.../forward/1.20.1/libraries.tsv, the native NeoForge 1.21.1 build
(downloaded from Modrinth once into --native-dir, default <jar-dir>/../test-mods-1201-native), in mods/. Then it starts `./gradlew runServerSubTest`.

--batch N puts N seed mods (plus their closure) into one start; a start that fails names the failed mods (FML "Loading errors encountered"), their jars are
removed and the start repeats (the "iteration" of the result), so one start measures N mods in about the time of 2-4 starts. A start that fails without naming a
mod is bisected. --batch 1 (default) is the cleanest signal (a failure is always that mod's), batches are faster.

Result: <out>/results.json, one record per seed mod: status loads | fails | missing-dep (a required mod is not in the jar dirs, not a layer defect) | stuck |
skipped (FML skipped the jar, or the layer left it out with a "Legacy Connector skipped" line),
client-only (the mod's own classes need client classes while FML constructs it, which a Forge 1.20.1 dedicated server refuses as well: not a layer defect,
check it in a client),
`phase`, `cause` (the FML error lines), `trace` (the first lines of the exception), `content` (blocks, items, entities, block entity types registered) when it
loaded, `warn` (counts of notable log lines of a single-mod start). Logs of every start are kept in <out>/logs. Group the causes with
tools/dev/classify_runtime_1201.py <out>/results.json (the one-command measurement is in tools/dev/agent-tasks/1201-gaps.md).

CORPUS_GRADLE_ARGS adds Gradle properties to the launch (e.g. -PserverHeap=10G for a whole pack with --pack).

Server lock: each start takes one of the three /tmp/legacyconnector-server.lock slots (tools/dev/agent-tasks/BRIEF.md) and always releases it.
"""
import argparse, io, json, os, pathlib, random, re, shutil, signal, socket, subprocess, tempfile, time, urllib.parse, urllib.request, zipfile

try:
    import tomllib
except ImportError:
    import tomli as tomllib  # type: ignore

ROOT = pathlib.Path(__file__).resolve().parents[2]
LIBS_TSV = ROOT / "loader/src/main/resources/legacyconnector/forward/1.20.1/libraries.tsv"
BUILTIN = {"minecraft", "forge", "neoforge", "java", "mixin", "mixinextras", "javafml", "lowcodefml"}
WINDOWS = os.name == "nt"
# the lock slots live in /tmp (on Windows the temp folder, which Git Bash also calls /tmp)
LOCK_DIR = tempfile.gettempdir() if WINDOWS else "/tmp"
# machine-wide start slots; CORPUS_SLOTS raises the count when several runners share the machine (--min-free-gb then gates on memory)
LOCKS = [os.path.join(LOCK_DIR, "legacyconnector-server.lock" + ("" if i == 0 else ".%d" % (i + 1))) for i in range(int(os.environ.get("CORPUS_SLOTS", "3")))]
API = "https://api.modrinth.com/v2"
UA = {"User-Agent": "legacyconnector-corpus-run"}


# ---------------------------------------------------------------- jar index
def read_mods_toml(z):
    try:
        raw = z.read("META-INF/mods.toml").decode("utf-8", "replace")
    except KeyError:
        return None
    try:
        return tomllib.loads(raw)
    except Exception:
        return None


def optional_deps(t):
    """Mod ids a 1.20.1 mods.toml names as optional dependencies (an integration the mod runs only when that mod is present)."""
    out = set()
    dl = t.get("dependencies") or {}
    for owner, lst in (dl.items() if isinstance(dl, dict) else ()):
        for d in (lst if isinstance(lst, list) else ()):
            if isinstance(d, dict) and d.get("modId") and d.get("mandatory", d.get("type", "")) not in (True, "required"):
                out.add(d["modId"])
    return out


def required_deps(t):
    """Required mod ids a 1.20.1 mods.toml names (mandatory=true or type="required"), less the built-in ones."""
    deps = set()
    dl = t.get("dependencies") or {}
    # [[dependencies.<modid>]] tables; a few jars write a bare [[dependencies]] array instead (FML reads neither as a dependency of a mod)
    for owner, lst in (dl.items() if isinstance(dl, dict) else ()):
        if not isinstance(lst, list):
            continue
        for d in lst:
            if not isinstance(d, dict):
                continue
            req = d.get("mandatory", d.get("type", "")) in (True, "required")
            if req and d.get("modId") and d["modId"].lower() not in BUILTIN:
                deps.add(d["modId"])
    return deps


def jar_info(path):
    """{ids, version, deps (required mod ids)} of a jar and of the jars nested in META-INF/jarjar; None for a non-mod."""
    try:
        z = zipfile.ZipFile(path)
    except Exception:
        return None
    with z:
        t = read_mods_toml(z)
        if t is None:
            return None
        ids, deps, opt, ver = set(), set(), set(), ""
        for m in t.get("mods", []):
            if m.get("modId"):
                ids.add(m["modId"])
                ver = ver or str(m.get("version", ""))
        deps |= required_deps(t)
        opt |= optional_deps(t)
        for n in z.namelist():
            if n.startswith("META-INF/jarjar/") and n.endswith(".jar"):
                try:
                    with zipfile.ZipFile(io.BytesIO(z.read(n))) as zz:
                        tt = read_mods_toml(zz) or {}
                        for m in tt.get("mods", []):
                            if m.get("modId"):
                                ids.add(m["modId"])
                        # a nested mod's own requirements count too (a mod bundling another that needs a library it does not name itself)
                        deps |= required_deps(tt)
                except Exception:
                    pass
        deps -= ids
        loader = str(t.get("modLoader", "javafml"))
        if loader in LANG_NATIVES:
            deps.add(loader)
        return {"ids": ids, "deps": deps, "opt": opt - deps - ids, "version": ver}


LANG_NATIVES = {"kotlinforforge": "kotlin-for-forge"}


def native_deps(path):
    """Required mod ids of a native 1.21.1 build (its neoforge.mods.toml, type "required" by default), less its own and nested ids: a native
    library brought in for a 1.20.1 mod may itself need another library."""
    try:
        with zipfile.ZipFile(path) as z:
            t = tomllib.loads(z.read("META-INF/neoforge.mods.toml").decode("utf-8", "replace"))
            nested = set()
            for n in z.namelist():
                if n.startswith("META-INF/jarjar/") and n.endswith(".jar"):
                    try:
                        with zipfile.ZipFile(io.BytesIO(z.read(n))) as zz:
                            tt = tomllib.loads(zz.read("META-INF/neoforge.mods.toml").decode("utf-8", "replace"))
                            nested |= {m["modId"] for m in tt.get("mods", []) if m.get("modId")}
                    except Exception:
                        pass
    except Exception:
        return set()
    own = {m["modId"] for m in t.get("mods", []) if m.get("modId")} | nested
    deps = set()
    for lst in (t.get("dependencies") or {}).values():
        if not isinstance(lst, list):
            continue
        for d in lst:
            if d.get("type", "required") == "required" and d.get("modId") and d["modId"].lower() not in BUILTIN:
                deps.add(d["modId"])
    return deps - own


def lib_packages(ndir, libs):
    """{library mod id: set of 3-segment package prefixes} from the native 1.21.1 builds already in ndir (their own classes, not nested jars)."""
    out = {}
    for j in sorted(ndir.glob("*.jar")):
        try:
            with zipfile.ZipFile(j) as z:
                t = tomllib.loads(z.read("META-INF/neoforge.mods.toml").decode("utf-8", "replace"))
            info = {"ids": {m["modId"] for m in t.get("mods", []) if m.get("modId")}}
        except Exception:
            info = jar_info(j)
        if not info:
            continue
        ids = [i for i in info["ids"] if i in libs]
        if not ids:
            continue
        pk = set()
        try:
            with zipfile.ZipFile(j) as z:
                for n in z.namelist():
                    parts = n.split("/")
                    if n.endswith(".class") and not n.startswith("META-INF/") and len(parts) > 3:
                        pk.add("/".join(parts[:3]))
        except Exception:
            continue
        for i in ids:
            out.setdefault(i, set()).update(pk)
    return out


def pack_library_packages(index, libs):
    """{mod id: 3-segment package prefixes} of the set's jars that another jar of the set declares as a dependency (not libraries.tsv ones, which
    lib_packages covers): a jar referencing those packages needs the jar. Game and platform packages never count."""
    declared = set()
    for i in index.values():
        declared |= i.get("deps", set())
    out = {}
    for p, i in index.items():
        ids = [m for m in i["ids"] if m in declared and m not in libs]
        if not ids:
            continue
        pk = set()
        try:
            with zipfile.ZipFile(p) as z:
                for n in z.namelist():
                    parts = n.split("/")
                    if n.endswith(".class") and not n.startswith("META-INF/") and len(parts) > 3 and not n.startswith(VANILLA_PREFIXES):
                        pk.add("/".join(parts[:3]))
        except Exception:
            continue
        if pk:
            for m in ids:
                out.setdefault(m, set()).update(pk)
    return out


def implicit_deps(path, own_ids, lib_pk, cache):
    """Library mod ids whose packages the jar's classes reference without declaring the library (MCreator mods use GeckoLib so): a player has
    the library installed, so the start gets its native build too. Cached per jar name and size in cache (a dict saved by the caller)."""
    key = "%s|%d" % (path.name, path.stat().st_size)
    if key in cache:
        return set(cache[key])
    found = set()
    try:
        with zipfile.ZipFile(path) as z:
            own = {"/".join(n.split("/")[:3]) for n in z.namelist() if n.endswith(".class")}
            wanted = {lib: [p.encode() + b"/" for p in pk if p not in own] for lib, pk in lib_pk.items() if lib not in own_ids}
            for n in z.namelist():
                if not n.endswith(".class") or not wanted:
                    continue
                data = z.read(n)
                for lib in [l for l, pks in wanted.items() if any(x in data for x in pks)]:
                    found.add(lib)
                    del wanted[lib]
    except Exception:
        pass
    cache[key] = sorted(found)
    return found  # modLoader values other than javafml/lowcodefml: the native 1.21.1 language provider


def vkey(v):
    return [(0, int(x)) if x.isdigit() else (1, x) for x in re.split(r"[.\-+_]", v)]


def load_libs():
    out = {}
    for l in LIBS_TSV.read_text(encoding="utf-8").splitlines():
        if l.startswith("#") or not l.strip():
            continue
        c = l.split("\t")
        out[c[0]] = c[2].rstrip("/").rsplit("/", 1)[-1]
    return out


def http(url):
    for a in range(4):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=90) as r:
                return r.read()
        except Exception:
            if a == 3:
                return None
            time.sleep(2 * (a + 1))


DEV_NEOFORGE = (21, 1, 258)  # the NeoForge of the dev environment (build.gradle neo_version); a native library asking for more does not start


def neoforge_floor(jar_bytes):
    """Lowest NeoForge version the jar's neoforge.mods.toml asks for, as a tuple (0 if unknown)."""
    try:
        with zipfile.ZipFile(io.BytesIO(jar_bytes)) as z:
            t = tomllib.loads(z.read("META-INF/neoforge.mods.toml").decode("utf-8", "replace"))
        for lst in (t.get("dependencies") or {}).values():
            for d in lst:
                if d.get("modId") == "neoforge":
                    m = re.match(r"[\[(]\s*([\d.]+)", str(d.get("versionRange", "")))
                    if m:
                        return tuple(int(x) for x in m.group(1).split(".") if x.isdigit())
    except Exception:
        pass
    return (0,)


def native_jar(slug, ndir):
    """The newest NeoForge 1.21.1 build of a Modrinth project (slug or project id) that starts on the dev NeoForge, cached in ndir (None if there is none).
    Every download is appended to <ndir>/downloads.tsv (slug, file, size, sha1, url, date) for the jar ledger, and the version's required Modrinth
    dependencies (project ids) to <ndir>/deps.json, which native_closure reads."""
    cached = sorted(ndir.glob(slug + "__*.jar"))
    if cached:
        return cached[-1]
    q = urllib.parse.urlencode({"game_versions": json.dumps(["1.21.1"]), "loaders": json.dumps(["neoforge"])})
    raw = http("%s/project/%s/version?%s" % (API, slug, q))
    vs = json.loads(raw) if raw else []
    for v in vs[:10]:
        f = next((x for x in v["files"] if x.get("primary")), v["files"][0])
        same = sorted(ndir.glob("*__" + f["filename"]))   # the same file, fetched before under the project's slug or id
        if same:
            return same[0]
        data = http(f["url"])
        if not data:
            continue
        if neoforge_floor(data) > DEV_NEOFORGE:
            continue
        ndir.mkdir(parents=True, exist_ok=True)
        dest = ndir / (slug + "__" + f["filename"])
        dest.write_bytes(data)
        import hashlib
        with open(ndir / "downloads.tsv", "a", encoding="utf-8") as log:
            log.write("%s\t%s\t%d\t%s\t%s\t%s\n" % (slug, f["filename"], len(data), hashlib.sha1(data).hexdigest(), f["url"], time.strftime("%Y-%m-%d")))
        dfile = ndir / "deps.json"
        dmap = json.loads(dfile.read_text()) if dfile.exists() else {}
        dmap[dest.name] = sorted({d["project_id"] for d in v.get("dependencies", []) if d.get("dependency_type") == "required" and d.get("project_id")})
        dfile.write_text(json.dumps(dmap, indent=0, sort_keys=True))
        return dest
    return None


def native_closure(slug, ndir):
    """native_jar of a project plus, recursively, the native builds of its required Modrinth dependencies (a native mod of the pack brings what it needs)."""
    out, todo, seen = [], [slug], set()
    dfile = ndir / "deps.json"
    while todo:
        s = todo.pop()
        if s in seen:
            continue
        seen.add(s)
        j = native_jar(s, ndir)
        if not j:
            continue
        out.append(j)
        dmap = json.loads(dfile.read_text()) if dfile.exists() else {}
        todo.extend(dmap.get(j.name, []))
    return out


# ---------------------------------------------------------------- server run
PORT = [0]
# one translation cache for every start and every shard (LEGACYCONNECTOR_SHARED_CACHE): run folders are wiped per start, so without it each start
# translates all its jars again; a translation is reused while what it used of the mod set is unchanged (the loader's per-jar dependency files)
SHARED_CACHE = [""]


def free_port():
    if PORT[0]:
        return PORT[0]
    for _ in range(100):
        p = random.randrange(26000, 32000)
        try:
            for q in (p, p + 1):
                with socket.socket() as s:
                    s.bind(("", q))
            return p
        except OSError:
            continue
    return 25999


HELD = []


def release_lock(*_):
    while HELD:
        lk = HELD.pop()
        try:
            os.remove(lk + "/owner")
        except OSError:
            pass
        try:
            os.rmdir(lk)
        except OSError:
            pass
    if _:
        raise SystemExit(143)


signal.signal(signal.SIGTERM, release_lock)
signal.signal(signal.SIGINT, release_lock)


def _process_started(pid):
    """Start time (seconds since the epoch) of a running process, None when no such process runs (Windows: through the Win32 API, never os.kill, which
    terminates the process there)."""
    if WINDOWS:
        import ctypes
        from ctypes import wintypes
        k = ctypes.windll.kernel32
        h = k.OpenProcess(0x1000, False, pid)   # PROCESS_QUERY_LIMITED_INFORMATION
        if not h:
            return None
        try:
            code = wintypes.DWORD()
            if not k.GetExitCodeProcess(h, ctypes.byref(code)) or code.value != 259:   # STILL_ACTIVE
                return None
            t = [wintypes.FILETIME() for _ in range(4)]
            if not k.GetProcessTimes(h, *[ctypes.byref(x) for x in t]):
                return 0.0
            ft = (t[0].dwHighDateTime << 32) | t[0].dwLowDateTime
            return ft / 1e7 - 11644473600
        finally:
            k.CloseHandle(h)
    try:
        os.kill(pid, 0)
    except ProcessLookupError:
        return None
    except OSError:
        pass
    return 0.0


def stale_lock(slot):
    """A slot whose owner is gone: its process does not run, or the pid now belongs to a process started after the slot was taken (a stopped run that
    could not release it: a killed process runs no signal handler)."""
    try:
        text = pathlib.Path(slot, "owner").read_text()
        taken = os.path.getmtime(os.path.join(slot, "owner"))
    except OSError:
        return False   # being written right now, or not ours to judge
    m = re.match(r"corpus_run_1201 pid (\d+)", text)
    if not m:
        return False
    started = _process_started(int(m.group(1)))
    return started is None or started > taken + 5


def take_lock():
    while True:
        for s in LOCKS:
            if os.path.isdir(s) and stale_lock(s):
                print("  lock %s: its runner is gone, taken over" % s, flush=True)
                try:
                    os.remove(os.path.join(s, "owner"))
                    os.rmdir(s)
                except OSError:
                    pass
            try:
                os.mkdir(s)
                HELD.append(s)
                pathlib.Path(s, "owner").write_text("corpus_run_1201 pid %d in %s\n" % (os.getpid(), ROOT))
                return s
            except FileExistsError:
                continue
        time.sleep(30)


def free_memory_gb():
    """Free physical memory in GB (Windows: Win32_OperatingSystem; elsewhere /proc/meminfo or vm_stat; None when unknown)."""
    try:
        if WINDOWS:
            out = subprocess.run(["powershell", "-NoProfile", "-Command", "(Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory"],
                                 capture_output=True, text=True, timeout=60).stdout.strip()
            return int(out) / 1024 / 1024
        if os.path.exists("/proc/meminfo"):
            for l in open("/proc/meminfo"):
                if l.startswith("MemAvailable:"):
                    return int(l.split()[1]) / 1024 / 1024
    except Exception:
        pass
    return None


MIN_FREE_GB = [0.0]
PACK_FILES = [""]   # --pack-files


def wait_for_memory():
    """Shared machines: start a server only with MIN_FREE_GB of physical memory free; otherwise wait (checked every minute)."""
    if not MIN_FREE_GB[0]:
        return
    said = False
    while True:
        gb = free_memory_gb()
        if gb is None or gb >= MIN_FREE_GB[0]:
            return
        if not said:
            print("  waiting for memory: %.1f GB free, %.1f GB wanted" % (gb, MIN_FREE_GB[0]), flush=True)
            said = True
        time.sleep(60)


def kill_servers_in(run_dir):
    if WINDOWS:  # the server java of THIS checkout (its program-args file lives under ROOT/build), as tools/dev/verify.sh does
        subprocess.run(["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", str(ROOT / "tools/dev/verify/kill-server.ps1"), "-Root", str(ROOT)],
                       capture_output=True, timeout=120)
        return
    me = str(run_dir)
    for pid in subprocess.run(["pgrep", "-f", "serverSubTestRunProgramArgs"], capture_output=True, text=True).stdout.split():
        cwd = subprocess.run(["lsof", "-a", "-d", "cwd", "-p", pid, "-Fn"], capture_output=True, text=True).stdout
        if ("n" + me) in cwd.splitlines():
            subprocess.run(["kill", pid])
            time.sleep(3)
            subprocess.run(["kill", "-9", pid], stderr=subprocess.DEVNULL)


def gradle_cmd(run_dir, autostop):
    """runServerSubTest at low priority (the daemon and the server it forks run below normal: other work on the machine goes first) and two workers."""
    return ([str(ROOT / "gradlew.bat")] if WINDOWS else ["./gradlew"]) + [
        "runServerSubTest", "-q", "--priority", "low", "--max-workers=2", "-PsubTestDir=" + str(run_dir), "-PautostopTicks=%d" % autostop]


# One Gradle run per runner (writeServerSubTestLaunch builds the game and writes the server's java command, as tools/dev/verify.sh does);
# every start then runs that java command in its run folder. A Gradle start per server start cost about 110 s of a 190 s start.
DIRECT = [None]  # (argv, env additions) once written; None: one Gradle run per start (--gradle-per-start, or the launch file failed)


def prepare_direct(autostop, env):
    launch, envfile = ROOT / "build/moddev/serverSubTestLaunch.txt", ROOT / "build/moddev/serverSubTestLaunchEnv.txt"
    log = ROOT / "build/devtools/corpus-launch-gradle.log"
    log.parent.mkdir(parents=True, exist_ok=True)
    cmd = ([str(ROOT / "gradlew.bat")] if WINDOWS else ["./gradlew"]) + [
        "writeServerSubTestLaunch", "-q", "--priority", "low", "--max-workers=2", "-PautostopTicks=%d" % autostop,
        # the legacy libraries (Scala 2.11, trove, ...) as in the distributable jar, handed to FML only when a legacy mod needs them: on the dev class path they
        # enter the module layer and clash with a native mod bundling the same packages ("Modules scala.library and kotori_scala export package scala.compat")
        "-PembeddedLibs"] + os.environ.get("CORPUS_GRADLE_ARGS", "").split()
    with open(log, "w") as out:
        rc = subprocess.run(cmd, cwd=ROOT, env=env, stdout=out, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL).returncode
    if rc != 0 or not launch.exists() or launch.stat().st_size == 0:
        print("writeServerSubTestLaunch failed (%s): one Gradle run per start" % log, flush=True)
        return None
    argv = [l for l in launch.read_text(encoding="utf-8").splitlines() if l.strip()]
    extra = {}
    if envfile.exists():
        for l in envfile.read_text(encoding="utf-8").splitlines():
            if "=" in l:
                k, v = l.split("=", 1)
                extra[k] = v
    return argv, extra


# the self tests are over and the results logged once the server stops; saving a world the next start deletes cost about 25 s
STOPPING = "[net.minecraft.server.MinecraftServer/]: Stopping server"


def start(run_dir, autostop, timeout):
    wait_for_memory()
    lock = take_lock()
    t0 = time.time()
    try:
        glog = run_dir.parent / (run_dir.name + "-gradle.log")
        env = dict(os.environ)
        if SHARED_CACHE[0]:
            env["LEGACYCONNECTOR_SHARED_CACHE"] = SHARED_CACHE[0]
        if "JAVA_HOME" not in env and not WINDOWS:
            env["JAVA_HOME"] = subprocess.run(["/usr/libexec/java_home", "-v", "21"], capture_output=True, text=True).stdout.strip()
        with open(glog, "w") as out:
            if DIRECT[0]:
                argv, extra = DIRECT[0]
                env.update(extra)
                # the game directory is the working directory (the program arguments say --gameDir .); below normal priority, as Gradle's --priority low
                p = subprocess.Popen(argv, cwd=run_dir, env=env, stdout=out, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL,
                                     **({"creationflags": 0x4000} if WINDOWS else {"start_new_session": True}))
            else:
                p = subprocess.Popen(gradle_cmd(run_dir, autostop), cwd=ROOT, env=env, stdout=out, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL,
                                     **({} if WINDOWS else {"start_new_session": True}))
            try:
                wait_or_fatal(p, run_dir / "logs/latest.log", timeout, stop_early=bool(DIRECT[0]))
            except subprocess.TimeoutExpired:
                kill_servers_in(run_dir)
                if WINDOWS:  # gradlew.bat -> the Gradle client java: end the whole tree (the daemon itself stays, as after any build)
                    subprocess.run(["taskkill", "/T", "/F", "/PID", str(p.pid)], capture_output=True)
                p.kill()
                p.wait()
        kill_servers_in(run_dir)
        log = run_dir / "logs/latest.log"
        text = log.read_text(encoding="utf-8", errors="replace") if log.exists() else ""
        return text, glog.read_text(encoding="utf-8", errors="replace") if glog.exists() else "", time.time() - t0
    finally:
        release_lock()


# a start that hit one of these is over: the server JVM often stays alive after it (non-daemon mod threads), and waiting for the timeout
# cost 10 minutes per failed start
FATAL = ("Loading errors encountered:", "Crash report saved to", "Failed to start the minecraft server", "Encountered an unexpected exception",
         "Failed to load datapacks, can't proceed")   # the server then idles without exiting


def wait_or_fatal(p, log, timeout, grace=10, stop_early=False):
    """Waits for the server (or Gradle) process; returns early (raising TimeoutExpired so the caller ends it) once the server log shows a fatal
    error, or with stop_early once the server is stopping (everything the runner reads is logged by then)."""
    end = time.time() + timeout
    seen = None
    stopping = None
    while True:
        try:
            p.wait(timeout=5)
            return
        except subprocess.TimeoutExpired:
            pass
        if time.time() > end:
            raise subprocess.TimeoutExpired(p.args, timeout)
        if seen is None:
            try:
                text = log.read_text(encoding="utf-8", errors="replace") if log.exists() else ""
            except OSError:
                text = ""
            if any(m in text for m in FATAL):
                seen = time.time()
            elif stop_early and stopping is None and STOPPING in text:
                stopping = time.time()
            if stopping is not None and time.time() - stopping > 2:
                raise subprocess.TimeoutExpired(p.args, timeout)
        elif time.time() - seen > grace:  # let the log finish the error block first
            raise subprocess.TimeoutExpired(p.args, timeout)


NATIVE_IDS = {}


def _toml_ids(z):
    try:
        t = tomllib.loads(z.read("META-INF/neoforge.mods.toml").decode("utf-8", "replace"))
        return {m["modId"] for m in t.get("mods", []) if m.get("modId")}
    except Exception:
        return set()


NATIVE_PKGS = {}


def native_packages(j):
    """Class packages (slash form) of a native 1.21.1 jar, cached."""
    if j not in NATIVE_PKGS:
        pk = set()
        try:
            with zipfile.ZipFile(j) as z:
                for n in z.namelist():
                    if n.endswith(".class") and "/" in n and not n.startswith("META-INF/"):
                        pk.add(n.rsplit("/", 1)[0])
        except Exception:
            pass
        NATIVE_PKGS[j] = frozenset(pk)
    return NATIVE_PKGS[j]


VANILLA_PREFIXES = ("net/minecraft/", "com/mojang/", "net/neoforged/", "java/", "javax/", "jdk/", "sun/", "org/kylepitcock/", "legacyconnector/")


def blamed_natives(trace, native_of):
    """Pack jars whose native build a translated mod's failure points at: the error names a class of the native jar (a method or class of the
    library's 1.21.1 API that differs from the 1.19.2 one the mod was written for), or the innermost exception was thrown inside the native mod
    (TRANSFORMER/<native id>@ in its first frames). Such a library runs translated next to its translated dependents instead."""
    if not trace:
        return []
    parts = trace.split(" | ")
    last = max((i for i, t in enumerate(parts) if t.startswith("Caused by") or re.match(r"[\w.$]+(Exception|Error)\b", t)), default=0)
    head = parts[last]
    frames = [t for t in parts[last + 1:last + 4] if t.startswith("at ")]
    names = {m.replace(".", "/") for m in re.findall(r"\b((?:[a-z_][\w]*[./]){2,}[A-Z][\w$]*)", head)}
    pkgs = {n.rsplit("/", 1)[0] for n in names if not n.startswith(VANILLA_PREFIXES)}
    mods = set(re.findall(r"TRANSFORMER/([a-z0-9_]+)@", " ".join(frames)))
    out = []
    for q, nl in native_of.items():
        own = nl[:1]   # the library's own build, not the dependencies it brings (a library that needs Architectury is not to blame for it)
        if any(pkgs & native_packages(j) for j in own) or any(mods & native_ids(j) for j in own):
            out.append(q)
    return out


def drop_displacing_natives(native_of, index, lib_served=frozenset()):
    """A native build whose required native dependencies declare a mod id of a pack jar that runs translated would push that jar aside (Ars Creo's 1.21.1
    build pulls Ars Nouveau 5, the pack's Ars Nouveau 3 then ran as a side-by-side copy beside it and its 1.19.2 add-ons broke); a player keeps the pack's
    jars, so such a build is not used and its own jar runs translated. Repeated: a jar that runs translated because of this can push out another build.
    lib_served: the mod ids whose pack jar runs as the library's native build (libraries.tsv), never a translated jar here.
    Returns the jars whose native build was dropped."""
    dropped = []
    while True:
        translated = [q for q in index if q not in native_of and not (index[q]["ids"] & lib_served)]
        drop = {}
        for p, nl in native_of.items():
            if p == LIBS_KEY:
                continue
            # what the build brings (its native dependencies) and what its own mods.toml files require: a required mod that runs translated here
            # has the 1.19.2 version, which never fits the native's range (Ars Creo 5 requires Ars Nouveau 5, AttributeFix 21 Bookshelf 21)
            needs = [(j.name, native_ids(j)) for j in nl[1:]]
            needs += [(j.name, {d for d, required in native_deps(j) if required}) for j in nl]
            for jname, ids in needs:
                for q in translated:
                    hit = index[q]["ids"] & ids
                    if hit and q != p:
                        drop.setdefault(p, (jname, q.name, sorted(hit)[0]))
        if not drop:
            return dropped
        for p, (j, q, mid) in drop.items():
            del native_of[p]
            dropped.append(p)
            print("  native build of %s needs (through %s) mod %s, which would push the pack's %s aside: runs translated" % (p.name, j, mid, q), flush=True)


def drop_unstartable_libs(native_of, libs, no_lib, ndir):
    """A libraries.tsv library whose native build requires a mod no native of the set provides (it runs translated here, in its old version, or
    nothing has it: AttributeFix 21 requires Bookshelf 21 and Prickle, the pack's Bookshelf runs translated) cannot start; its pack jar runs translated
    instead (no_lib), and its native leaves the library set. Returns the library ids that fell back."""
    dropped = []
    while True:
        provided = set()
        for nl in native_of.values():
            for j in nl:
                provided |= native_ids(j)
        bad = {}
        for d in sorted(served_libs(libs, no_lib, ndir)):
            nj = native_jar(libs.get(d) or LANG_NATIVES[d], ndir)
            if nj not in native_of.get(LIBS_KEY, []):
                continue
            missing = sorted(dep for dep, required in native_deps(nj) if required and dep not in provided)
            if missing:
                bad[d] = (nj.name, missing)
        if not bad:
            return dropped
        for d, (jname, missing) in bad.items():
            no_lib.add(d)
            dropped.append(d)
            native_of[LIBS_KEY] = [j for j in native_of[LIBS_KEY] if d not in native_ids(j)]
            print("  native library %s (%s) requires %s, which no native of the set provides: the pack's %s runs translated" % (d, jname, ", ".join(missing), d), flush=True)


def settle_natives(native_of, index, libs, no_lib, ndir):
    """Drops library natives that cannot start and native builds that would push a translated pack jar aside, until neither changes anything.
    Returns the jars whose native build was dropped."""
    dropped = []
    while True:
        libs_out = drop_unstartable_libs(native_of, libs, no_lib, ndir)
        mods_out = drop_displacing_natives(native_of, index, served_libs(libs, no_lib, ndir))
        dropped += mods_out
        if not libs_out and not mods_out:
            return dropped


def needed_libs(libs, index, pack=False):
    """{library id: slug} of the libraries.tsv libraries the set uses: a jar of the set is one, or names one as a required dependency (declared or found
    in its classes). A player installs those, not the whole table: a native library nothing asks for (Photon, Colorwheel, CraftTweaker beside a pack
    that ships none of them) would only add its own failures to the run. What those natives need in turn comes in through resolve_native_deps. In a
    pack, a library only found in a jar's classes (IE's CraftTweaker integration, guarded by a mod check) is not installed either: the pack decides."""
    used = set()
    for i in index.values():
        used |= set(i["ids"]) | set(i.get("deps", ())) - (set(i.get("impl", ())) if pack else set())
    return {lib: slug for lib, slug in libs.items() if lib in used}


def served_libs(libs, no_lib, ndir):
    """The libraries.tsv (and language) mod ids whose pack jar runs as the library's native build: it exists and did not fall back."""
    return frozenset(d for d in set(libs) | set(LANG_NATIVES) if d not in no_lib and native_jar(libs.get(d) or LANG_NATIVES[d], ndir))


def jar_classes(j, nested=True):
    """Class names (internal form) of a jar, with those of its jar-in-jar jars when nested."""
    out = set()
    try:
        with zipfile.ZipFile(j) as z:
            for n in z.namelist():
                if n.endswith(".class") and not n.startswith("META-INF/"):
                    out.add(n[:-6])
                elif nested and n.startswith("META-INF/jarjar/") and n.endswith(".jar"):
                    try:
                        with zipfile.ZipFile(io.BytesIO(z.read(n))) as inner:
                            out |= {m[:-6] for m in inner.namelist() if m.endswith(".class") and not m.startswith("META-INF/")}
                    except Exception:
                        pass
    except Exception:
        pass
    return out


CLASS_REF = re.compile(rb"[A-Za-z_][A-Za-z0-9_]*(?:/[A-Za-z0-9_$]+)+")


def missing_in_native(lib_jar, native_jars, users, renames=None, handled=frozenset()):
    """Classes of the library jar's packages that the users (jars of the set built against it) reference and the native builds do not have, after the
    lib-classes renames: those users cannot link against the native build, so the library runs as the set's own translated jar (a start that tries
    the native only fails on them). A class-level answer; a missing method still shows up in a start. Returns {user jar name: sorted missing}."""
    own = jar_classes(lib_jar, nested=False)
    pkgs = {c.rsplit("/", 1)[0] for c in own if "/" in c}
    have = set()
    for j in native_jars:
        have |= jar_classes(j)
    renames = renames or {}
    out = {}
    for u in users:
        mine = jar_classes(u, nested=False)
        miss = set()
        try:
            with zipfile.ZipFile(u) as z:
                for n in z.namelist():
                    if not n.endswith(".class") or n.startswith("META-INF/"):
                        continue
                    for m in CLASS_REF.findall(z.read(n)):
                        c = m.decode("ascii", "replace")
                        if c not in own and c[:1] == "L" and c[1:] in own:
                            c = c[1:]   # a descriptor (Lpkg/Cls;): the class it names
                        if c in mine or c.rsplit("/", 1)[0] not in pkgs or c not in own or c in handled:
                            continue
                        if "/client/" in c or n.find("/client/") >= 0:
                            continue   # client code: a dedicated server never loads it (the layer leaves such a reference soft); a client test judges it
                        to = renames.get(c, c)
                        if to != c and to.startswith(("org/kylepitcock/", "legacyconnector/")):
                            continue   # the table moves it onto a class of the layer (Architectury's EventBuses): the layer provides it
                        if to not in have:
                            miss.add(c)
        except Exception:
            pass
        if miss:
            out[u.name] = sorted(miss)
    return out


def lib_class_renames():
    """Old-to-new class names of every forward stage's lib-classes.tsv (a bridged library class that moved); a class another lib-*.tsv row handles
    (calls redirected, a stand-in) maps to itself and counts as present."""
    out, handled = {}, set()
    for f in sorted((ROOT / "loader/src/main/resources/legacyconnector/forward").glob("*/lib-*.tsv")):
        for line in f.read_text(encoding="utf-8").splitlines():
            c = line.split("\t")
            if line.startswith("#") or not c[0]:
                continue
            if f.name == "lib-classes.tsv" and len(c) >= 2 and c[1]:
                out.setdefault(c[0], c[1])
            else:
                handled.add(c[0])
    return out, handled


def native_ids(j):
    """Mod ids of a native 1.21.1 jar (its neoforge.mods.toml and those of its jar-in-jar mods: Create 6 ships Flywheel and Ponder inside), cached."""
    if j not in NATIVE_IDS:
        ids = set()
        try:
            with zipfile.ZipFile(j) as z:
                ids = _toml_ids(z)
                for n in z.namelist():
                    if n.startswith("META-INF/jarjar/") and n.endswith(".jar"):
                        try:
                            with zipfile.ZipFile(io.BytesIO(z.read(n))) as inner:
                                ids |= _toml_ids(inner)
                        except Exception:
                            pass
        except Exception:
            pass
        NATIVE_IDS[j] = frozenset(ids)
    return NATIVE_IDS[j]


def _toml_deps(z, out):
    try:
        t = tomllib.loads(z.read("META-INF/neoforge.mods.toml").decode("utf-8", "replace"))
    except Exception:
        return
    dl = t.get("dependencies") or {}
    for lst in (dl.values() if isinstance(dl, dict) else ()):
        for d in (lst if isinstance(lst, list) else ()):
            if not isinstance(d, dict) or not d.get("modId") or d["modId"].lower() in BUILTIN:
                continue
            kind = str(d.get("type", "required" if d.get("mandatory", True) else "optional")).lower()
            # optional and incompatible: FML checks the version of a PRESENT mod against the range, and a 1.20.1 copy never fits it
            if kind in ("required", "optional", "incompatible"):
                out.append((d["modId"], kind == "required"))


def native_deps(j):
    """[(mod id, required)] of a native 1.21.1 jar's neoforge.mods.toml and its jar-in-jar mods' (FML checks those too), the platform ids left out."""
    out = []
    try:
        with zipfile.ZipFile(j) as z:
            _toml_deps(z, out)
            for n in z.namelist():
                if n.startswith("META-INF/jarjar/") and n.endswith(".jar"):
                    try:
                        with zipfile.ZipFile(io.BytesIO(z.read(n))) as inner:
                            _toml_deps(inner, out)
                    except Exception:
                        pass
    except Exception:
        pass
    return out


def native_by_id(mid, ndir):
    """The native NeoForge 1.21.1 build that provides mod id mid: the Modrinth project whose slug is the id, else a search hit; a jar counts only when its
    neoforge.mods.toml declares mid. Answers (also "none") are cached in <ndir>/by-id.json."""
    cfile = ndir / "by-id.json"
    cache = json.loads(cfile.read_text()) if cfile.exists() else {}
    if mid in cache:
        hit = cache[mid]
        return native_jar(hit, ndir) if hit else None   # also a jar stored under the project id (tCkE8p2N__Placebo-...), which a slug glob misses
    cands = [mid, mid.replace("_", "-")]
    q = urllib.parse.urlencode({"query": mid.replace("_", " "), "limit": 8, "facets": json.dumps([["project_type:mod"], ["versions:1.21.1"], ["categories:neoforge"]])})
    raw = http("%s/search?%s" % (API, q))
    for h in (json.loads(raw).get("hits", []) if raw else []):
        cands.append(h["slug"])
    found = None
    for slug in dict.fromkeys(cands):
        j = native_jar(slug, ndir)
        if j and mid in native_ids(j):
            found = (slug, j)
            break
    cache[mid] = found[0] if found else ""
    cfile.write_text(json.dumps(cache, indent=0, sort_keys=True))
    return found[1] if found else None


LIBS_KEY = pathlib.Path("<libraries.tsv natives>")   # pseudo entry of native_of: the library natives, whose own dependencies need resolving too


def resolve_native_deps(native_of, lib_natives, index, ndir):
    """A native 1.21.1 mod needs its required dependencies, and every optional one that is present, as native 1.21.1 builds in range (a 1.20.1 copy of the
    dependency never satisfies its version range): add the native build of each (and run the 1.20.1 jar that provided that id as its native build);
    a native mod whose dependency has no native build runs translated instead. Changes native_of in place."""
    blocked = set()
    for _ in range(20):
        changed = False
        provided = set()
        for j in list(lib_natives) + [j for nl in native_of.values() for j in nl]:
            provided |= native_ids(j)
        translated = {}
        for q, i in index.items():
            if q not in native_of:
                for mid in i["ids"]:
                    translated[mid] = q
        for p in sorted(native_of, key=lambda x: x.name):
            nl = native_of[p]
            bad = None
            for j in list(nl):
                for d, req in native_deps(j):
                    if d in provided or (not req and d not in translated):
                        continue
                    nj = None if d in blocked else native_by_id(d, ndir)
                    if nj is None:
                        if p == LIBS_KEY:   # one library's missing dependency must not stop resolving the others' (MezzConfig for JEI, owo...)
                            print("  native library set needs %s, which has no native 1.21.1 build" % d, flush=True)
                            blocked.add(d)
                            continue
                        bad = d
                        break
                    nl.append(nj)
                    provided |= native_ids(nj)
                    if d in translated and translated[d] not in native_of:
                        native_of[translated[d]] = [nj]
                    changed = True
                if bad:
                    break
            if bad and p == LIBS_KEY:   # the libraries of libraries.tsv stay native whatever happens; the start shows the missing dependency
                print("  native library set needs %s, which has no native 1.21.1 build" % bad, flush=True)
                blocked.add(bad)
                continue
            if bad:
                print("  native build of %s needs %s, which has no native 1.21.1 build: runs translated" % (p.name, bad), flush=True)
                blocked |= native_ids(nl[0]) if nl else set()
                del native_of[p]
                changed = True
                break
        if not changed:
            return


def setup(run_dir, jars, natives, port):
    shutil.rmtree(run_dir, ignore_errors=True)
    (run_dir / "mods").mkdir(parents=True)
    for j in jars:  # like a player's mods folder: the 1.20.1 jars and the native 1.21.1 ones side by side (jars NeoForge itself accepts are found only there)
        shutil.copy2(j, run_dir / "mods" / j.name)
    have = set()
    for j in natives:   # the same native mod can come in twice (as a library by slug and as another native's dependency by project id): keep one
        with zipfile.ZipFile(j) as z:
            ids = frozenset(_toml_ids(z))
        if ids and ids <= have:
            continue
        have |= ids
        shutil.copy2(j, run_dir / "mods" / j.name)
    (run_dir / "eula.txt").write_text("eula=true\n")
    (run_dir / "server.properties").write_text(
        "server-port=%d\nquery.port=%d\nonline-mode=false\nlevel-seed=1710\nlevel-type=minecraft\\:normal\nview-distance=3\nsimulation-distance=3\n"
        "max-tick-time=-1\nenable-rcon=false\nspawn-protection=0\nenforce-secure-profile=false\n" % (port, port))
    if PACK_FILES[0]:   # --pack-files: the pack's own config/, defaultconfigs/, kubejs/ ... as a player's instance ships them (copied, never changed at the source)
        for d in sorted(pathlib.Path(PACK_FILES[0]).iterdir()):
            if d.is_dir():
                shutil.copytree(d, run_dir / d.name, dirs_exist_ok=True)


# ---------------------------------------------------------------- log parsing
def failed_mods(text):
    """{mod id: cause} from FML's "Loading errors encountered:" block (cause = the error line plus the first exception line under it)."""
    out = {}
    lines = text.splitlines()
    for i, line in enumerate(lines):
        if "Loading errors encountered:" not in line:
            continue
        for j in range(i + 1, len(lines)):
            hit = re.match(r"^\t- (.*)$", lines[j])
            if not hit:
                # each error ends with a tab-only line; the block ends at a line that is not indented (or the stack trace)
                if not lines[j].startswith("\t") or lines[j].startswith("\tat "):
                    break
                continue
            msg = hit.group(1)
            ident = re.search(r"\(([\w.\-]+)\) has failed to load correctly", msg) or re.search(r"\(([\w.\-]+)\) encountered an error", msg)
            # "Mod X requires Y", "Mod X only supports Y 1.2 or above", "Mod X is incompatible with Y": X is the mod that cannot start
            req = re.match(r"Mod (\S+) (?:requires|only supports|is incompatible with) ", msg)
            # "File <absolute path>.jar is for Minecraft Forge ...": FML refused a jar the layer did not take; key it by the jar's file name
            # (no local path in keys or causes), the caller maps it back to the jar
            refused = re.match(r"File (.+?\.jar) (.*)$", msg)
            if refused:
                name = re.split(r"[\\/]", refused.group(1))[-1]
                key, cause = "jar:" + name, name + " " + refused.group(2)
            else:
                key = ident.group(1) if ident else (req.group(1) if req else msg[:60])
                cause = msg
            if j + 1 < len(lines) and lines[j + 1].startswith("\t  "):
                cause += " :: " + lines[j + 1].strip()
            out.setdefault(key, cause[:400])
        break
    return out


def contained_mods(text):
    """{mod id: cause} of mods whose load-phase handler threw but was contained by LoadGuard1201 (the start goes on: one start reports every such mod)."""
    out = {}
    lines = text.splitlines()
    for i, line in enumerate(lines):
        m = re.search(r"Mod (\S+) threw in its (\S+) handler; the failure is contained", line)
        if m and m.group(1) not in out:
            exc = next((l.strip() for l in lines[i + 1:i + 4] if l and not l.startswith("\tat ")), "")
            out[m.group(1)] = ("%s handler threw (contained): %s" % (m.group(2), exc))[:400]
    return out


HOST_FRAME = {"minecraft", "neoforge", "legacyconnector", "fml_loader", "fml_core", "neoforgespi", "java"}


def server_start_mod(lines, known_ids):
    """{mod id: cause} of the mod in whose code the exception under "Failed to start the minecraft server" (or, for an exception that escapes the
    server thread while it starts, "Encountered an unexpected exception") runs (first mod frame), else {}."""
    for i, l in enumerate(lines):
        if "Failed to start the minecraft server" not in l and "Encountered an unexpected exception" not in l:
            continue
        for j in range(i + 1, min(i + 120, len(lines))):
            m = re.search(r"TRANSFORMER/([a-z0-9_]+)@", lines[j])
            if m and m.group(1) in known_ids and m.group(1) not in HOST_FRAME:
                exc = [x.strip() for x in lines[i + 1:i + 40] if re.match(r"\s*(Caused by|[\w.$]+(Exception|Error)\b)", x)]
                return {m.group(1): ("server start failed: " + " | ".join(e[:200] for e in exc[:3]) + " || frame " + lines[j].strip()[:140])[:900]}
        return {}
    return {}


def crash_mods(known_ids, *texts):
    """Mods named by a start-killing exception that FML does not list: a mixin that cannot be applied while a class loads, or an exception of a mod's code
    (a soft-linked stand-in executed, a failed world load) that stops the server. {mod id: cause}; the mod is the one named by the mixin message
    ("from mod X") or, else, the first stack frame in a mod's own class (TRANSFORMER/<modid>@version/...)."""
    out = {}
    for text in texts:
        lines = text.splitlines()
        # a failed datapack load names its mod in its own exception (a class "is in module X@", or a mod frame); the mixin warnings earlier in the log
        # are not its cause
        for i, l in enumerate(lines):
            if "Failed to load datapacks, can't proceed" not in l:
                continue
            block = lines[i + 1:i + 120]
            exc = [x.strip() for x in block if re.match(r"\s*(Caused by|[\w.$]+(Exception|Error)\b)", x)]
            for x in block:
                m = re.search(r"is in module ([a-z0-9_]+)@", x) or re.search(r"TRANSFORMER/([a-z0-9_]+)@", x)
                if m and m.group(1) in known_ids and m.group(1) not in HOST_FRAME:
                    return {m.group(1): ("datapack load failed: " + " | ".join(e[:200] for e in exc[:3]))[:900]}
            return {}
        # a server-start exception whose trace runs in a mod's code names that mod alone: the mixin warnings of the log did not stop the start
        started = server_start_mod(lines, known_ids)
        if started:
            return started
        for i, l in enumerate(lines):
            m = re.search(r"from mod (\S+)", l)
            if m and m.group(1) in known_ids and ("Attach error" in l or "Mixin" in l or "mixin" in l):
                chain = [x.strip() for x in lines[max(0, i - 40):i + 14] if re.match(r"\s*(Caused by|Exception in thread)", x)]
                out.setdefault(m.group(1), ("mixin crash: " + l.strip()[:260] + " || " + " | ".join(c[:160] for c in chain[-3:]))[:900])
        for i, l in enumerate(lines):
            if "Failed to start the minecraft server" in l or "Exception in thread" in l or "Encountered an unexpected exception" in l:
                for j in range(i + 1, min(i + 120, len(lines))):
                    m = re.search(r"TRANSFORMER/([a-z0-9_]+)@", lines[j])
                    if m and m.group(1) in known_ids and m.group(1) not in HOST_FRAME:
                        exc = [x.strip() for x in lines[i + 1:i + 40] if re.match(r"\s*(Caused by|[\w.$]+(Exception|Error)\b)", x)]
                        out.setdefault(m.group(1), ("server start failed: " + " | ".join(e[:200] for e in exc[:3]) + " || frame " + lines[j].strip()[:140])[:900])
                        break
                break
    return out


def phase_of(text):
    hit = None
    for m in re.finditer(r"Failed to wait for future ([\w ]+), (\d+) errors? found", text):
        hit = m.group(1)
    if hit:
        return hit
    return "pre-loading" if "Error during pre-loading phase" in text else "start"


CLIENT_ON_SERVER = re.compile(r"Attempted to load class (?:net/minecraft/client/|net/minecraftforge/client/|net/neoforged/neoforge/client/|com/mojang/blaze3d/)\S* "
                              r"for invalid dist DEDICATED_SERVER")


def client_only(rd, mod_id, cause):
    """Whether a failed mod is a client-only mod: the server refused a client class while FML constructed the mod's own class or registered its event
    handlers (the crash report's stack for that mod reaches FMLModContainer.constructMod or EventBus.register with no frame of the layer before it). A Forge
    1.20.1 dedicated server fails the same way (the JVM verifier and the event bus load those classes there too)."""
    if not CLIENT_ON_SERVER.search(cause or ""):
        return False
    reports = sorted((rd / "crash-reports").glob("*.txt"), key=lambda q: q.stat().st_mtime, reverse=True)
    for c in reports[:1]:
        t = c.read_text(encoding="utf-8", errors="replace")
        i = t.find("-- Mod loading issue for: %s --" % mod_id)
        if i < 0:
            return False
        j = t.find("-- Mod loading issue for:", i + 1)
        block = t[i:j if j > 0 else len(t)]
        ends = [k for k in (block.find("FMLModContainer.constructMod"), block.find("EventBus.register")) if k > 0]
        if not ends:
            return False
        frames = [l for l in block[:min(ends)].splitlines() if l.strip().startswith("at ")]
        return not any("legacyconnector" in l for l in frames)
    return False


def trace_for(text, mod_id):
    """First lines of the exception chain of a failed mod (exception, Caused by, first frames) from the log text."""
    lines = text.splitlines()
    for i, l in enumerate(lines):
        if re.search(r"\(%s\) (has failed to load|encountered an error)" % re.escape(mod_id), l) or ("failed during" in l and mod_id in l):
            seg = lines[i + 1:i + 60]
            keep = [s.strip() for s in seg if re.match(r"\s*(Caused by|[\w.$]+(Exception|Error)\b|at )", s)]
            return " | ".join(keep[:6])[:700]
    return ""


def content_counts(text):
    out = {}
    for m in re.finditer(r"^\s+([\w.\-]+): (\d+) blocks, (\d+) items, (\d+) entities, (\d+) block entity types", text, re.M):
        out[m.group(1)] = [int(m.group(i)) for i in range(2, 6)]
    return out


WARN = [
    ("mixin-skipped", re.compile(r"skipp(ed|ing) (\d+ )?mixin|mixin .* (dropped|skipped)|Mixin1201.*(drop|skip)", re.I)),
    ("soft-link", re.compile(r"soft[- ]link", re.I)),
    ("data-error", re.compile(r"Couldn't parse data file|Failed to load recipe|Parsing error loading recipe|loot table.*(error|invalid)", re.I)),
    ("mixin-error", re.compile(r"InvalidMixinException|MixinApplyError|Mixin apply failed|Critical injection failure", re.I)),
]


def warn_counts(text):
    out = {}
    for l in text.splitlines():
        if "/ERROR]" not in l and "/WARN]" not in l and "/FATAL]" not in l:
            continue
        for k, rx in WARN:
            if rx.search(l):
                out[k] = out.get(k, 0) + 1
    return out


def report_blocks(path):
    """{jar name: {unresolved: n, notes: [...]}} from logs/legacyconnector-report.txt (one block per jar: header line, indented notes) plus the per-mod
    'Runtime problems' lines at the end."""
    out = {}
    if not path.exists():
        return out
    cur = None
    tail = []
    for l in path.read_text(encoding="utf-8", errors="replace").splitlines():
        if l and not l[0].isspace() and ".jar" in l and "[" in l:
            cur = out.setdefault(l.split("  [")[0].strip(), {"unresolved": 0, "notes": []})
        elif l.startswith("Runtime problems"):
            cur = None
            tail = []
        elif cur is not None and l.strip():
            m = re.search(r"(\d+) unresolved link", l)
            if m:
                cur["unresolved"] = int(m.group(1))
            if re.search(r"skipp|drop|fail|unresolved|stand-in|degrad", l, re.I):
                cur["notes"].append(l.strip()[:300])
        elif cur is None and l.strip().startswith(("problem", "census")) is False and l.strip():
            tail.append(l.strip()[:300])
    out["__runtime__"] = tail[:200]
    return out


def crash_cause(text):
    """The exception that stopped a start, or None: the entry under "Loading errors encountered" (mod loading), else the innermost "Caused by" of the
    trace logged when the server failed to start (a crash while the world or its data load, after mod loading: no FATAL line names it)."""
    lines = text.splitlines()
    for i, l in enumerate(lines):
        if "Loading errors encountered" in l:
            parts = [x.strip() for x in lines[i + 1:i + 4] if x.strip() and not x.strip().startswith("at ")]
            if parts:
                return " :: ".join(parts[:2])[:400]
    packs = next((i for i, l in enumerate(lines) if "Failed to load datapacks" in l), None)
    if packs is not None:   # a data pack listener threw: the server logs the event error first, then gives up without a FATAL line
        err = next((i for i, l in enumerate(lines[:packs]) if "/ERROR]" in l and "Exception caught during firing event" in l), None)
        if err is None:
            return lines[packs].strip()[:400]
        causes = [l.strip() for l in lines[err:packs] if l.strip().startswith("Caused by:")]
        return (causes[-1] if causes else lines[err].split("Exception caught during firing event:", 1)[-1].strip())[:400]
    stop = next((i for i, l in enumerate(lines) if "Failed to start the minecraft server" in l or "Exception stopping the server" in l), None)
    if stop is None:
        return None
    causes = [l.strip() for l in lines[stop:] if l.strip().startswith("Caused by:")]
    if causes:
        return causes[-1][:400]
    first = next((l.strip() for l in lines[stop + 1:stop + 3] if l.strip() and not l.strip().startswith("at ")), "")
    return first[:400] or None


def diagnose(text, glog):
    if "FAILED TO BIND TO PORT" in text:
        return "port in use"
    ml = re.search(r"Missing language (\S+) version \S+ wanted by (\S+)", text)
    if ml:
        return "missing language provider %s wanted by %s" % (ml.group(1), ml.group(2))
    for l in glog.splitlines():
        if re.match(r"> Task \S+ FAILED", l) or l.startswith("FAILURE: Build failed"):
            return "gradle: " + l[:200]
    if not text:
        return "no server log"
    fatal = [l for l in text.splitlines() if "/FATAL]" in l or "Encountered an unexpected exception" in l or "Exception in thread" in l]
    if fatal:
        return fatal[0][:300]
    if "Done (" not in text:
        crash = crash_cause(text)
        return ("crashed before Done: " + crash) if crash else "server never printed Done"
    return ""


# ---------------------------------------------------------------- main
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("dirs", nargs="+")
    ap.add_argument("--batch", type=int, default=1)
    ap.add_argument("--only", default="")
    ap.add_argument("--out", default=str(ROOT / "build/devtools/c1201"))
    ap.add_argument("--autostop", type=int, default=60)
    ap.add_argument("--timeout", type=int, default=600)
    ap.add_argument("--native-dir", default="")
    ap.add_argument("--limit", type=int, default=0)
    ap.add_argument("--baseline", default="", help="TSV of jar names that must load (tools/dev/1201-corpus-baseline.tsv); after the run, prints every one that does not; --write-baseline rewrites it from the results")
    ap.add_argument("--write-baseline", action="store_true")
    ap.add_argument("--include-native", action="store_true", help="also run mods that have a NeoForge 1.21.1 build (default: they are recorded as status native and left out: the maintainer scope is mods without one; Modrinth lookup cached in tools/compat/native-modrinth.tsv)")
    ap.add_argument("--native-builds", action="store_true", help="a mod of the set with an official NeoForge 1.21.1 build (by jar sha1, as for --include-native) runs as that build, downloaded from Modrinth into --native-dir with its required dependencies (logged in <native-dir>/downloads.tsv), where another mod depends on it")
    ap.add_argument("--originals", action="store_true", help="only the jars of the jar dirs, as they are (a pack's own jars): no native 1.21.1 build of a libraries.tsv library or mod of the set is swapped in (a native language provider still is), and a mod with an official 1.21.1 build is tested too (implies --include-native; with --pack, no --native-builds)")
    ap.add_argument("--with", dest="with_dirs", action="append", default=[], help="a folder of 1.21.1 jars every start carries as they are, in mods/ (the standard test-only jars: performance mods, C2ME); repeatable")
    ap.add_argument("--pack", action="store_true", help="whole-pack mode (implies --native-builds): every start also carries the native builds of all native mods of the set; with a large --batch this is one start of the whole pack, failed mods dropped per iteration")
    ap.add_argument("--shard", default="", help="i/n: measure only every n-th seed starting at i (0-based), so n runners in n worktrees share one corpus")
    ap.add_argument("--skip-done", action="store_true", help="skip seed mods already in <out>/results.json")
    ap.add_argument("--redo", default="", help="with --skip-done: statuses to measure again (e.g. fails,stuck after a fix); other results are kept")
    ap.add_argument("--carry-client-only", action="store_true", help="seeds the previous run of this --out folder found client-only (results.json) "
                    "are recorded as client-only again without a start, so the first start goes straight to registration; leave it off to recheck "
                    "which mods are client-only (after changes to client-class detection)")
    ap.add_argument("--port", type=int, default=0, help="server port of every start (default: VERIFY_PORT_BASE+1 when set, else a random free one)")
    ap.add_argument("--shared-cache", default=os.environ.get("LEGACYCONNECTOR_SHARED_CACHE") or os.path.join(tempfile.gettempdir(), "legacyconnector-corpus-cache"),
                    help="translation cache shared by all starts and shards (default: legacyconnector-corpus-cache in the temp folder; 'off' disables)")
    ap.add_argument("--gradle-per-start", action="store_true", help="start each server through Gradle (runServerSubTest) instead of one writeServerSubTestLaunch per runner")
    ap.add_argument("--pack-files", default="", help="a folder whose sub-folders (a pack's config/, defaultconfigs/, kubejs/ ...) every start gets in its game directory, as the pack ships them")
    ap.add_argument("--min-free-gb", type=float, default=float(os.environ.get("CORPUS_MIN_FREE_GB", "0")), help="wait before each start until this much physical memory is free (shared machines)")
    a = ap.parse_args()
    PORT[0] = a.port or (int(os.environ["VERIFY_PORT_BASE"]) + 1 if os.environ.get("VERIFY_PORT_BASE") else 0)
    MIN_FREE_GB[0] = a.min_free_gb
    PACK_FILES[0] = str(pathlib.Path(a.pack_files).resolve()) if a.pack_files else ""
    SHARED_CACHE[0] = "" if a.shared_cache == "off" else str(pathlib.Path(a.shared_cache).resolve())
    if SHARED_CACHE[0]:
        os.makedirs(SHARED_CACHE[0], exist_ok=True)
    if not a.gradle_per_start:
        penv = dict(os.environ)
        if SHARED_CACHE[0]:
            penv["LEGACYCONNECTOR_SHARED_CACHE"] = SHARED_CACHE[0]  # build.gradle turns it into -Dlegacyconnector.sharedCache in the launch file
        DIRECT[0] = prepare_direct(a.autostop, penv)
    out = pathlib.Path(a.out)
    (out / "logs").mkdir(parents=True, exist_ok=True)
    ndir = pathlib.Path(a.native_dir) if a.native_dir else pathlib.Path(a.dirs[0]).resolve().parent / "test-mods-1201-native"
    libs = load_libs()
    extra_jars = [j.resolve() for d in a.with_dirs for j in sorted(pathlib.Path(d).glob("*.jar"))]
    if a.originals:   # the pack's own jars only: every library runs translated (a native language provider, Kotlin for Forge, is added beside them)
        libs = {}
        a.include_native = True

    index = {}
    for d in a.dirs:
        for p in sorted(pathlib.Path(d).resolve().rglob("*.jar")):
            n = p.name.lower()
            if "fabric" in n and "forge" not in n:
                continue
            info = jar_info(p)
            if info and info["ids"]:
                index[p] = info
    # libraries a jar uses without declaring them (see implicit_deps): the libraries.tsv libraries and every jar of the set another jar declares
    # (Allthemodium uses GeckoLib 3 without naming it: a bisected half without a seed that declares it lost the library)
    lib_pk = lib_packages(ndir, libs)
    lib_pk.update(pack_library_packages(index, libs))
    icache_file = out / "implicit-deps-v2.json"
    icache = json.loads(icache_file.read_text()) if icache_file.exists() else {}
    for p, i in index.items():
        # classes naming a library the jar declares optional are its integration with it (Mekanism's CraftTweaker support), not a need of it
        i["impl"] = implicit_deps(p, i["ids"], lib_pk, icache) - i["ids"] - i.get("opt", set()) - i["deps"]
        i["deps"] |= i["impl"]
    icache_file.write_text(json.dumps(icache, indent=0, sort_keys=True))
    by_id = {}
    for p, i in index.items():
        for mid in i["ids"]:
            if mid not in by_id or vkey(i["version"]) > vkey(index[by_id[mid]]["version"]):
                by_id[mid] = p
    used_as_dep = set()
    for i in index.values():
        used_as_dep |= i["deps"]
    resfile = out / "results.json"
    results = json.loads(resfile.read_text()) if resfile.exists() else {}

    no_lib = set()   # libraries.tsv ids whose native build broke a translated dependent (the fallback): the set's own jar runs translated

    def add_native(d, natives):
        """The native build of library d and, through its own required libraries, theirs; False when d has none (or it fell back to translated)."""
        nj = native_jar(libs.get(d) or LANG_NATIVES[d], ndir) if (d in libs or d in LANG_NATIVES) and d not in no_lib else None
        if not nj:
            return False
        if nj not in natives:
            natives[nj] = 1
            for nd in sorted(native_deps(nj)):
                add_native(nd, natives)  # one it cannot find is left to the start to report: the seed is not "missing-dep" for it
        return True

    def closure(seed):
        jars, natives, missing, todo = {}, {}, [], [seed]
        while todo:
            p = todo.pop()
            if p in jars:
                continue
            jars[p] = 1
            for d in index[p]["deps"]:
                if a.pack and d in index[p].get("impl", ()) and d not in by_id:
                    continue   # --pack: a library only found in the jar's classes (an integration, guarded by a mod check) comes only from the pack
                if add_native(d, natives):
                    pass
                elif d in by_id and by_id[d] in native_of:   # --native-builds: a mod of the set with an official 1.21.1 build runs as that build
                    natives.update(dict.fromkeys(native_of[by_id[d]]))
                elif d in by_id:
                    todo.append(by_id[d])
                else:
                    missing.append(d)
        if a.pack:   # --pack: every start carries every native build of the set, so a start looks like the whole pack
            for nl in native_of.values():
                natives.update(dict.fromkeys(nl))
        natives.update(dict.fromkeys(extra_jars))   # --with: the test-only 1.21.1 jars, in every start
        return list(jars), list(natives), missing

    if a.only:
        fr = [f.lower() for f in a.only.split(",")]
        seeds = [p for p in index if any(f in p.name.lower() for f in fr)]
    else:
        seeds = [p for p, i in index.items() if not (i["ids"] <= used_as_dep)]
    if a.shard:   # before --skip-done: each shard's results file holds only its own seeds, so slicing what is left over would mix the shards
        i, n = (int(x) for x in a.shard.split("/"))
        seeds = sorted(seeds, key=lambda p: p.name)[i::n]
    redo = {s.strip() for s in a.redo.split(",") if s.strip()}
    seeds = [p for p in seeds if not (a.skip_done and p.name in results and results[p.name].get("status") not in redo)]
    pending_notes = {}
    native_of = {}   # --native-builds: 1.20.1 jar -> its native 1.21.1 build (+ that build's required dependencies)
    if a.pack and not a.originals:
        a.native_builds = True
    if a.native_builds:   # every jar of the set, libraries of other jars included (a library with an official 1.21.1 build runs as that build)
        import sys
        sys.path.insert(0, str(ROOT / "tools/compat"))
        import native_lookup
        nlook = native_lookup.Lookup(online=True)
        for p in sorted(index, key=lambda q: q.name):
            if any(i in libs for i in index[p]["ids"]):
                continue   # libraries.tsv already names the native build
            row = nlook(p, sorted(index[p]["ids"])[0])
            if row and row.get("native") and native_lookup.sha1(p) in nlook.rows:
                nl = native_closure(row["slug"], ndir)
                if nl and not (index[p]["ids"] & native_ids(nl[0])):
                    # the project's 1.21.1 build is another library now (GeckoLib 3, mod id geckolib3 in software.bernie.geckolib3, became GeckoLib 4,
                    # geckolib): it cannot serve the mods built for this one, which keeps running translated beside it
                    print("  native build of %s declares none of its mod ids %s (%s): runs translated" % (p.name, sorted(index[p]["ids"]), nl[0].name), flush=True)
                elif nl:
                    native_of[p] = nl
                else:
                    print("  no startable native build of %s (%s): runs translated" % (p.name, row["slug"]), flush=True)
        nlook.save()
        # a native build whose packages lack classes other jars of the set use (Balm 4's BalmBlockEntity, Moonlight's PlatformHelper, Create 0.5's
        # AllInteractionBehaviours$BehaviourProvider) cannot serve them: the set's own jar runs translated from the first start
        renames, handled = lib_class_renames()
        checked = set()

        def precheck_mods():
            """Drops the natives (not yet checked) that lack classes their users need; whether any went."""
            dropped = False
            for p in sorted([q for q in native_of if q != LIBS_KEY and q not in checked], key=lambda q: q.name):
                checked.add(p)
                # optional dependents count: their integration runs when the library is present (Supplementaries' Quark compat on Quark 4)
                users = [u for u, i in index.items() if u != p and ((i["deps"] | i.get("opt", set())) & index[p]["ids"])]
                miss = missing_in_native(p, native_of[p], users, renames, handled) if users else {}
                if miss:
                    u0 = sorted(miss)[0]
                    native_of.pop(p)
                    dropped = True
                    pending_notes[p.name] = "native 1.21.1 build lacks classes %s uses (e.g. %s): runs translated" % (u0, miss[u0][0])
                    print("  native build of %s lacks %d classes %d jars of the set use (e.g. %s in %s): runs translated"
                          % (p.name, len({c for v in miss.values() for c in v}), len(miss), miss[u0][0], u0), flush=True)
            return dropped

        precheck_mods()
        lib_natives = [j for j in (native_jar(sl, ndir) for sl in sorted(set(needed_libs(libs, index, a.pack).values()))) if j]
        # the same for a libraries.tsv library the set carries as a jar of its own (Balm 4 of a 1.19.2 pack): classes its users need that neither the
        # native build nor a bridge row provides make it a fallback library from the first start
        for d in sorted(needed_libs(libs, index, a.pack)):
            own = [q for q, i in index.items() if d in i["ids"]]
            nat = [j for j in lib_natives if d in native_ids(j)]
            if not own or not nat or d in no_lib:
                continue
            users = [u for u, i in index.items() if u != own[0] and (d in i["deps"] or d in i.get("opt", ()))]
            miss = missing_in_native(own[0], nat, users, renames, handled) if users else {}
            if miss:
                u0 = sorted(miss)[0]
                no_lib.add(d)
                lib_natives = [j for j in lib_natives if d not in native_ids(j)]
                pending_notes[own[0].name] = "native 1.21.1 build lacks classes %s uses (e.g. %s): runs translated" % (u0, miss[u0][0])
                print("  native library %s lacks %d classes %d jars of the set use (e.g. %s in %s): the pack's %s runs translated"
                      % (d, len({c for v in miss.values() for c in v}), len(miss), miss[u0][0], u0, own[0].name), flush=True)
        native_of[LIBS_KEY] = list(lib_natives)
        resolve_native_deps(native_of, [], index, ndir)
        settle_natives(native_of, index, libs, no_lib, ndir)
        # natives the dependency resolution brought in (CC:Tweaked as what another native needs) get the same check
        for _ in range(10):
            if not precheck_mods():
                break
            settle_natives(native_of, index, libs, no_lib, ndir)
        print("native builds used: %d jars" % (len(native_of) - 1), flush=True)
    if not a.include_native:
        import sys
        sys.path.insert(0, str(ROOT / "tools/compat"))
        import native_lookup
        look = native_lookup.Lookup(online=True)
        unclear = {}
        rest = []
        for p in seeds:
            row = look(p, sorted(index[p]["ids"])[0])
            # official builds only: a row keyed by the jar's sha1 is the SAME Modrinth project that published the 1.20.1 jar; a row matched by mod id alone may be a
            # third-party port or fork, so such a mod stays in scope ("native build unclear")
            by_hash = native_lookup.sha1(p) in look.rows
            if row and row.get("native") and not by_hash:
                unclear[p.name] = row["slug"]
            if row and row.get("native") and by_hash and (p in native_of or not a.native_builds):
                results[p.name] = {"status": "native", "jar": p.name, "ids": sorted(index[p]["ids"]), "cause": "an official NeoForge 1.21.1 build exists: install it (https://modrinth.com/mod/%s, %s)" % (row["slug"], row.get("version", "")), "slug": row["slug"], "project": row["project"]}
            else:
                rest.append(p)
        look.save()
        resfile.write_text(json.dumps(results, indent=1))
        for n, slug in unclear.items():
            pending_notes[n] = "native build unclear: a 1.21.1 build of '%s' exists on Modrinth, matched by mod id only (may be a third-party port)" % slug
        print("official native 1.21.1 build exists (not measured): %d" % (len(seeds) - len(rest)), flush=True)
        seeds = rest
    if a.limit:
        seeds = seeds[:a.limit]
    carried = {}
    # client-only seeds as each start finds them (jar, mod id, cause): what --carry-client-only reads, also after a run stopped part-way
    cofile = out / "client-only.tsv"

    def remember_client_only(jar, mod, cause):
        rows = {}
        if cofile.exists():
            for line in cofile.read_text(encoding="utf-8").splitlines():
                if line and not line.startswith("#"):
                    rows[line.split("\t")[0]] = line
        rows[jar] = "\t".join((jar, mod, " ".join(cause.split())))
        cofile.write_text("# client-only seeds of the runs into this folder (corpus_run_1201.py --carry-client-only)\n" + "".join(r + "\n" for _, r in sorted(rows.items())),
                          encoding="utf-8")

    if a.carry_client_only:
        # the previous run's client-only seeds (a dedicated server refuses them while FML constructs them): kept out of this run's starts,
        # recorded with the previous cause; only this run's output folder holds them, never the pack
        known = {}
        if cofile.exists():
            for line in cofile.read_text(encoding="utf-8").splitlines():
                parts = line.split("\t")
                if len(parts) >= 3 and not line.startswith("#"):
                    known[parts[0]] = {"status": "client-only", "mod": parts[1], "cause": parts[2]}
        for p in seeds:
            r = known.get(p.name) or results.get(p.name)
            if r and r.get("status") == "client-only":
                cause = r.get("cause", "")
                if not cause.startswith("carried from the previous run"):
                    cause = "carried from the previous run (not started): " + cause
                carried[p] = dict(r, cause=cause)
                print("  client-only, carried from the previous run (not started on this server): %s (%s)" % (r.get("mod", p.name), cause[:140]), flush=True)
        seeds = [p for p in seeds if p not in carried]
    print("seeds: %d (of %d jars)" % (len(seeds), len(index)), flush=True)

    counter = [0]
    skipped_natives = set()   # mod ids of natives / library copies that failed by themselves (see measure)
    all_native_ids = set()
    for nl in native_of.values():
        for j in nl:
            all_native_ids |= native_ids(j)

    def merge(rec):
        for s, r in rec.items():
            r["jar"] = s.name
            if s.name in pending_notes:
                r["nativeUnclear"] = pending_notes[s.name]
            r["ids"] = sorted(index[s]["ids"])
            results[s.name] = r
        resfile.write_text(json.dumps(results, indent=1))

    if carried:
        merge(carried)

    def measure(batch):
        rec, info = {}, {}
        for s in batch:
            info[s] = closure(s)
            if info[s][2]:
                rec[s] = {"status": "missing-dep", "cause": "needs " + ", ".join(sorted(set(info[s][2])))}
        live = [s for s in batch if s not in rec]
        for it in range(40):
            if not live:
                break
            jars, natives = {}, {}
            for s in live:
                jars.update(dict.fromkeys(info[s][0]))
                natives.update(dict.fromkeys(info[s][1]))
            if skipped_natives:   # natives (or library copies) that failed on their own in an earlier start of this run: left out from here on, and the
                # natives that require one of them (FML would stop on the missing dependency)
                keep = {j: 1 for j in natives if not (native_ids(j) & skipped_natives)}
                while True:
                    gone = set(skipped_natives)
                    for j in natives:
                        if j not in keep:
                            gone |= native_ids(j)
                    drop = [j for j in keep if any(req and d in gone for d, req in native_deps(j))]
                    if not drop:
                        break
                    for j in drop:
                        del keep[j]
                natives = keep
            if a.pack:   # the pack's own 1.20.1 copies of the libraries.tsv libraries, as in a player's mods folder: the layer skips each for its native
                # build or runs it side by side for the translated mods that do not link against that build (not part of any seed's closure: a failure
                # of one is not its dependents' failure)
                jars.update(dict.fromkeys(by_id[d] for d in libs if d in by_id and not (index[by_id[d]]["ids"] & skipped_natives)
                                          and (d + "_l1201") not in skipped_natives))
            if skipped_natives:   # a library copy whose side-by-side unit failed by itself stays out, whichever closure brought it in
                jars = {j: 1 for j in jars if not any((i + "_l1201") in skipped_natives for i in index[j]["ids"])}
            counter[0] += 1
            rd = ROOT / "run-corpus1201" / ("r%d" % counter[0])
            setup(rd, list(jars), list(natives), free_port())
            prev = ROOT / "run-corpus1201" / ("r%d" % (counter[0] - 1)) / "config"
            if a.pack and prev.is_dir():   # a pack's later launches find the configs its first launch wrote (native mods race to create theirs
                shutil.copytree(prev, rd / "config", dirs_exist_ok=True)   # on parallel datapack workers when the folder is empty)
            text, glog, secs = start(rd, a.autostop, a.timeout)
            failed = failed_mods(text)
            if not failed and "Done (" not in text:   # a start that reached Done was not killed by a mixin warning
                failed = crash_mods(set(by_id), glog, text)
            print("  start %d (%d seeds, %d jars, %ds): %d failed %s" % (counter[0], len(live), len(jars), secs, len(failed), ", ".join(sorted(failed))[:120]), flush=True)
            if (rd / "logs/latest.log").exists():
                shutil.copy2(rd / "logs/latest.log", out / "logs" / ("r%d.log" % counter[0]))
            if (rd / "logs/legacyconnector-report.txt").exists():
                shutil.copy2(rd / "logs/legacyconnector-report.txt", out / "logs" / ("r%d.report.txt" % counter[0]))
            if not failed:
                why = "" if "Done (" in text else diagnose(text, glog)
                if why and len(live) > 1:
                    h = len(live) // 2
                    for part in (live[:h], live[h:]):
                        measure(part)
                    live = []
                    break
                counts, w = content_counts(text), warn_counts(text)
                rb = report_blocks(rd / "logs/legacyconnector-report.txt")
                held = contained_mods(text)
                for s in live:
                    mine = [i for i in index[s]["ids"] if i in held]
                    if mine and not why:
                        rec[s] = {"status": "fails", "phase": "contained", "cause": held[mine[0]], "trace": trace_for(text, mine[0]), "iteration": it + 1, "mod": mine[0]}
                        continue
                    # FML skipped the jar itself ("Skipping jar ... is for Minecraft Forge or an older version"): the layer did not take it as a 1.20.1
                    # mod (an unrecognised mods.toml), so it neither loaded nor failed; it was absent
                    if re.search(r"Skipping jar\. File [^\n]*[\\/]" + re.escape(s.name) + r" ", text):
                        rec[s] = {"status": "skipped", "cause": "not recognised as a 1.20.1 mod: FML skipped the jar", "iteration": it + 1}
                        continue
                    # the layer itself left the jar out (a library conflict, an engine mod...): its own report line says why
                    m = re.search(r"Legacy Connector skipped " + re.escape(s.name) + r": ([^\n]*)", text)
                    if m:
                        rec[s] = {"status": "skipped", "cause": m.group(1).strip()[:300], "iteration": it + 1}
                        continue
                    # a lone seed whose start crashed with an exception failed (stuck = no exception: a hang or a timeout)
                    r = {"status": ("fails" if crash_cause(text) else "stuck") if why else "loads", "iteration": it + 1}
                    if why:
                        r["cause"] = why
                    c = [counts[i] for i in index[s]["ids"] if i in counts]
                    if c:
                        r["content"] = c[0]
                    if w and len(live) == 1:
                        r["warn"] = w
                    b = rb.get(s.name)
                    if b:
                        r["unresolved"] = b["unresolved"]
                        r["notes"] = b["notes"][:8]
                    rec[s] = r
                live = []
                break
            ph = phase_of(text)
            # a native build that this pack cannot start (it needs a newer version of a mod that runs translated here, or a dependency Modrinth does not
            # list): its pack jar runs translated from now on, as a seed of its own (a player keeps the pack's jar when the 1.21.1 build does not fit)
            demote, handled, lib_nat = {}, set(), None
            for mid, cause in failed.items():
                if mid.startswith("jar:"):
                    continue
                # the libraries.tsv natives (LIBS_KEY) stay native whatever happens: a failing one is left out as a lone native, not demoted with the rest
                mods_of = {q: nl for q, nl in native_of.items() if q != LIBS_KEY}
                hit = [q for q, nl in mods_of.items() if mid in native_ids(nl[0])] or [q for q, nl in mods_of.items() if any(mid in native_ids(j) for j in nl)]
                for q in hit:
                    demote[q] = cause
                    handled.add(mid)
                if not hit:
                    # a translated mod that broke on a native library's newer API: the library runs translated, the mod starts again
                    tr = trace_for(text, mid)
                    for q in blamed_natives(tr, mods_of):
                        demote[q] = "its API differs for translated %s: %s" % (mid, cause)
                        handled.add(mid)
                    # the same for a libraries.tsv library the set carries as a jar of its own (Balm, Architectury of a 1.19.2 pack)
                    if lib_nat is None:
                        # only the library builds this set already uses (on disk): blaming never downloads anything
                        # (by mod id: a build is stored under its slug or its project id)
                        lib_nat, on_disk = {}, sorted(ndir.glob("*.jar"))
                        for d in set(libs) | set(LANG_NATIVES):
                            if d in by_id and d not in no_lib:
                                own = [j for j in on_disk if d in native_ids(j)]
                                if own:
                                    lib_nat[d] = own[-1:]
                    # the library's own native build failed (its trace runs in that jar): the set's jar runs translated as well
                    own_fail = [mid] if mid in lib_nat and mid not in no_lib and any(j.name in tr for j in lib_nat[mid]) else []
                    for d in own_fail + [d for d in blamed_natives(tr, {d: v for d, v in lib_nat.items() if d not in no_lib}) if d not in own_fail]:
                        no_lib.add(d)
                        # the library's native leaves the library set as well (in --pack every start carries every list of native_of)
                        if LIBS_KEY in native_of:
                            native_of[LIBS_KEY] = [j for j in native_of[LIBS_KEY] if d not in native_ids(j)]
                        handled.add(mid)
                        demote.setdefault(by_id[d], "its API differs for translated %s: %s" % (mid, cause))
            for q, cause in demote.items():
                native_of.pop(q, None)
                pending_notes[q.name] = "native 1.21.1 build does not start in this pack (%s): runs translated" % " ".join(cause.split())[:200]
                print("    native build of %s rejected (%s): runs translated" % (q.name, " ".join(cause.split())[:100]), flush=True)
            if demote:
                # a demoted jar now runs translated: a native build that needs that mod's native would push it aside
                for q in settle_natives(native_of, index, libs, no_lib, ndir):
                    demote.setdefault(q, "needs a native build of a mod the pack runs translated")
                live = live + [q for q in demote if q not in live]
                for s2 in live:
                    info[s2] = closure(s2)
            newdrop = set()
            by_name = {p.name: p for p in by_id.values()}
            for mid, cause in failed.items():
                jp = by_name.get(mid[4:]) if mid.startswith("jar:") else by_id.get(mid)
                base = mid[:-len("_l1201")] if mid.endswith("_l1201") else mid   # the side-by-side copy of a library (SideBySide unit id)
                owners = [s for s in live if jp in info[s][0]] if jp is not None else []
                if not owners and mid not in skipped_natives and (base in all_native_ids or base in libs):
                    # a native build (or a library copy) that is part of no seed failed by itself (a client-only native on this dedicated server): it
                    # is not its dependents' failure; leave it out of the following starts
                    skipped_natives.add(mid)
                    if client_only(rd, mid, cause):
                        # a client mod: a dedicated server of its own version refuses it the same way; only a client test says whether it works
                        print("  client-only, not on this server from here on (needs a client test): %s (%s)" % (mid, cause[:120]), flush=True)
                    else:
                        print("  left out from here on: %s (%s)" % (mid, cause[:160]), flush=True)
                    newdrop.add(None)
                    continue
                if jp is None:
                    continue
                for s in owners:
                    if s in newdrop:
                        continue
                    via = jp != s
                    rec[s] = {"status": "client-only" if client_only(rd, mid, cause) else "fails", "phase": ph,
                              "cause": ("dependency %s: " % mid if via else "") + cause, "trace": trace_for(text, mid), "iteration": it + 1, "mod": mid}
                    if rec[s]["status"] == "client-only":
                        remember_client_only(s.name, mid, rec[s]["cause"])
                    newdrop.add(s)
            if not newdrop:
                if len(live) > 1:
                    h = len(live) // 2
                    for part in (live[:h], live[h:]):
                        measure(part)
                    live = []
                    break
                rec[live[0]] = {"status": "fails" if crash_cause(text) else "stuck", "phase": ph,
                                "cause": diagnose(text, glog) or "; ".join(failed.values())[:300]}
                live = []
                break
            newdrop.discard(None)
            live = [s for s in live if s not in newdrop]
        for s in live:  # iteration limit reached: not measured, a later --skip-done run takes them
            print("  not measured (iteration limit): " + s.name, flush=True)
        merge(rec)

    for i in range(0, len(seeds), a.batch):
        b = seeds[i:i + a.batch]
        print("batch %d-%d of %d: %s" % (i + 1, i + len(b), len(seeds), ", ".join(p.name[:24] for p in b[:4])), flush=True)
        measure(b)
    st = {}
    for r in results.values():
        st[r["status"]] = st.get(r["status"], 0) + 1
    print("done:", st)
    if a.baseline:
        bp = pathlib.Path(a.baseline)
        if a.write_baseline:
            bp.write_text("# jars that load on the headless server (tools/dev/corpus_run_1201.py --baseline ... --write-baseline); a regression is one of these that no longer loads\n"
                          + "".join(n + "\n" for n, r in sorted(results.items()) if r["status"] == "loads"))
            print("baseline written:", bp)
        elif bp.exists():
            want = [l.strip() for l in bp.read_text().splitlines() if l.strip() and not l.startswith("#")]
            bad = [n for n in want if n in results and results[n]["status"] != "loads"]
            print("baseline: %d jars, %d regressed%s" % (len(want), len(bad), "".join("\n  REGRESSION %s: %s" % (n, results[n].get("cause", "")[:200]) for n in bad)))
            raise SystemExit(1 if bad else 0)


if __name__ == "__main__":
    main()
