package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import java.util.Map;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.resources.language.LanguageInfo;
import net.minecraft.client.resources.language.LanguageManager;

/**
 * Other client API of Minecraft 1.19.2 that changed shape by 1.20 ({@code forward/1.19.2/mc-calls.tsv}, stage 3): keyboard and language.
 */
public final class ClientMisc1192 {
    private ClientMisc1192() {}

    /** {@code KeyboardHandler.setSendRepeatsToGui(boolean)}: removed in 1.19.4, key repeats always reach screens now. */
    public static void setSendRepeatsToGui(KeyboardHandler handler, boolean repeat) {}

    /** {@code LanguageManager.getSelected()} answered a {@code LanguageInfo} in 1.19.2 (now the code). */
    public static LanguageInfo getSelected(LanguageManager manager) {
        String code = manager.getSelected();
        LanguageInfo info = manager.getLanguage(code);
        return info != null ? info : new LanguageInfo("US", code, false);
    }

    /** {@code LanguageInfo.getCode()}: the info no longer carries its code; it is the key it is listed under. */
    public static String getCode(LanguageInfo info) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        LanguageManager manager = mc == null ? null : mc.getLanguageManager();
        if (manager != null) {
            for (Map.Entry<String, LanguageInfo> e : manager.getLanguages().entrySet()) if (e.getValue().equals(info)) return e.getKey();
            return manager.getSelected();
        }
        return "en_us";
    }

    /** {@code LanguageInfo.getName()} (also {@code com.mojang.bridge.game.Language.getName()}): the record's {@code name()}. */
    public static String languageName(LanguageInfo info) {
        return info.name();
    }

    /** {@code LanguageInfo.getRegion()} (also {@code com.mojang.bridge.game.Language.getRegion()}): the record's {@code region()}. */
    public static String languageRegion(LanguageInfo info) {
        return info.region();
    }
}
