package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 1.21 folded the enchanting table particle into {@code FlyTowardsPositionParticle}; its providers became nested classes there. */
class ParticleRenames1201Test {
    private static final String OLD = "net/minecraft/client/particle/EnchantmentTableParticle";
    private static final String NEW = "net/minecraft/client/particle/FlyTowardsPositionParticle";

    @Test
    void theEnchantmentTableParticleAndItsProvidersAreRenamed() {
        assertEquals(NEW, Mc1201Tables.get().classes.get(OLD));
        assertEquals(NEW + "$EnchantProvider", Mc1201Tables.get().classes.get(OLD + "$Provider"));
        assertEquals(NEW + "$NautilusProvider", Mc1201Tables.get().classes.get(OLD + "$NautilusProvider"));
    }
}
