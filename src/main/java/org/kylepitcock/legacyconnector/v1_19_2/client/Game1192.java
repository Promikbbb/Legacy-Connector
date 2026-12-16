package org.kylepitcock.legacyconnector.v1_19_2.client;

import net.minecraft.SharedConstants;
import net.minecraft.WorldVersion;
import net.minecraft.client.Minecraft;

/**
 * Minecraft 1.19.2's {@code net.minecraft.client.Game} ({@code Minecraft.getGame()}), removed in 1.19.3 with the {@code com.mojang.bridge} interfaces: it
 * answered the running game's version ({@code forward/1.19.2/mc-classes.tsv} maps the class here, {@code mc-calls.tsv} the getter).
 */
public final class Game1192 {
    private static final Game1192 INSTANCE = new Game1192();

    private Game1192() {}

    /** {@code Minecraft.getGame()}. */
    public static Game1192 of(Minecraft minecraft) {
        return INSTANCE;
    }

    /** {@code Game.getVersion()}: a {@code com.mojang.bridge.game.GameVersion}, now {@link WorldVersion}. */
    public WorldVersion getVersion() {
        return SharedConstants.getCurrentVersion();
    }
}
