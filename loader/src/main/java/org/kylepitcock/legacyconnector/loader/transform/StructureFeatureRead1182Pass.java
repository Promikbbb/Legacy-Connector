package org.kylepitcock.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Forward stage B: 1.18.2 code that casts a structure to {@code ConfiguredStructureFeature} to read its {@code feature}
 * ({@code ((ConfiguredStructureFeature) entry.structure().value()).feature}, Better Mineshafts asks whether a structure set entry is vanilla's
 * mineshaft). Since 1.19.3 a structure holder holds a 1.21.1 {@code Structure}; the layer's {@code ConfiguredStructureFeature1182} is one, but vanilla's
 * and native mods' structures are not, so the cast threw for them. The cast and the read become {@code Structures1182.featureOf(Structure)}: a 1.18.2
 * structure's own feature, any other structure's type seen as a 1.18.2 feature (its registry name is the type's id, {@code minecraft:mineshaft}).
 */
final class StructureFeatureRead1182Pass {
    static final String STAND_IN = "org/kylepitcock/legacyconnector/v1_18_2/world/structure/ConfiguredStructureFeature1182";
    static final String FEATURE = "org/kylepitcock/legacyconnector/v1_18_2/world/structure/StructureFeature1182";
    static final String STRUCTURE = "net/minecraft/world/level/levelgen/structure/Structure";
    static final String HELPER = "org/kylepitcock/legacyconnector/v1_18_2/world/structure/Structures1182";

    private StructureFeatureRead1182Pass() {}

    /** Rewrites one class; returns how many reads changed. */
    static int apply(ClassNode node) {
        if (node.name.startsWith("org/kylepitcock/")) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (!(in instanceof TypeInsnNode cast) || cast.getOpcode() != Opcodes.CHECKCAST || !cast.desc.equals(STAND_IN)) continue;
                AbstractInsnNode next = cast.getNext();
                while (next != null && next.getOpcode() < 0) next = next.getNext();   // labels, line numbers, frames
                if (!(next instanceof FieldInsnNode f) || f.getOpcode() != Opcodes.GETFIELD || !f.owner.equals(STAND_IN) || !f.name.equals("feature")) continue;
                cast.desc = STRUCTURE;
                MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "featureOf", "(L" + STRUCTURE + ";)L" + FEATURE + ";", false);
                m.instructions.set(f, call);
                in = call;
                n++;
            }
        }
        return n;
    }

    /**
     * After the call migration: a cast to the stand-in whose value goes straight on into a call that takes a plain {@code Structure} (as argument or
     * receiver, 1.19's {@code StructureManager.getStartForStructure}) only needs a {@code Structure}; the value came from a structure registry or holder
     * (PneumaticCraft walks a structure tag), where vanilla's and native mods' structures are not the stand-in, so the cast threw for them. Between the
     * cast and the call only plain pushes of the call's later arguments may come; any other use keeps the cast. Returns the casts relaxed.
     */
    static int relaxCasts(ClassNode node) {
        if (node.name.startsWith("org/kylepitcock/")) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (!(in instanceof TypeInsnNode cast) || cast.getOpcode() != Opcodes.CHECKCAST || !cast.desc.equals(STAND_IN)) continue;
                int pushed = 0;
                AbstractInsnNode next = cast.getNext();
                while (next != null && (next.getOpcode() < 0 || isPlainPush(next.getOpcode()))) {
                    if (next.getOpcode() >= 0) pushed++;
                    next = next.getNext();
                }
                if (!(next instanceof MethodInsnNode call)) continue;
                org.objectweb.asm.Type[] args = org.objectweb.asm.Type.getArgumentTypes(call.desc);
                String needed;
                if (pushed < args.length) {
                    org.objectweb.asm.Type t = args[args.length - 1 - pushed];
                    needed = t.getSort() == org.objectweb.asm.Type.OBJECT ? t.getInternalName() : null;
                } else if (pushed == args.length && call.getOpcode() != Opcodes.INVOKESTATIC) {
                    needed = call.owner;   // the receiver
                } else {
                    needed = null;
                }
                if (needed == null || !(needed.equals(STRUCTURE) || needed.equals("java/lang/Object"))) continue;
                cast.desc = STRUCTURE;
                n++;
            }
        }
        return n;
    }

    private static boolean isPlainPush(int op) {
        return op >= Opcodes.ACONST_NULL && op <= Opcodes.ALOAD || op == Opcodes.GETSTATIC;
    }
}
