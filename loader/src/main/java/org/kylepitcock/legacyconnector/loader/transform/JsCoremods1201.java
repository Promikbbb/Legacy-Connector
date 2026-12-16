package org.kylepitcock.legacyconnector.loader.transform;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Forge 1.20.1 JavaScript coremods ({@code META-INF/coremods.json} and the scripts it lists) on NeoForge 1.21.1's coremod engine. The engine
 * and the script format are the same; the names are not:
 *
 * <ul>
 *   <li>{@code net.minecraftforge.coremod.api.ASMAPI} is {@code net.neoforged.coremod.api.ASMAPI} (the script's first line failed with
 *       ClassNotFoundException before anything else ran);</li>
 *   <li>other Forge classes the script names (target classes, descriptors, {@code Java.type}) follow the bytecode's class renames, dotted
 *       or slashed;</li>
 *   <li>SRG member names ({@code m_46859_}, {@code f_46441_}) are Mojang names, the names the 1.21.1 runtime uses;</li>
 *   <li>{@code mapMethod}/{@code mapField} (SRG to runtime names) are gone with SRG: the name, now Mojang already, is used as is.</li>
 * </ul>
 */
final class JsCoremods1201 {
    /** A Minecraft class inside a descriptor ({@code (Lnet/minecraft/world/item/enchantment/Enchantment;)I}). */
    /** The value of a target's {@code methodDesc} ({@code 'methodDesc': '(I)V'}). */
    private static final Pattern TARGET_DESC = Pattern.compile("methodDesc['\"]?\\s*:\\s*['\"]([^'\"]*)");
    private static final Pattern MC_DESC = Pattern.compile("L(net/minecraft/[A-Za-z0-9_$/]+);");
    private static final Pattern FORGE_CLASS = Pattern.compile("net([./])minecraftforge\\1[A-Za-z0-9_$./]*[A-Za-z0-9_$]");
    private static final Pattern SRG = Pattern.compile("\\b(?:m_\\d+_|f_\\d+_|func_\\d+_[A-Za-z]+_?|field_\\d+_[A-Za-z]+_?)\\b");
    // the whole qualifier: TypeScript-compiled scripts call coremods_1.ASMAPI.mapMethod(...), and replacing only ASMAPI.mapMethod left
    // "coremods_1.(function ...)" behind, a syntax error that stopped the script (and every transformer in it) from loading
    private static final Pattern MAP_CALL = Pattern.compile("(?<![\\w$.])[A-Za-z_$][\\w$]*(?:\\s*\\.\\s*[A-Za-z_$][\\w$]*)*\\s*\\.\\s*map(?:Method|Field)\\s*\\(");

    private JsCoremods1201() {}

    /**
     * Appended to every translated coremod script: a METHOD transformer aimed at a Minecraft class first runs on a copy of the method, and is skipped
     * (logged) when the copy shows the classic break of a coremod written against older vanilla bytecode: a local slot it loads by number and hands
     * straight to its own call holds another type in this version (Twilight Forest 1.19.2's book title hook loaded the book's CompoundTag from slot 2,
     * where 1.21.1 keeps a WrittenBookContent: the VerifyError stopped the vanilla bootstrap of the whole pack). Only a mismatch the method itself
     * proves (every store to the slot has a known, different type) skips a transformer; anything else, or a failing check, runs it as before. The
     * coremod sandbox has no ASM analysis package, hence this narrow check in the script itself.
     */
    static final String GUARD = """

            ;(function () {
              if (typeof initializeCoreMod !== 'function') return;
              var lcOriginal = initializeCoreMod;
              var lcMethodNode = Java.type('org.objectweb.asm.tree.MethodNode');
              var lcArrayList = Java.type('java.util.ArrayList');
              var lcType = Java.type('org.objectweb.asm.Type');
              var lcIdentity = Java.type('java.util.IdentityHashMap');
              function lcLog(text) {
                try { Java.type('net.neoforged.coremod.api.ASMAPI').log('WARN', text); } catch (e) { print(text); }
              }
              function lcIsCall(op) { return op >= 182 && op <= 185; }
              function lcReal(insns, i, step) { while (i >= 0 && i < insns.length && insns[i].getOpcode() < 0) i += step; return i; }
              function lcStored(insns, before, slot) {
                var out = [];
                for (var i = 0; i < insns.length; i++) {
                  var n = insns[i];
                  if (!before.containsKey(n) || n.getOpcode() !== 58 || n['var'] !== slot) continue;
                  var j = lcReal(insns, i - 1, -1);
                  if (j < 0) return [];
                  var p = insns[j], t = null, op = p.getOpcode();
                  if (op === 192) t = p.desc;
                  else if (lcIsCall(op)) { var r = lcType.getReturnType(p.desc); if (r.getSort() === lcType.OBJECT) t = r.getInternalName(); }
                  else if (op === 180 || op === 178) { var f = lcType.getType(p.desc); if (f.getSort() === lcType.OBJECT) t = f.getInternalName(); }
                  if (t === null) return [];
                  if (out.indexOf(t) < 0) out.push(t);
                }
                return out;
              }
              function lcMismatch(m, before) {
                var params = (lcType.getArgumentsAndReturnSizes(m.desc) >> 2) - ((m.access & 8) !== 0 ? 1 : 0);
                var insns = m.instructions.toArray();
                for (var i = 0; i < insns.length; i++) {
                  var n = insns[i];
                  if (before.containsKey(n) || n.getOpcode() !== 25 || n['var'] < params) continue;
                  var j = lcReal(insns, i + 1, 1);
                  if (j >= insns.length || before.containsKey(insns[j]) || !lcIsCall(insns[j].getOpcode())) continue;
                  var args = lcType.getArgumentTypes(insns[j].desc);
                  if (args.length === 0 || args[args.length - 1].getSort() !== lcType.OBJECT) continue;
                  var want = args[args.length - 1].getInternalName();
                  if (want === 'java/lang/Object') continue;
                  var stored = lcStored(insns, before, n['var']);
                  if (stored.length > 0 && stored.indexOf(want) < 0) return 'local slot ' + n['var'] + ' holds ' + stored.join('/') + ' here, the patch passes it as ' + want;
                }
                return null;
              }
              // the layer types a hook may name that have a conversion from the vanilla value (CoremodHookBridges1201.CONVERSIONS): a static hook
              // call with only these gets the vanilla-typed overload the loader added to the hook class
              var lcLayerTypes = [['Lorg/kylepitcock/legacyconnector/v1_20_1/migrate/LegacyEnchantment;', 'Lnet/minecraft/world/item/enchantment/Enchantment;']];
              function lcVanillaDesc(desc) {
                var d = String(desc);
                for (var i = 0; i < lcLayerTypes.length; i++) {
                  if (d.indexOf('[' + lcLayerTypes[i][0]) >= 0) return null;
                  d = d.split(lcLayerTypes[i][0]).join(lcLayerTypes[i][1]);
                }
                return d.indexOf('Lorg/kylepitcock/legacyconnector/') >= 0 ? null : d;
              }
              function lcRedirectable(n) {
                return n.getOpcode() === 184 && String(n.owner).indexOf('org/kylepitcock/legacyconnector/') !== 0 && lcVanillaDesc(n.desc) !== null;
              }
              // a call the patch added that takes or returns one of the layer's own types and cannot be pointed at a vanilla-typed overload: vanilla
              // code never holds those types, so on a Minecraft class the patch cannot be right
              function lcLayerCall(m, before) {
                var insns = m.instructions.toArray();
                for (var i = 0; i < insns.length; i++) {
                  var n = insns[i];
                  if (before.containsKey(n) || !lcIsCall(n.getOpcode())) continue;
                  if (String(n.desc).indexOf('Lorg/kylepitcock/legacyconnector/') >= 0 && !lcRedirectable(n)) return n.owner + '.' + n.name + n.desc;
                }
                return null;
              }
              // the static hook calls the patch added: to the hook's vanilla-typed overload (it converts to the layer types and calls the hook)
              function lcRedirect(m, before) {
                var insns = m.instructions.toArray();
                for (var i = 0; i < insns.length; i++) {
                  var n = insns[i];
                  if (before.containsKey(n) || !lcIsCall(n.getOpcode())) continue;
                  if (String(n.desc).indexOf('Lorg/kylepitcock/legacyconnector/') >= 0 && lcRedirectable(n)) n.desc = lcVanillaDesc(n.desc);
                }
              }
              function lcMark(methods) {
                var before = new lcIdentity();
                for (var k = 0; k < methods.size(); k++) {
                  var list = methods.get(k).instructions.toArray();
                  for (var i = 0; i < list.length; i++) before.put(list[i], true);
                }
                return before;
              }
              // NeoForge's coremod sandbox has no ClassNode: the class guard keeps a snapshot of what a class transformer may change (method copies,
              // the field and interface lists, the access flags), runs the transformer on the class itself and puts the snapshot back when the patch
              // added a call vanilla code cannot make
              function lcRestore(classNode, saved) {
                classNode.access = saved.access;
                classNode.interfaces.clear(); classNode.interfaces.addAll(saved.interfaces);
                classNode.fields.clear(); classNode.fields.addAll(saved.fields);
                classNode.methods.clear(); classNode.methods.addAll(saved.methods);
              }
              function lcClassGuard(key, target, transformer) {
                return function (classNode) {
                  var saved;
                  try {
                    saved = {access: classNode.access, interfaces: new lcArrayList(classNode.interfaces), fields: new lcArrayList(classNode.fields),
                             methods: new lcArrayList()};
                    for (var k = 0; k < classNode.methods.size(); k++) {
                      var m = classNode.methods.get(k);
                      var copy = new lcMethodNode(m.access, m.name, m.desc, m.signature, null);
                      m.accept(copy);
                      saved.methods.add(copy);
                    }
                  } catch (e) {
                    // the snapshot could not be taken: the transformer runs as it is
                    return transformer(classNode);
                  }
                  var before = lcMark(classNode.methods);
                  var out;
                  try {
                    out = transformer(classNode);
                  } catch (e) {
                    // the patch failed half way on 1.21.1 code (an anchor it looks for is gone): the class goes back to its snapshot, unpatched
                    lcLog('Legacy Connector: skipped the legacy coremod patch ' + key + ' of ' + classNode.name + ': it fails on the 1.21.1 class (' + e
                        + '); the code it patches has changed since 1.20.1');
                    lcRestore(classNode, saved);
                    return classNode;
                  }
                  var done = out ? out : classNode;
                  for (var k = 0; k < done.methods.size(); k++) {
                    var why = lcLayerCall(done.methods.get(k), before);
                    if (why !== null) {
                      lcLog('Legacy Connector: skipped the legacy coremod patch ' + key + ' of ' + classNode.name + ': it adds a call to ' + why
                          + ', which this vanilla class cannot pass (its signature names a type the layer migrates in mod code)');
                      lcRestore(classNode, saved);
                      return classNode;
                    }
                  }
                  for (var k = 0; k < done.methods.size(); k++) lcRedirect(done.methods.get(k), before);
                  return out;
                };
              }
              function lcGuard(key, target, transformer) {
                return function (method) {
                  var copy, before;
                  try {
                    copy = new lcMethodNode(method.access, method.name, method.desc, method.signature, null);
                    method.accept(copy);
                    before = new lcIdentity();
                    var list = copy.instructions.toArray();
                    for (var i = 0; i < list.length; i++) before.put(list[i], true);
                  } catch (e) {
                    // the copy could not be made: the transformer runs as it is
                    return transformer(method);
                  }
                  try {
                    transformer(copy);
                  } catch (e) {
                    // the patch fails on the 1.21.1 method, mostly because an instruction it anchors on is gone (a call whose signature changed:
                    // findFirstMethodCall returns null and insertBefore(null, ...) throws). The real method is untouched: it stays unpatched, and the
                    // failure is a warning naming the patch instead of a coremod error with a stack trace
                    lcLog('Legacy Connector: skipped the legacy coremod patch ' + key + ' of ' + target['class'] + '.' + method.name
                        + ': it fails on the 1.21.1 method (' + e + '); the code it patches has changed since 1.20.1');
                    return method;
                  }
                  try {
                    var why = lcMismatch(copy, before);
                    if (why === null) { var call = lcLayerCall(copy, before); if (call !== null) why = 'it adds a call to ' + call + ', a type vanilla code does not hold'; }
                    if (why !== null) {
                      lcLog('Legacy Connector: skipped the legacy coremod patch ' + key + ' of ' + target['class'] + '.' + method.name
                          + ': it was written for older vanilla bytecode (' + why + ')');
                      return method;
                    }
                  } catch (e) {
                    // the check could not run: the transformer runs as it is
                    return transformer(method);
                  }
                  var realBefore = new lcIdentity();
                  var real = method.instructions.toArray();
                  for (var i = 0; i < real.length; i++) realBefore.put(real[i], true);
                  var out = transformer(method);
                  lcRedirect(out ? out : method, realBefore);
                  return out;
                };
              }
              initializeCoreMod = function () {
                var map = lcOriginal.apply(this, arguments);
                for (var key in map) {
                  var e = map[key];
                  if (e && e.target && e.target.type === 'METHOD' && typeof e.transformer === 'function'
                      && String(e.target['class']).indexOf('net.minecraft.') === 0) {
                    e.transformer = lcGuard(key, e.target, e.transformer);
                  } else if (e && e.target && e.target.type === 'CLASS' && typeof e.transformer === 'function') {
                    // a class transformer may list mod and vanilla classes at once: only the vanilla ones are checked
                    e.transformer = (function (k, t, tf) {
                      var guarded = lcClassGuard(k, t, tf);
                      return function (classNode) { return String(classNode.name).indexOf('net/minecraft/') === 0 ? guarded(classNode) : tf(classNode); };
                    })(key, e.target, e.transformer);
                  }
                }
                return map;
              };
            })();
            """;

    /** The converted script with {@link #GUARD} appended. */
    static String guarded(String converted) {
        return converted + GUARD;
    }

    /** The script paths {@code coremods.json} lists (empty when the jar has none or the file does not parse). */
    static Set<String> scripts(byte[] coremodsJson) {
        Set<String> out = new LinkedHashSet<>();
        if (coremodsJson == null) return out;
        try {
            JsonElement root = JsonParser.parseString(new String(coremodsJson, StandardCharsets.UTF_8));
            if (root.isJsonObject()) {
                for (var e : ((JsonObject) root).entrySet()) {
                    if (e.getValue().isJsonPrimitive()) out.add(strip(e.getValue().getAsString()));
                }
            }
        } catch (RuntimeException ex) {
            // not a coremod list
        }
        return out;
    }

    private static String strip(String path) {
        return path.startsWith("/") ? path.substring(1) : path;
    }

    /**
     * The script with 1.21.1 names.
     *
     * @param classes maps a slashed Forge 1.20.1 class name to its NeoForge 1.21.1 name (the transformer's renames, not its facades)
     * @param srg     SRG id to Mojang name
     */
    static String convert(String script, UnaryOperator<String> classes, Map<String, String> srg) {
        return convert(script, classes, srg, Map.of());
    }

    /**
     * As {@link #convert(String, UnaryOperator, Map)}, and a Minecraft class the translator migrates in mod code ({@code mcClasses}, the jar's
     * {@code mc-classes} chain: {@code Enchantment} to {@code LegacyEnchantment}) is renamed inside descriptor strings, where the script names the
     * signature of a hook in the mod's own (translated) classes. Bare class names are left: they name vanilla targets and owners, which keep their names.
     */
    static String convert(String script, UnaryOperator<String> classes, Map<String, String> srg, Map<String, String> mcClasses) {
        String s = script.replace("net.minecraftforge.coremod.api.ASMAPI", "net.neoforged.coremod.api.ASMAPI")
                .replace("net/minecraftforge/coremod/api/ASMAPI", "net/neoforged/coremod/api/ASMAPI");
        Matcher m = FORGE_CLASS.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String sep = m.group(1);
            String slashed = m.group().replace('.', '/');
            String mapped = classes.apply(slashed);
            String text = mapped == null ? m.group() : sep.equals(".") ? mapped.replace('/', '.') : mapped;
            m.appendReplacement(out, Matcher.quoteReplacement(text));
        }
        m.appendTail(out);
        s = out.toString();
        m = SRG.matcher(s);
        out = new StringBuilder();
        while (m.find()) {
            String named = srg.get(m.group());
            m.appendReplacement(out, Matcher.quoteReplacement(named != null ? named : m.group()));
        }
        m.appendTail(out);
        s = out.toString();
        if (!mcClasses.isEmpty()) {
            // a target's methodDesc names the vanilla method itself: it keeps the vanilla classes
            java.util.List<int[]> targets = new java.util.ArrayList<>();
            Matcher t = TARGET_DESC.matcher(s);
            while (t.find()) targets.add(new int[] {t.start(1), t.end(1)});
            m = MC_DESC.matcher(s);
            out = new StringBuilder();
            while (m.find()) {
                int at = m.start();
                boolean inTarget = targets.stream().anyMatch(r -> at >= r[0] && at < r[1]);
                String mapped = inTarget ? null : mcClasses.get(m.group(1));
                m.appendReplacement(out, Matcher.quoteReplacement(mapped != null ? "L" + mapped + ";" : m.group()));
            }
            m.appendTail(out);
            s = out.toString();
        }
        s = MAP_CALL.matcher(s).replaceAll(Matcher.quoteReplacement("(function (n) { return n; })("));
        return typeGuarded(s);
    }

    private static final Pattern GAME_DESC = Pattern.compile("L((?:net/minecraft|com/mojang)/[A-Za-z0-9_$/]+);");
    /** Above this many classes below a parameter type, the guard does not check it (a hook taking an Entity or an Item). */
    private static final int SUBTYPE_CAP = 400;
    private static volatile String guard;

    /**
     * A script that inserts local loads ({@code new VarInsnNode(...)}) or calls ({@code new MethodInsnNode(...)}) gets {@code coremod-guard.js} appended (the
     * slot-type guard; {@link #guarded(String)} adds the patch-snapshot guard on top): it undoes a patch whose loaded local no longer has the type the patch
     * hands it as (slot numbers are 1.20.1's), checked against the Minecraft class tree for the game types its descriptors name, and fits an inserted call
     * to a mod's hook to the layer's stand-in for a 1.20.1 game class (or undoes it when the value is the 1.21.1 class).
     */
    static String typeGuarded(String script) {
        if (!(script.contains("VarInsnNode") || script.contains("MethodInsnNode")) || !script.contains("initializeCoreMod")) return script;
        String g = guard;
        if (g == null) {
            try (java.io.InputStream in = ForwardStage.D_1201.open("coremod-guard.js")) {
                if (in == null) return script;
                guard = g = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (java.io.IOException e) {
                return script;
            }
        }
        StringBuilder table = new StringBuilder("{");
        Set<String> types = new java.util.TreeSet<>();
        for (Matcher m = GAME_DESC.matcher(script); m.find();) types.add(m.group(1));
        for (String t : types) {
            Set<String> subs = Mc1201Hierarchy.minecraftSubtypes(t, SUBTYPE_CAP);
            if (subs == null) continue;
            if (table.length() > 1) table.append(',');
            table.append('"').append(t).append("\":[");
            boolean first = true;
            for (String sub : subs) {
                if (!first) table.append(',');
                table.append('"').append(sub).append('"');
                first = false;
            }
            table.append(']');
        }
        table.append('}');
        // game classes the script names that translated code knows by a stand-in of the layer
        StringBuilder renames = new StringBuilder("{");
        Map<String, String> classes = Mc1201Tables.get().classes;
        for (String t : types) {
            String to = classes.get(t);
            if (to == null || !(to.startsWith("org/kylepitcock/") || to.startsWith("legacyconnector/"))) continue;
            if (renames.length() > 1) renames.append(',');
            renames.append('"').append(t).append("\":\"").append(to).append('"');
        }
        renames.append('}');
        return script + "\n" + g.replace("__LC_SUBTYPES__", table).replace("__LC_RENAMES__", renames);
    }
}
