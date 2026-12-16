package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.file.FileConfig;
import java.lang.reflect.Constructor;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Forge 1.20.1's {@code ForgeConfigSpec.childConfig}: the loaded file config, reached by reflection or an accessor. */
class ForgeConfigChildConfig1201Test {
    @TempDir
    Path dir;

    private static IConfigSpec.ILoadedConfig loaded(CommentedConfig data, Path path) throws Exception {
        Class<?> type = Class.forName("net.neoforged.fml.config.LoadedConfig");
        Constructor<?> ctor = type.getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
        ctor.setAccessible(true);
        return (IConfigSpec.ILoadedConfig) ctor.newInstance(data, path, null);
    }

    @Test
    void theChildConfigIsTheLoadedFileWithItsPathValuesAndComments() throws Exception {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        ModConfigSpec.IntValue count = builder.comment("How many").defineInRange("count", 3, 0, 10);
        ModConfigSpec spec = builder.build();
        assertNull(ForgeConfigInternals1201.childConfig(spec), "no file before the config is loaded, as in Forge");

        CommentedConfig data = CommentedConfig.inMemoryConcurrent();
        spec.correct(data);
        Path file = dir.resolve("mod-common.toml");
        spec.acceptConfig(loaded(data, file));

        // the reflective read mods make: getDeclaredField("childConfig") + Field.get, both rewritten to Early1201
        java.lang.reflect.Field field = legacyconnector.v1_20_1.Early1201.classGetDeclaredField(ModConfigSpec.class, "childConfig");
        field.setAccessible(true);
        Object child = legacyconnector.v1_20_1.Early1201.fieldGet(field, spec);
        assertTrue(child instanceof CommentedFileConfig, "a CommentedFileConfig, as once Forge had opened the file");
        CommentedFileConfig config = (CommentedFileConfig) child;
        assertEquals(file, ((FileConfig) config).getNioPath());
        assertEquals(3, (int) config.<Integer>get("count"));
        assertTrue(config.getComment("count").contains("How many"));
        assertSame(config, ForgeConfigInternals1201.childConfig(spec), "one object per loaded config");

        // a value set through it is the loaded data's
        config.set("count", 5);
        assertEquals(5, (int) data.<Integer>get("count"));

        // load() reads the file again, and the spec's values answer what it holds
        Files.writeString(file, "#How many\n#Range: 0 ~ 10\ncount = 7\n");
        config.load();
        assertEquals(7, (int) config.<Integer>get("count"));
        assertEquals(7, (int) count.get());
    }
}
