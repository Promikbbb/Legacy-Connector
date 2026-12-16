package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.alchemy.PotionBrewing;

/** Client side of {@link AbstractGaps1201}: loaded only on a client. */
final class AbstractGaps1201Client {
    private AbstractGaps1201Client() {}

    /** The brewing recipes of the client's world (a fake level of a mod is never the client level itself), or null before one exists. */
    static PotionBrewing potionBrewing(Object level) {
        net.minecraft.client.multiplayer.ClientLevel client = Minecraft.getInstance().level;
        return client == null || client == level ? null : client.potionBrewing();
    }
}
