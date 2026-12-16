package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import net.minecraft.WorldVersion;
import net.minecraft.server.packs.PackType;

/**
 * Minecraft 1.19.2's {@code com.mojang.bridge.game} interfaces, removed in 1.19.3 ({@code forward/1.19.2/mc-classes.tsv} and {@code mc-calls.tsv}):
 * {@code GameVersion} is {@link WorldVersion} (1.19.2's {@code WorldVersion} extended it), {@code Language} is the client's {@code LanguageInfo}, and
 * {@code PackType} is {@link BridgePackType}, the two-value enum {@code net.minecraft.server.packs.PackType.bridgeType} held.
 */
public final class Bridge1192 {
    private Bridge1192() {}

    /** {@code com.mojang.bridge.game.PackType}: RESOURCE for client resources, DATA for server data (mods build "resource"/"data" keys from the name). */
    public enum BridgePackType {
        RESOURCE, DATA
    }

    /** {@code PackType.bridgeType}: the bridge type the pack type stood for. */
    public static BridgePackType bridgeType(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? BridgePackType.RESOURCE : BridgePackType.DATA;
    }

    /** {@code GameVersion.getPackVersion(com.mojang.bridge.game.PackType)}: the pack format of the running game for that kind of pack. */
    public static int packVersion(WorldVersion version, BridgePackType type) {
        return version.getPackVersion(type == BridgePackType.RESOURCE ? PackType.CLIENT_RESOURCES : PackType.SERVER_DATA);
    }

    /** {@code GameVersion.getReleaseTarget()}: the release a snapshot led to; the running game's own name (1.21.1 keeps no other). */
    public static String releaseTarget(WorldVersion version) {
        return version.getName();
    }
}
