package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.IWailaCommonRegistration;

/** Jade 11 ran every provider registered under one uid for a class; Jade 15 rejects duplicates, so legacy registrations merge. */
class JadeDuplicateUid1201Test {
    private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath("legacytest", "server_data");

    private static IServerDataProvider<BlockAccessor> provider(String key, boolean request) {
        return new IServerDataProvider<>() {
            @Override
            public ResourceLocation getUid() {
                return UID;
            }

            @Override
            public void appendServerData(CompoundTag data, BlockAccessor accessor) {
                data.putBoolean(key, true);
            }

            @Override
            public boolean shouldRequestData(BlockAccessor accessor) {
                return request;
            }
        };
    }

    @SuppressWarnings("unchecked")
    @Test
    void providersSharingAUidForOneClassRegisterOnceAndAllRun() {
        List<Object[]> registered = new ArrayList<>();
        IWailaCommonRegistration reg = (IWailaCommonRegistration) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {IWailaCommonRegistration.class}, (proxy, m, args) -> {
                    if (m.getName().equals("registerBlockDataProvider")) registered.add(args);
                    return null;
                });
        JadeCompat.registerBlockDataProvider(reg, provider("a", true), String.class);
        JadeCompat.registerBlockDataProvider(reg, provider("b", false), String.class);
        JadeCompat.registerBlockDataProvider(reg, provider("c", true), String.class);
        JadeCompat.registerBlockDataProvider(reg, provider("d", true), Integer.class);

        assertEquals(2, registered.size(), "one native registration per class and uid");
        assertEquals(3, JadeCompat.mergedParts(reg, "blockData", String.class, UID).size());
        IServerDataProvider<BlockAccessor> merged = (IServerDataProvider<BlockAccessor>) registered.get(0)[0];
        assertEquals(UID, merged.getUid());
        assertTrue(merged.shouldRequestData(null));
        CompoundTag tag = new CompoundTag();
        merged.appendServerData(tag, null);
        assertTrue(tag.getBoolean("a"));
        assertFalse(tag.contains("b"), "a provider that does not request data is skipped, as in Jade 11");
        assertTrue(tag.getBoolean("c"));
    }
}
