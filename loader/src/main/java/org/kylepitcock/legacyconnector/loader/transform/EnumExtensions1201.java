package org.kylepitcock.legacyconnector.loader.transform;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.lang.model.SourceVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * Forge 1.20.1 added enum constants at run time ({@code IExtensibleEnum.create}: {@code Rarity.create}, {@code MobCategory.create},
 * {@code GrassColorModifier.create}, ...). NeoForge 1.21.1 only extends an enum from a declaration the mod ships ({@code enumExtensions} in its
 * {@code neoforge.mods.toml}), read before the enum class loads. This pass writes that declaration for the translated jar: every call of a layer
 * helper that stands for such a {@code create} (the call tables point the old calls at it) whose constant name is a string constant becomes one
 * declared constant. Its constructor arguments are placeholders that NeoForge accepts (an id of -1, a name prefixed by the mod id, null, zero); when
 * the mod's code runs the call, the helper finds the declared constant by its field name and writes the mod's real arguments into it (its exact
 * serialized name, colour, tint function, caps, counts...), so the constant behaves as the mod's own did on Forge.
 * <p>
 * The constant name argument at the call site is rewritten to the declared field name, which is the mod's name, prefixed by the mod id when it does not
 * already start with it (NeoForge's rule). A call whose name is not a constant cannot be declared; the helper then reports it.
 */
public final class EnumExtensions1201 {
    private EnumExtensions1201() {}

    /** Where the declaration lives in the translated jar. */
    public static final String RESOURCE = "META-INF/legacyconnector/enumextensions.json";

    /**
     * One layer helper standing for a Forge {@code create}: its owner, name and descriptor, the argument that is the constant name, the enum it
     * extends and the NeoForge constructor used, with its placeholder arguments as JSON ({@code "@name"} = a name parameter: mod id + ":" + the lower
     * case constant name, which the helper replaces by the mod's own serialized name).
     */
    record Spec(String owner, String name, String desc, int nameArg, int keyArg, String enumName, String ctor, List<String> params) {}

    private static final String MIGRATE = "org/kylepitcock/legacyconnector/v1_20_1/migrate/";
    /** A parameter list given by a method of the layer ({@code (int index, Class<?> type) -> Object}) rather than as constants: the method name is appended. */
    static final String PLACEHOLDERS_METHOD = "{\"class\": \"" + MIGRATE + "EnumPlaceholders1201\", \"method\": \"";

    static final List<Spec> SPECS = List.of(
            new Spec(MIGRATE + "RoundCompat", "createGrassColorModifier",
                    "(Ljava/lang/String;Ljava/lang/String;Lnet/minecraft/world/level/biome/BiomeSpecialEffects$GrassColorModifier$ColorModifier;)Lnet/minecraft/world/level/biome/BiomeSpecialEffects$GrassColorModifier;",
                    0, 1, "net/minecraft/world/level/biome/BiomeSpecialEffects$GrassColorModifier",
                    "(Ljava/lang/String;Lnet/minecraft/world/level/biome/BiomeSpecialEffects$GrassColorModifier$ColorModifier;)V", List.of("@name", "null")),
            new Spec(MIGRATE + "RoundCompat", "createRarity", "(Ljava/lang/String;Lnet/minecraft/ChatFormatting;)Lnet/minecraft/world/item/Rarity;",
                    0, -1, "net/minecraft/world/item/Rarity", "(ILjava/lang/String;Ljava/util/function/UnaryOperator;)V", List.of("-1", "@name", "null")),
            new Spec(MIGRATE + "RoundCompat", "createRarityStyled", "(Ljava/lang/String;Ljava/util/function/UnaryOperator;)Lnet/minecraft/world/item/Rarity;",
                    0, -1, "net/minecraft/world/item/Rarity", "(ILjava/lang/String;Ljava/util/function/UnaryOperator;)V", List.of("-1", "@name", "null")),
            new Spec(MIGRATE + "RoundCompat", "createMobCategory", "(Ljava/lang/String;Ljava/lang/String;IZZI)Lnet/minecraft/world/entity/MobCategory;",
                    0, 1, "net/minecraft/world/entity/MobCategory", "(Ljava/lang/String;IZZI)V", List.of("@name", "0", "false", "false", "0")),
            new Spec(MIGRATE + "RoundCompat", "createRaiderType", "(Ljava/lang/String;Lnet/minecraft/world/entity/EntityType;[I)Lnet/minecraft/world/entity/raid/Raid$RaiderType;",
                    0, -1, "net/minecraft/world/entity/raid/Raid$RaiderType", "(Ljava/util/function/Supplier;[I)V", List.of("null", "null")),
            // PathType is not extensible in NeoForge 1.21.1: RoundCompat.createPathType picks the vanilla type of the same malus
            new Spec(MIGRATE + "RoundCompat", "createDisplayContext",
                    "(Ljava/lang/String;Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/world/item/ItemDisplayContext;)Lnet/minecraft/world/item/ItemDisplayContext;",
                    0, -1, "net/minecraft/world/item/ItemDisplayContext", "(ILjava/lang/String;Ljava/lang/String;)V", List.of("-1", "@name", "null")),
            new Spec(MIGRATE + "ClientCompat", "createArmPose",
                    "(Ljava/lang/String;ZLnet/neoforged/neoforge/client/IArmPoseTransformer;)Lnet/minecraft/client/model/HumanoidModel$ArmPose;",
                    0, -1, "net/minecraft/client/model/HumanoidModel$ArmPose", "(ZLnet/neoforged/neoforge/client/IArmPoseTransformer;)V",
                    // NeoForge's ArmPose constructor refuses a null transformer: the arguments come from a placeholder method instead of constants
                    List.of(PLACEHOLDERS_METHOD + "armPose\"}")));

    /** A declared constant. */
    public record Entry(String enumName, String field, String ctor, List<String> params) {}

    /** The outcome for one jar. */
    public static final class Result {
        public final List<Entry> entries = new ArrayList<>();
        /** Calls whose constant name is not a string constant: the helper reports them at run time. */
        public final List<String> unresolved = new ArrayList<>();
    }

    /** The field name NeoForge accepts for the mod's constant name: the name itself when it starts with the mod id (any case), else MODID_name. */
    public static String fieldName(String modId, String name) {
        String field = name.toLowerCase(Locale.ROOT).startsWith(modId.toLowerCase(Locale.ROOT)) ? name : modId.toUpperCase(Locale.ROOT) + "_" + name;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < field.length(); i++) {
            char c = field.charAt(i);
            out.append(i == 0 ? (Character.isJavaIdentifierStart(c) ? c : '_') : (Character.isJavaIdentifierPart(c) ? c : '_'));
        }
        String id = out.toString();
        return SourceVersion.isKeyword(id) ? id + "_" : id;
    }

    /**
     * Finds the helper calls in the jar's classes, rewrites their constant name to the declared field name (the class bytes in {@code classes} are
     * replaced) and returns the constants to declare.
     */
    public static Result apply(Map<String, byte[]> classes, String modId) {
        Result result = new Result();
        Map<String, Entry> seen = new LinkedHashMap<>();
        // static methods of the jar that pass their own String parameter on as the constant name ("make(name, modifier)"): their callers name the constants
        Map<String, Wrapper> wrappers = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            byte[] bytes = e.getValue();
            if (!mentionsHelper(bytes)) continue;
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            boolean changed = false;
            for (MethodNode m : node.methods) {
                if (m.instructions == null || m.instructions.size() == 0 || !callsHelper(m)) continue;
                Frame<SourceValue>[] frames;
                try {
                    frames = new Analyzer<>(new SourceInterpreter()).analyze(node.name, m);
                } catch (AnalyzerException ex) {
                    result.unresolved.add(node.name + "." + m.name + ": " + ex.getMessage());
                    continue;
                }
                for (int i = 0; i < m.instructions.size(); i++) {
                    if (!(m.instructions.get(i) instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC) continue;
                    Spec spec = spec(call);
                    if (spec == null) continue;
                    Frame<SourceValue> frame = frames[i];
                    if (frame == null) continue;   // unreachable code
                    int argCount = Type.getArgumentTypes(call.desc).length;
                    SourceValue nameValue = frame.getStack(frame.getStackSize() - argCount + spec.nameArg());
                    LdcInsnNode ldc = nameValue.insns.size() == 1 && nameValue.insns.iterator().next() instanceof LdcInsnNode l && l.cst instanceof String ? l : null;
                    if (ldc == null) {
                        int param = nameParameter(m);
                        if (param >= 0) wrappers.put(node.name + "." + m.name + m.desc, new Wrapper(spec, param, node.name + "." + m.name));
                        else result.unresolved.add(node.name + "." + m.name + ": " + spec.name() + " with a computed constant name");
                        continue;
                    }
                    AbstractInsnNode after = ldc.getNext();
                    if (after != null && after.getOpcode() >= Opcodes.DUP && after.getOpcode() <= Opcodes.DUP2_X2) {
                        // the same string feeds another use too: rewriting it would change that use
                        result.unresolved.add(node.name + "." + m.name + ": " + spec.name() + " whose constant name is also used elsewhere");
                        continue;
                    }
                    String field = fieldName(modId, (String) ldc.cst);
                    if (!SourceVersion.isIdentifier(field)) {
                        result.unresolved.add(node.name + "." + m.name + ": constant name '" + ldc.cst + "'");
                        continue;
                    }
                    // the mod's own serialized name when it is a constant NeoForge accepts (prefixed by the mod id): the enum's codec knows it from the
                    // start; anything else is a placeholder the helper replaces by the mod's name when the call runs
                    String key = modId + ":" + ((String) ldc.cst).toLowerCase(Locale.ROOT);
                    if (spec.keyArg() >= 0) {
                        SourceValue keyValue = frame.getStack(frame.getStackSize() - argCount + spec.keyArg());
                        if (keyValue.insns.size() == 1 && keyValue.insns.iterator().next() instanceof LdcInsnNode k && k.cst instanceof String own
                                && own.startsWith(modId + ":")) key = own;
                    }
                    List<String> params = new ArrayList<>();
                    for (String p : spec.params()) params.add(p.equals("@name") ? quote(key) : p);
                    seen.putIfAbsent(spec.enumName() + "." + field, new Entry(spec.enumName(), field, spec.ctor(), params));
                    if (!field.equals(ldc.cst)) {
                        // the constant may be shared with other uses: a fresh instruction feeds only this call
                        m.instructions.set(ldc, new LdcInsnNode(field));
                        changed = true;
                    }
                }
            }
            if (changed) {
                ClassWriter w = new ClassWriter(0);   // one string constant for another: frames and sizes stay valid
                node.accept(w);
                e.setValue(w.toByteArray());
            }
        }
        if (!wrappers.isEmpty()) declareThroughWrappers(classes, modId, wrappers, seen, result);
        result.entries.addAll(seen.values());
        return result;
    }

    /** A static method of the jar whose String parameter {@code param} becomes the constant name of a helper call it makes. */
    record Wrapper(Spec spec, int param, String where) {}

    /**
     * The index of the String parameter a static method passes on as the constant name (it is the method's only String parameter and the method
     * reads it), or -1. The name may be changed on the way ({@code prefix(name).toString()}): the constants are declared under the caller's constant,
     * and {@code EnumBind.declared} finds them by the namespaced name the helper is handed at run time.
     */
    static int nameParameter(MethodNode m) {
        if ((m.access & Opcodes.ACC_STATIC) == 0 || (m.access & Opcodes.ACC_SYNTHETIC) != 0) return -1;
        Type[] args = Type.getArgumentTypes(m.desc);
        int found = -1, slot = 0, foundSlot = -1;
        for (int i = 0; i < args.length; i++) {
            if (args[i].getDescriptor().equals("Ljava/lang/String;")) {
                if (found >= 0) return -1;
                found = i;
                foundSlot = slot;
            }
            slot += args[i].getSize();
        }
        if (found < 0) return -1;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.VarInsnNode v && v.getOpcode() == Opcodes.ALOAD && v.var == foundSlot) return found;
        }
        return -1;
    }

    /** Declares one constant per call of a wrapper with a string constant as its name; a call with a computed name stays unresolved. */
    private static void declareThroughWrappers(Map<String, byte[]> classes, String modId, Map<String, Wrapper> wrappers, Map<String, Entry> seen, Result result) {
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            String text = new String(e.getValue(), StandardCharsets.ISO_8859_1);
            boolean mentions = false;
            for (String key : wrappers.keySet()) {
                String name = key.substring(key.lastIndexOf('.') + 1, key.indexOf('('));
                if (text.contains(name)) { mentions = true; break; }
            }
            if (!mentions) continue;
            ClassNode node = new ClassNode();
            new ClassReader(e.getValue()).accept(node, 0);
            for (MethodNode m : node.methods) {
                if (m.instructions == null || m.instructions.size() == 0) continue;
                boolean calls = false;
                for (AbstractInsnNode in : m.instructions) {
                    if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC && wrappers.containsKey(call.owner + "." + call.name + call.desc)) { calls = true; break; }
                }
                if (!calls) continue;
                Frame<SourceValue>[] frames;
                try {
                    frames = new Analyzer<>(new SourceInterpreter()).analyze(node.name, m);
                } catch (AnalyzerException ex) {
                    result.unresolved.add(node.name + "." + m.name + ": " + ex.getMessage());
                    continue;
                }
                for (int i = 0; i < m.instructions.size(); i++) {
                    if (!(m.instructions.get(i) instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC) continue;
                    Wrapper w = wrappers.get(call.owner + "." + call.name + call.desc);
                    Frame<SourceValue> frame = frames[i];
                    if (w == null || frame == null) continue;
                    int argCount = Type.getArgumentTypes(call.desc).length;
                    SourceValue value = frame.getStack(frame.getStackSize() - argCount + w.param());
                    String constant = value.insns.size() == 1 && value.insns.iterator().next() instanceof LdcInsnNode l && l.cst instanceof String c ? c : null;
                    String field = constant == null ? null : fieldName(modId, constant);
                    if (field == null || !SourceVersion.isIdentifier(field)) {
                        result.unresolved.add(node.name + "." + m.name + ": " + w.spec().name() + " through " + w.where() + " with a computed constant name");
                        continue;
                    }
                    String key = constant.contains(":") ? constant.toLowerCase(Locale.ROOT) : modId + ":" + constant.toLowerCase(Locale.ROOT);
                    List<String> params = new ArrayList<>();
                    for (String p : w.spec().params()) params.add(p.equals("@name") ? quote(key) : p);
                    seen.putIfAbsent(w.spec().enumName() + "." + field, new Entry(w.spec().enumName(), field, w.spec().ctor(), params));
                }
            }
        }
    }

    /** The declaration file (NeoForge's enum extension format). */
    public static String json(List<Entry> entries) {
        StringBuilder out = new StringBuilder("{\n  \"entries\": [\n");
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            // ArmPose's extension constructor rejects null callbacks before the legacy create call can bind its real callback.
            String parameters = e.enumName().equals("net/minecraft/client/model/HumanoidModel$ArmPose")
                    ? "{\"class\": \"" + MIGRATE + "ClientArmPoseParameters1201\", \"method\": \"parameter\"}"
                    : "[" + String.join(", ", e.params()) + "]";
            out.append("    {\"enum\": ").append(quote(e.enumName())).append(", \"name\": ").append(quote(e.field()))
                    .append(", \"constructor\": ").append(quote(e.ctor())).append(", \"parameters\": ").append(parameters).append("}")
                    .append(i + 1 < entries.size() ? ",\n" : "\n");
        }
        return out.append("  ]\n}\n").toString();
    }

    /** The constants as a JSON array, or a single method reference object as it is. */
    static String parameters(List<String> params) {
        if (params.size() == 1 && params.get(0).startsWith("{")) return params.get(0);
        return "[" + String.join(", ", params) + "]";
    }

    private static final Pattern MODS_BLOCK = Pattern.compile("(?m)^\\s*\\[\\[mods\\]\\]\\s*(?:#.*)?$");   // "[[mods]] #mandatory": the template's trailing comment
    private static final Pattern MOD_ID = Pattern.compile("(?m)^\\s*modId\\s*=\\s*[\"']([^\"']+)[\"']");

    /** The first mod id the toml declares (the mod the declaration belongs to), or null. */
    public static String firstModId(String toml) {
        Matcher block = MODS_BLOCK.matcher(toml);
        if (!block.find()) return null;
        Matcher id = MOD_ID.matcher(toml);
        return id.find(block.end()) ? id.group(1) : null;
    }

    /** Adds {@code enumExtensions} to the first {@code [[mods]]} block (replacing one the jar had: a 1.20.1 jar had none). */
    public static String withDeclaration(String toml) {
        Matcher block = MODS_BLOCK.matcher(toml);
        if (!block.find()) return toml;
        String line = "enumExtensions=\"" + RESOURCE + "\"";
        Matcher existing = Pattern.compile("(?m)^\\s*enumExtensions\\s*=.*$").matcher(toml);
        if (existing.find()) return toml.substring(0, existing.start()) + line + toml.substring(existing.end());
        return toml.substring(0, block.end()) + "\n" + line + toml.substring(block.end());
    }

    /** Runs the pass on a translated jar's classes and resources (no-op without helper calls). */
    public static Result apply(Map<String, byte[]> classes, Map<String, byte[]> resources) {
        byte[] tomlBytes = resources.get("META-INF/neoforge.mods.toml");
        if (tomlBytes == null) return new Result();
        String toml = new String(tomlBytes, StandardCharsets.UTF_8);
        String modId = firstModId(toml);
        if (modId == null) return new Result();
        Result result = apply(classes, modId);
        if (!result.entries.isEmpty()) {
            resources.put(RESOURCE, json(result.entries).getBytes(StandardCharsets.UTF_8));
            resources.put("META-INF/neoforge.mods.toml", withDeclaration(toml).getBytes(StandardCharsets.UTF_8));
        }
        return result;
    }

    private static Spec spec(MethodInsnNode call) {
        for (Spec s : SPECS) if (s.owner().equals(call.owner) && s.name().equals(call.name) && s.desc().equals(call.desc)) return s;
        return null;
    }

    private static boolean callsHelper(MethodNode m) {
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode call && spec(call) != null) return true;
        return false;
    }

    private static boolean mentionsHelper(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.ISO_8859_1);
        for (Spec s : SPECS) if (text.contains(s.name())) return true;
        return false;
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
