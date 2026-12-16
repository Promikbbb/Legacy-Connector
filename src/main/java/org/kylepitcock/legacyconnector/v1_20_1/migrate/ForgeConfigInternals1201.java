package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.concurrent.ConcurrentCommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.io.ParsingMode;
import com.electronwill.nightconfig.core.utils.CommentedConfigWrapper;
import com.electronwill.nightconfig.toml.TomlFormat;
import java.io.File;
import java.lang.invoke.MethodHandle;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The private state of Forge 1.20.1's {@code ForgeConfigSpec} that mods reach into. Forge kept the loaded file as {@code Config childConfig}, a
 * {@code CommentedFileConfig} once the file was open; mods reflect it for the file's path, to save it, or to read values and comments. NeoForge 1.21.1's
 * spec (the loader renames {@code ForgeConfigSpec} to it) holds an {@code ILoadedConfig}: the data in memory and the path it is written to. The field is
 * answered with a {@code CommentedFileConfig} over that loaded config ({@link #childConfig}): its values and comments are the loaded data itself,
 * {@code getNioPath()} is the file, {@code save()} writes it (NeoForge then fires the reloading event, which Forge's file watcher did after a save), and
 * {@code load()} reads the file into the data again.
 * <p>
 * Reached through {@code getDeclaredField("childConfig")} / {@code ObfuscationReflectionHelper.findField} (a stand-in field the rewritten
 * {@code Field.get} answers, see {@code Early1201}), and through a field read or {@code @Accessor} in mod code ({@code mc-calls.tsv}).
 */
public final class ForgeConfigInternals1201 {
    /** The field {@code Class.getDeclaredField(spec, "childConfig")} answers; {@code Field.get} on it is {@link #childConfig}. */
    public static Config childConfig;

    private static final Map<Object, FileView> VIEWS = new WeakHashMap<>();
    private static volatile MethodHandle loadedConfigGetter;

    private ForgeConfigInternals1201() {
    }

    /** Whether {@code name} on {@code owner} is Forge's {@code ForgeConfigSpec.childConfig}. */
    public static boolean isChildConfig(Class<?> owner, String name) {
        return "childConfig".equals(name) && owner != null && ModConfigSpec.class.isAssignableFrom(owner);
    }

    /** The stand-in field of {@code childConfig}. */
    public static java.lang.reflect.Field childConfigField() {
        try {
            return ForgeConfigInternals1201.class.getField("childConfig");
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean isStandIn(java.lang.reflect.Field field) {
        return field.getDeclaringClass() == ForgeConfigInternals1201.class && field.getName().equals("childConfig");
    }

    /** {@code spec.childConfig}: the loaded config of the spec as a file config, or null while it is not loaded (as in Forge). */
    public static Config childConfig(Object spec) {
        IConfigSpec.ILoadedConfig loaded = loadedConfig(spec);
        if (loaded == null) return null;
        synchronized (VIEWS) {
            FileView view = VIEWS.get(spec);
            if (view == null || view.loaded != loaded) {
                view = new FileView(loaded, pathOf(loaded), spec instanceof ModConfigSpec s ? s : null);
                VIEWS.put(spec, view);
            }
            return view;
        }
    }

    /** {@code spec.childConfig} read in mod code (a field read the loader rewrote, or an {@code @Accessor}). */
    public static Config childConfig(ModConfigSpec spec) {
        return childConfig((Object) spec);
    }

    /** NeoForge's {@code ModConfigSpec.loadedConfig} (private). */
    static IConfigSpec.ILoadedConfig loadedConfig(Object spec) {
        if (!(spec instanceof ModConfigSpec s) || !s.isLoaded()) return null;
        try {
            MethodHandle getter = loadedConfigGetter;
            if (getter == null) {
                java.lang.reflect.Field f = ModConfigSpec.class.getDeclaredField("loadedConfig");
                f.setAccessible(true);
                loadedConfigGetter = getter = java.lang.invoke.MethodHandles.lookup().unreflectGetter(f);
            }
            return (IConfigSpec.ILoadedConfig) getter.invoke(s);
        } catch (Throwable e) {
            return null;
        }
    }

    /** The path of a loaded config ({@code LoadedConfig} is a package-private record of FML: read through its accessor). */
    static Path pathOf(IConfigSpec.ILoadedConfig loaded) {
        try {
            java.lang.reflect.Method m = loaded.getClass().getDeclaredMethod("path");
            m.setAccessible(true);
            return (Path) m.invoke(loaded);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Forge's {@code childConfig} as a {@code CommentedFileConfig} over NeoForge's loaded config. */
    static final class FileView extends CommentedConfigWrapper<CommentedConfig> implements CommentedFileConfig {
        final IConfigSpec.ILoadedConfig loaded;
        private final Path path;
        private final ModConfigSpec spec;

        FileView(IConfigSpec.ILoadedConfig loaded, Path path, ModConfigSpec spec) {
            super(loaded.config());
            this.loaded = loaded;
            this.path = path;
            this.spec = spec;
        }

        @Override
        public File getFile() {
            return path == null ? null : path.toFile();
        }

        @Override
        public Path getNioPath() {
            return path;
        }

        @Override
        public void save() {
            loaded.save();
        }

        @Override
        public void load() {
            if (path == null || !Files.exists(path)) return;
            TomlFormat.instance().createParser().parse(path, config, ParsingMode.REPLACE, com.electronwill.nightconfig.core.file.FileNotFoundAction.READ_NOTHING);
            // the spec's values cache what they read: they answer the file's values again, as after Forge's reload of a changed file
            if (spec != null) spec.afterReload();
        }

        @Override
        public void close() {
            // the file belongs to FML, which closes it
        }

        @Override
        public <R> R bulkCommentedUpdate(Function<? super CommentedConfig, R> action) {
            if (config instanceof ConcurrentCommentedConfig concurrent) return concurrent.bulkCommentedUpdate(action);
            synchronized (this) {
                return action.apply(config);
            }
        }

        @Override
        public <R> R bulkCommentedRead(Function<? super com.electronwill.nightconfig.core.UnmodifiableCommentedConfig, R> action) {
            if (config instanceof ConcurrentCommentedConfig concurrent) return concurrent.bulkCommentedRead(action);
            synchronized (this) {
                return action.apply(config);
            }
        }

        @Override
        public <R> R bulkRead(Function<? super com.electronwill.nightconfig.core.UnmodifiableConfig, R> action) {
            return bulkCommentedRead(action::apply);
        }

        @Override
        public <R> R bulkUpdate(Function<? super Config, R> action) {
            return bulkCommentedUpdate(action::apply);
        }

        @Override
        public ConcurrentCommentedConfig createSubConfig() {
            return config instanceof ConcurrentCommentedConfig concurrent ? concurrent.createSubConfig() : null;
        }
    }
}
