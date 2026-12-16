package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.stream.Stream;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.phys.AABB;

/**
 * Methods a 1.20.1 mod class leaves out because 1.20.1 did not ask for them, but which 1.21.1 declares abstract (or no longer implements in the
 * Minecraft class the mod extends). Two kinds of entries, both reached from loader tables:
 * <ul>
 *   <li>{@code mc-defaults.tsv}: the generated method calls a static helper here with the receiver (as Object) and the 1.21.1 parameters; the helper does
 *       what 1.20.1 did for such a class (the concrete 1.20.1 method of the Minecraft class, or the state a 1.20.1 world had: no tick freezing, one day
 *       time step per tick);</li>
 *   <li>{@code mc-bridges.tsv}: argument and result converters for methods whose 1.20.1 form the mod does have (map ids, recipe holders, loot table keys,
 *       vertex coordinates).</li>
 * </ul>
 * The loader adds a default only to a concrete class none of whose mod, library or Minecraft ancestors implements the method.
 */
public final class AbstractGaps1201 {
    private AbstractGaps1201() {}

    // ------------------------------------------------------------------ Level / ServerLevelData (mods' fake worlds and level data wrappers)

    private static final Map<Object, TickRateManager> TICK_RATES = Collections.synchronizedMap(new WeakHashMap<>());
    /** Per receiver: [day time fraction, day time per tick]; NeoForge's level data starts at 0 and -1 (= the vanilla speed). */
    private static final Map<Object, float[]> DAY_TIME = Collections.synchronizedMap(new WeakHashMap<>());

    /** {@code Level.tickRateManager()}: 1.20.1 had no tick freezing or sprinting; a manager that runs normally at 20 ticks per second, one per level. */
    public static TickRateManager tickRateManager(Object level) {
        return TICK_RATES.computeIfAbsent(level, l -> new TickRateManager());
    }

    private static volatile PotionBrewing fallbackBrewing;

    /**
     * {@code Level.potionBrewing()}: 1.20.1 kept the brewing recipes in static fields shared by every level, so a fake level answers the recipes of the
     * running game (the server's, else the client level's); before a world exists, the vanilla recipes.
     */
    public static PotionBrewing potionBrewing(Object level) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.potionBrewing();
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            PotionBrewing client = AbstractGaps1201Client.potionBrewing(level);
            if (client != null) return client;
        }
        PotionBrewing b = fallbackBrewing;
        if (b == null) fallbackBrewing = b = PotionBrewing.bootstrap(net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS);
        return b;
    }

    private static float[] dayTime(Object self) {
        return DAY_TIME.computeIfAbsent(self, s -> new float[] {0f, -1f});
    }

    public static float getDayTimeFraction(Object self) {
        return dayTime(self)[0];
    }

    public static void setDayTimeFraction(Object self, float fraction) {
        dayTime(self)[0] = fraction;
    }

    public static float getDayTimePerTick(Object self) {
        return dayTime(self)[1];
    }

    public static void setDayTimePerTick(Object self, float perTick) {
        dayTime(self)[1] = perTick;
    }

    /** {@code Level.getMapData(String)} took the saved-data key of the map ({@code map_N}). */
    public static String mapKey(MapId id) {
        return id == null ? null : id.key();
    }

    /** {@code Level.getFreeMapId()} answered the number. */
    public static MapId mapId(int id) {
        return new MapId(id);
    }

    // ------------------------------------------------------------------ LevelData (spawn position held as three coordinates in 1.20.1)

    private static final ClassValue<MethodHandle[]> SPAWN_GETTERS = new ClassValue<>() {
        @Override
        protected MethodHandle[] computeValue(Class<?> type) {
            return new MethodHandle[] {find(type, "getXSpawn", MethodType.methodType(int.class)), find(type, "getYSpawn", MethodType.methodType(int.class)),
                    find(type, "getZSpawn", MethodType.methodType(int.class))};
        }
    };

    private static final ClassValue<MethodHandle[]> SPAWN_SETTERS = new ClassValue<>() {
        @Override
        protected MethodHandle[] computeValue(Class<?> type) {
            MethodType i = MethodType.methodType(void.class, int.class);
            return new MethodHandle[] {find(type, "setXSpawn", i), find(type, "setYSpawn", i), find(type, "setZSpawn", i),
                    find(type, "setSpawnAngle", MethodType.methodType(void.class, float.class))};
        }
    };

    /** {@code LevelData.getSpawnPos()}: 1.20.1 level data answered {@code getXSpawn/getYSpawn/getZSpawn}. */
    public static BlockPos getSpawnPos(Object data) {
        MethodHandle[] g = SPAWN_GETTERS.get(data.getClass());
        try {
            int x = g[0] == null ? 0 : (int) g[0].invoke(data);
            int y = g[1] == null ? 0 : (int) g[1].invoke(data);
            int z = g[2] == null ? 0 : (int) g[2].invoke(data);
            return new BlockPos(x, y, z);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    /** {@code WritableLevelData.setSpawn(pos, angle)}: 1.20.1's default method set the three coordinates and the angle. */
    public static void setSpawn(Object data, BlockPos pos, float angle) {
        MethodHandle[] s = SPAWN_SETTERS.get(data.getClass());
        try {
            if (s[0] != null) s[0].invoke(data, pos.getX());
            if (s[1] != null) s[1].invoke(data, pos.getY());
            if (s[2] != null) s[2].invoke(data, pos.getZ());
            if (s[3] != null) s[3].invoke(data, angle);
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    // ------------------------------------------------------------------ entities and items

    /** {@code Animal.isFood(stack)}: concrete in 1.20.1, wheat. */
    public static boolean isFood(Object animal, ItemStack stack) {
        return stack.is(Items.WHEAT);
    }

    /**
     * {@code ProjectileWeaponItem.shootProjectile}: new in 1.21.1, called only by its {@code shoot} (which 1.20.1 code does not use): the bow's own
     * implementation.
     */
    public static void shootProjectile(Object weapon, LivingEntity shooter, Projectile projectile, int index, float velocity, float inaccuracy, float angle,
            LivingEntity target) {
        projectile.shootFromRotation(shooter, shooter.getXRot(), shooter.getYRot() + angle, 0.0F, velocity, inaccuracy);
    }

    /** {@code HangingEntity.defineSynchedData}: 1.20.1's was empty (item frames and paintings defined their own). */
    public static void defineSynchedData(Object entity, net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
    }

    private static final ThreadLocal<Boolean> IN_RECALC = new ThreadLocal<>();

    private static final ClassValue<Optional<Method>> DISABLED_RECALC = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != HangingEntity.class; c = c.getSuperclass()) {
                try {
                    Method m = c.getDeclaredMethod("mcc$disabled$recalculateBoundingBox");
                    m.setAccessible(true);
                    return Optional.of(m);
                } catch (NoSuchMethodException ignored) {
                    // further up
                } catch (RuntimeException e) {
                    return Optional.empty();
                }
            }
            return Optional.empty();
        }
    };

    private static final ClassValue<MethodHandle[]> HANGING_SIZE = new ClassValue<>() {
        @Override
        protected MethodHandle[] computeValue(Class<?> type) {
            MethodType i = MethodType.methodType(int.class);
            return new MethodHandle[] {find(type, "getWidth", i), find(type, "getHeight", i)};
        }
    };

    /**
     * {@code HangingEntity.calculateBoundingBox(pos, direction)}: 1.21.1 asks for the box and centres the entity in it; 1.20.1 had the entity's
     * {@code recalculateBoundingBox} set both. A mod's own {@code recalculateBoundingBox} (set aside by the loader, its 1.21.1 counterpart is final) runs
     * when the box asked for is the entity's own; otherwise, and for a mod without one, 1.20.1's formula from {@code getWidth()/getHeight()} (pixels).
     */
    public static AABB calculateBoundingBox(Object self, BlockPos pos, Direction direction) {
        HangingEntity entity = (HangingEntity) self;
        Optional<Method> own = DISABLED_RECALC.get(self.getClass());
        if (own.isPresent() && IN_RECALC.get() == null && pos.equals(entity.getPos()) && direction == entity.getDirection()) {
            IN_RECALC.set(Boolean.TRUE);
            try {
                own.get().invoke(self);
                return entity.getBoundingBox();
            } catch (ReflectiveOperationException e) {
                throw rethrow(e.getCause() != null ? e.getCause() : e);
            } finally {
                IN_RECALC.remove();
            }
        }
        MethodHandle[] size = HANGING_SIZE.get(self.getClass());
        int width, height;
        try {
            width = size[0] == null ? 16 : (int) size[0].invoke(self);
            height = size[1] == null ? 16 : (int) size[1].invoke(self);
        } catch (Throwable t) {
            throw rethrow(t);
        }
        return hangingBox(pos, direction, width, height);
    }

    /** 1.20.1 {@code HangingEntity.recalculateBoundingBox}, as a box (its centre is where 1.20.1 put the entity). */
    static AABB hangingBox(BlockPos pos, Direction direction, int width, int height) {
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.5D;
        double z = pos.getZ() + 0.5D;
        double offW = width % 32 == 0 ? 0.5D : 0.0D;
        double offH = height % 32 == 0 ? 0.5D : 0.0D;
        Direction side = direction.getCounterClockWise();
        x -= direction.getStepX() * 0.46875D;
        z -= direction.getStepZ() * 0.46875D;
        y += offH;
        x += offW * side.getStepX();
        z += offW * side.getStepZ();
        double dx = width, dy = height, dz = width;
        if (direction.getAxis() == Direction.Axis.Z) dz = 1.0D;
        else dx = 1.0D;
        dx /= 32.0D;
        dy /= 32.0D;
        dz /= 32.0D;
        return new AABB(x - dx, y - dy, z - dz, x + dx, y + dy, z + dz);
    }

    /** {@code ContainerSingleItem.getTheItem()}: 1.20.1 single-item containers implemented {@code getItem(0)}. */
    public static ItemStack getTheItem(Object container) {
        return ((Container) container).getItem(0);
    }

    public static void setTheItem(Object container, ItemStack stack) {
        ((Container) container).setItem(0, stack);
    }

    /** {@code ContainerEntity.setLootTable(ResourceKey)}: 1.20.1 chest vehicles held the table's location. */
    public static ResourceLocation lootTableLocation(ResourceKey<?> key) {
        return key == null ? null : key.location();
    }

    // ------------------------------------------------------------------ recipes

    /** A recipe holder's recipe (1.20.1 passed the recipe itself). */
    @SuppressWarnings("rawtypes")
    public static Recipe recipeValue(RecipeHolder holder) {
        return holder == null ? null : holder.value();
    }

    /** A recipe as the holder 1.21.1 hands around: its id (from the recipe manager or the recipe's own {@code getId}) and the recipe. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static RecipeHolder recipeHolder(Recipe recipe) {
        if (recipe == null) return null;
        ResourceLocation id = RecipeCompat.getId(recipe);
        return new RecipeHolder(id != null ? id : RoundCompat.UNKNOWN_RECIPE, recipe);
    }

    /** {@code CachedCheck.getRecipeFor}: an optional recipe as an optional holder. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Optional recipeHolderOptional(Optional recipe) {
        return recipe == null ? Optional.empty() : recipe.map(r -> recipeHolder((Recipe) r));
    }

    /** {@code RequirementsStrategy.createRequirements} answered the groups as an array. */
    public static AdvancementRequirements requirements(String[][] groups) {
        List<List<String>> out = new ArrayList<>(groups == null ? 0 : groups.length);
        if (groups != null) for (String[] g : groups) out.add(List.copyOf(Arrays.asList(g)));
        return new AdvancementRequirements(out);
    }

    // ------------------------------------------------------------------ other interfaces

    /** {@code VertexConsumer.addVertex(float...)}: the 1.20.1 {@code vertex(double...)} override gets the coordinates as doubles. */
    public static double toDouble(float f) {
        return f;
    }

    /**
     * {@code Holder.is(Holder)}: a mod's own holder (fake worlds, late-bound registry entries) is the same entry when the other holder has its key, or,
     * without a key, the same value (what 1.21.1's reference and direct holders answer).
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static boolean holderIs(Object self, Holder other) {
        if (other == self) return true;
        if (other == null) return false;
        Holder me = (Holder) self;
        Optional<ResourceKey> key = me.unwrapKey();
        if (key.isPresent()) return other.is(key.get());
        return me.value() == other.value();
    }

    private static final ComponentContents.Type<ComponentContents> LEGACY_CONTENTS = new ComponentContents.Type<>(new MapCodec<>() {
        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return Stream.empty();
        }

        @Override
        public <T> DataResult<ComponentContents> decode(DynamicOps<T> ops, MapLike<T> input) {
            return DataResult.error(() -> "A 1.20.1 mod's own component contents cannot be read");
        }

        @Override
        public <T> RecordBuilder<T> encode(ComponentContents input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            return prefix.withErrorsFrom(DataResult.error(() -> "A 1.20.1 mod's own component contents (" + input.getClass().getName() + ") cannot be written"));
        }
    }, "legacyconnector_contents");

    /**
     * {@code ComponentContents.type()}: a mod's own contents (spacers, images in tooltips) were never serializable in 1.20.1 either (the serializer threw for
     * them); a type whose codec reports that instead of throwing.
     */
    public static ComponentContents.Type<?> contentsType(Object self) {
        return LEGACY_CONTENTS;
    }

    /** {@code SkullBlock.Type.getSerializedName()}: 1.21.1 skull types are named; 1.20.1 ones were plain markers (an enum constant's lower-case name). */
    public static String skullTypeName(Object self) {
        if (self instanceof Enum<?> e) return e.name().toLowerCase(Locale.ROOT);
        return self.getClass().getName().toLowerCase(Locale.ROOT).replace('.', '_').replace('$', '_');
    }

    // ------------------------------------------------------------------ plumbing

    private static MethodHandle find(Class<?> type, String name, MethodType mt) {
        try {
            Method m = findMethod(type, name, mt.parameterArray());
            if (m == null || m.getReturnType() != mt.returnType()) return null;
            m.setAccessible(true);
            return MethodHandles.lookup().unreflect(m);
        } catch (IllegalAccessException | RuntimeException e) {
            return null;
        }
    }

    private static Method findMethod(Class<?> type, String name, Class<?>[] params) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredMethod(name, params);
            } catch (NoSuchMethodException ignored) {
                // superclass
            }
        }
        try {
            return type.getMethod(name, params);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static RuntimeException rethrow(Throwable t) {
        if (t instanceof RuntimeException r) return r;
        if (t instanceof Error e) throw e;
        return new IllegalStateException(t);
    }
}
