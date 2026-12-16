package org.kylepitcock.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forward stage A1 (1.16.5 to 1.17.1): carvers. 1.17 replaced {@code WorldCarver}'s hooks ({@code isStartChunk(Random, chunkX, chunkZ, config)},
 * {@code carve(chunk, biomes, Random, seaLevel, chunkX, chunkZ, originX, originZ, BitSet, config)}) and made the carver configuration a class of its
 * own, which 1.16's usual {@code ProbabilityFeatureConfiguration} is not. Only the super class of a mod's carver changes: a class extending
 * {@code WorldCarver} extends {@code org.kylepitcock.legacyconnector.v1_16_5.world.WorldCarver1165}, which answers 1.21's calls with the mod's 1.16
 * hooks (its super calls follow); every other use of {@code WorldCarver} (its constants, a field's type) stays the game's. A call of
 * {@code configured(config)} on a carver takes the 1.16 configuration as it is ({@code WorldCarver1165.configured}). Names are the host's.
 */
final class Carver1165Pass {
    static final String CARVER = "net/minecraft/world/level/levelgen/carver/WorldCarver";
    static final String STAND_IN = "org/kylepitcock/legacyconnector/v1_16_5/world/WorldCarver1165";
    static final String CONFIGURED_DESC = "(Lnet/minecraft/world/level/levelgen/carver/CarverConfiguration;)Lnet/minecraft/world/level/levelgen/carver/ConfiguredWorldCarver;";
    static final String HELPER_DESC = "(L" + CARVER + ";Ljava/lang/Object;)Lnet/minecraft/world/level/levelgen/carver/ConfiguredWorldCarver;";

    private Carver1165Pass() {}

    static int apply(ClassNode node, Mc1201Hierarchy h) {
        int n = 0;
        boolean rebased = CARVER.equals(node.superName);
        if (rebased) {
            node.superName = STAND_IN;
            // the generic signature names WorldCarver<ProbabilityFeatureConfiguration>, which the stand-in is not (only reflection reads it)
            node.signature = null;
            n++;
        }
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (!(in instanceof MethodInsnNode call)) continue;
                if (rebased && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(CARVER)) {
                    // super(...) and super.method(...): the stand-in is the super class now
                    call.owner = STAND_IN;
                    n++;
                } else if (call.getOpcode() == Opcodes.INVOKEVIRTUAL && call.name.equals("configured") && call.desc.equals(CONFIGURED_DESC)
                        && (h.isSubclassOf(call.owner, CARVER) || h.isSubclassOf(call.owner, STAND_IN))) {
                    // (a rebased carver is known as a subclass of the stand-in only: the hierarchy does not read stand-in-supers.tsv)
                    call.setOpcode(Opcodes.INVOKESTATIC);
                    call.owner = STAND_IN;
                    call.desc = HELPER_DESC;
                    call.itf = false;
                    n++;
                }
            }
        }
        return n;
    }
}
