package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.BlockPos;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Vec3i;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import org.joml.Vector3f;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Small 1.16.5 API whose shape 1.17 changed (forward stage A1, {@code forward/1.16.5/mc-calls.tsv}). */
public final class Misc1165 {
    private Misc1165() {}

    /** {@code Mth.sqrt(double)}: 1.17 kept only the float overload (1.16 answered a float for both). */
    public static float sqrt(double value) {
        return (float) Math.sqrt(value);
    }

    /** {@code Inventory.getCarried()}: since 1.17 the stack on the cursor belongs to the open menu. */
    public static ItemStack getCarried(Inventory inventory) {
        return inventory.player.containerMenu.getCarried();
    }

    public static void setCarried(Inventory inventory, ItemStack stack) {
        inventory.player.containerMenu.setCarried(stack);
    }

    /** Forge 36 {@code isAir(world, pos)}: 1.17 decides air by the block's properties only. */
    public static boolean isAir(BlockState state, BlockGetter level, BlockPos pos) {
        return state.isAir();
    }

    public static boolean isAir(Block block, BlockState state, BlockGetter level, BlockPos pos) {
        return state.isAir();
    }

    /** 1.16 {@code Slot.onTake} answered the stack it was given; 1.17's returns nothing. */
    public static ItemStack onTake(Slot slot, net.minecraft.world.entity.player.Player player, ItemStack stack) {
        slot.onTake(player, stack);
        return stack;
    }

    /** Forge 36's {@code IForgeBlock.hasTileEntity(state)} default: an {@code ITileEntityProvider} (1.17: {@code EntityBlock}) has one. */
    public static boolean baseHasTileEntity(Block block, BlockState state) {
        return block instanceof EntityBlock;
    }

    /** {@code block.hasTileEntity(state)}: the block's own override when a legacy class declares one. */
    public static boolean hasTileEntity(Block block, BlockState state) {
        java.lang.reflect.Method m = Harvest1165.override(block.getClass(), "hasTileEntity", BlockState.class);
        if (m == null) return baseHasTileEntity(block, state);
        try {
            return (Boolean) m.invoke(block, state);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Forge 36 {@code Entity.remove(keepData)}: kept data meant the entity was unloaded, not killed. */
    public static void remove(Entity entity, boolean keepData) {
        entity.remove(keepData ? Entity.RemovalReason.UNLOADED_TO_CHUNK : Entity.RemovalReason.DISCARDED);
    }

    /** The 1.16 field {@code Entity.removed}. */
    public static boolean isRemoved(Entity entity) {
        return entity.isRemoved();
    }

    /** A write of {@code Entity.removed = true}: the entity is discarded (1.17 removes with a reason); clearing it is not possible any more. */
    public static void setRemoved(Entity entity, boolean removed) {
        if (removed && !entity.isRemoved()) entity.discard();
    }

    // ------------------------------------------------------------------ menus

    /** 1.16 {@code clicked} answered the clicked slot's stack as it was before the click; 1.17's is void. */
    public static ItemStack clicked(net.minecraft.world.inventory.AbstractContainerMenu menu, int slotId, int button,
            net.minecraft.world.inventory.ClickType type, Player player) {
        ItemStack before = slotId >= 0 && slotId < menu.slots.size() ? menu.slots.get(slotId).getItem().copy() : ItemStack.EMPTY;
        menu.clicked(slotId, button, type, player);
        return before;
    }

    /** The value a {@code super.clicked(...)} answers in a legacy override (the caller rarely uses it). */
    public static ItemStack emptyStack() {
        return ItemStack.EMPTY;
    }

    // ---- batch 4 (2026-12-14): 1.17 API breaks the ATM 6 survey ranks next

    /** {@code CollisionContext.getEntity()}: since 1.17 only an entity's context has an entity (1.16 answered null for the empty one). */
    public static Entity collisionEntity(CollisionContext context) {
        return context instanceof EntityCollisionContext e ? e.getEntity() : null;
    }

    /** {@code DyeColor.getColorValue()}: the colour without alpha (1.21.1's texture diffuse colour carries an opaque alpha byte). */
    public static int dyeColorValue(DyeColor color) {
        return color.getTextureDiffuseColor() & 0xFFFFFF;
    }

    /** {@code RegistryAccess.createRegistry(key)} (1.16's {@code DynamicRegistries.getRegistry}): the registry of the access. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static WritableRegistry writableRegistry(RegistryAccess access, ResourceKey key) {
        Registry r = access.registryOrThrow(key);
        return r instanceof WritableRegistry w ? w : null;
    }

    /** {@code ChunkMap.getPlayers(pos, boundaryOnly)} answered a stream until 1.17. */
    public static Stream<ServerPlayer> players(ChunkMap map, ChunkPos pos, boolean boundaryOnly) {
        return map.getPlayers(pos, boundaryOnly).stream();
    }

    /** {@code LivingEntity.knockback(float, double, double)}: the strength is a double since 1.17. */
    public static void knockback(LivingEntity entity, float strength, double x, double z) {
        entity.knockback(strength, x, z);
    }

    /** {@code ForgeHooks.getBurnTime(stack)}: Forge 37 added the recipe type; null is "any furnace". */
    public static int burnTime(ItemStack stack) {
        return stack.getBurnTime(null);
    }

    /** {@code Vec3i.distSqr(x, y, z, useCenter)}: from the block's centre or its low corner. */
    public static double distSqr(Vec3i pos, double x, double y, double z, boolean useCenter) {
        return useCenter ? pos.distToCenterSqr(x, y, z) : pos.distToLowCornerSqr(x, y, z);
    }

    /** {@code new DustParticleOptions(r, g, b, scale)}: the colour is a vector since 1.17. */
    public static Vector3f vec3f(float x, float y, float z) {
        return new Vector3f(x, y, z);
    }

    /**
     * The state id of a slot packet built with the 1.16 constructor (1.17 added it). 0 matches no menu's state: the client's next click then carries
     * a stale id and the server answers with a full resync, as for any out-of-date client.
     */
    public static int unknownStateId() {
        return 0;
    }

    /** {@code block.getPickBlock(...)} (Forge 36): Forge 37's {@code getCloneItemStack}, which takes a level reader. */
    public static ItemStack getPickBlock(Block block, BlockState state, HitResult hit, BlockGetter level, BlockPos pos, Player player) {
        if (level instanceof LevelReader reader) return block.getCloneItemStack(state, hit, reader, pos, player);
        return new ItemStack(block);
    }

    /** {@code super.getPickBlock(...)}: Forge's default, the vanilla clone stack (not the override, which would call back here). */
    public static ItemStack getPickBlockDefault(Block block, BlockState state, HitResult hit, BlockGetter level, BlockPos pos, Player player) {
        if (level instanceof LevelReader reader) return state.getBlock().getCloneItemStack(reader, pos, state);
        return new ItemStack(block);
    }

    /** {@code block.removedByPlayer(...)} (Forge 36): Forge's {@code onDestroyedByPlayer} since 1.19, same parameters. */
    public static boolean removedByPlayer(Block block, BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        return block.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
    }

    /** {@code super.removedByPlayer(...)}: Forge's default (the block's destroy hook, then the fluid's block in its place). */
    public static boolean removedByPlayerDefault(Block block, BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        block.playerWillDestroy(level, pos, state, player);
        return level.setBlock(pos, fluid.createLegacyBlock(), level.isClientSide ? 11 : 3);
    }

    /** {@code item.showDurabilityBar(stack)} (Forge 36): 1.17's {@code isBarVisible}. */
    public static boolean showDurabilityBar(Item item, ItemStack stack) {
        return item.isBarVisible(stack);
    }

    /** {@code super.showDurabilityBar(stack)}: Forge 36's default. */
    public static boolean showDurabilityBarDefault(Item item, ItemStack stack) {
        return stack.isDamaged();
    }

    /** {@code item.getDurabilityForDisplay(stack)} (Forge 36, 0 = full, 1 = empty): from 1.17's bar width (0 to 13). */
    public static double getDurabilityForDisplay(Item item, ItemStack stack) {
        return 1.0 - item.getBarWidth(stack) / 13.0;
    }

    /** {@code super.getDurabilityForDisplay(stack)}: Forge 36's default, the damage share. */
    public static double getDurabilityForDisplayDefault(Item item, ItemStack stack) {
        return stack.getMaxDamage() <= 0 ? 0.0 : (double) stack.getDamageValue() / stack.getMaxDamage();
    }

    /** A legacy {@code getDurabilityForDisplay} result as 1.17's bar width. */
    public static int barWidth(double durability) {
        return Math.round(13.0F - (float) durability * 13.0F);
    }

    /** {@code item.getRGBDurabilityForDisplay(stack)} (Forge 36): 1.17's {@code getBarColor}. */
    public static int getRGBDurabilityForDisplay(Item item, ItemStack stack) {
        return item.getBarColor(stack);
    }

    /** {@code super.getRGBDurabilityForDisplay(stack)}: Forge 36's default, green to red by the damage share. */
    public static int getRGBDurabilityForDisplayDefault(Item item, ItemStack stack) {
        return Mth.hsvToRgb(Math.max(0.0F, (float) (1.0 - getDurabilityForDisplayDefault(item, stack))) / 3.0F, 1.0F, 1.0F);
    }

    /**
     * {@code DeferredWorkQueue.runLater(work)} (Forge 36, from a parallel setup event): Forge 37 made the queue per event ({@code enqueueWork}). The work
     * runs now, on the caller's thread; the future reports how it ended.
     */
    public static CompletableFuture<Void> runLater(Runnable work) {
        try {
            work.run();
            return CompletableFuture.completedFuture(null);
        } catch (Throwable t) {
            return CompletableFuture.failedFuture(t);
        }
    }

    /** {@code menu.slots} was typed as a plain list until 1.17 (a NonNullList since). */
    public static java.util.List<Slot> slots(net.minecraft.world.inventory.AbstractContainerMenu menu) {
        return menu.slots;
    }

    /** The damage source 1.19.4 added to {@code causeFallDamage}: an ordinary fall. */
    public static net.minecraft.world.damagesource.DamageSource fallSource(Object entity) {
        return ((Entity) entity).damageSources().fall();
    }

    // ---- loot number providers (1.17: NumberProvider; the 1.16 RandomIntGenerator, RandomValueBounds, ConstantIntValue) -------------------------

    /** A constant number of a 1.16 bound or count. */
    public static net.minecraft.world.level.storage.loot.providers.number.NumberProvider constant(float value) {
        return net.minecraft.world.level.storage.loot.providers.number.ConstantValue.exactly(value);
    }

    /** As {@link #constant(float)}, from an int count. */
    public static net.minecraft.world.level.storage.loot.providers.number.NumberProvider constantI(int value) {
        return net.minecraft.world.level.storage.loot.providers.number.ConstantValue.exactly(value);
    }

    /** {@code ConstantIntValue.exactly(int)}. */
    public static net.minecraft.world.level.storage.loot.providers.number.ConstantValue exactly(int value) {
        return net.minecraft.world.level.storage.loot.providers.number.ConstantValue.exactly(value);
    }

    /** An int argument where 1.17 takes a float. */
    public static float toFloat(int value) {
        return value;
    }

    /** {@code RandomValueBounds.getMin()}: the lower bound (a 1.16 bound is always constant). */
    public static float uniformMin(net.minecraft.world.level.storage.loot.providers.number.UniformGenerator bounds) {
        return constantOf(bounds.min());
    }

    /** {@code RandomValueBounds.getMax()}. */
    public static float uniformMax(net.minecraft.world.level.storage.loot.providers.number.UniformGenerator bounds) {
        return constantOf(bounds.max());
    }

    private static float constantOf(net.minecraft.world.level.storage.loot.providers.number.NumberProvider n) {
        return n instanceof net.minecraft.world.level.storage.loot.providers.number.ConstantValue c ? c.value() : 0F;
    }

    /** {@code getInt(Random)} of a 1.16 number (1.17 reads it from a loot context): drawn as 1.16 drew it. */
    public static int lootInt(net.minecraft.world.level.storage.loot.providers.number.NumberProvider n, Object random) {
        if (n instanceof net.minecraft.world.level.storage.loot.providers.number.UniformGenerator u) {
            int lo = Mth.floor(constantOf(u.min())), hi = Mth.floor(constantOf(u.max()));
            return lo >= hi ? lo : lo + nextInt(random, hi - lo + 1);
        }
        if (n instanceof net.minecraft.world.level.storage.loot.providers.number.BinomialDistributionGenerator b) {
            int count = 0, tries = Mth.floor(constantOf(b.n()));
            float p = constantOf(b.p());
            for (int i = 0; i < tries; i++) if (nextFloat(random) < p) count++;
            return count;
        }
        return Mth.floor(constantOf(n));
    }

    /** {@code getFloat(Random)} of a 1.16 number. */
    public static float lootFloat(net.minecraft.world.level.storage.loot.providers.number.NumberProvider n, Object random) {
        if (n instanceof net.minecraft.world.level.storage.loot.providers.number.UniformGenerator u) {
            float lo = constantOf(u.min()), hi = constantOf(u.max());
            return lo >= hi ? lo : nextFloat(random) * (hi - lo) + lo;
        }
        return n instanceof net.minecraft.world.level.storage.loot.providers.number.ConstantValue c ? c.value() : lootInt(n, random);
    }

    private static int nextInt(Object random, int bound) {
        return random instanceof net.minecraft.util.RandomSource r ? r.nextInt(bound) : ((java.util.Random) random).nextInt(bound);
    }

    private static float nextFloat(Object random) {
        return random instanceof net.minecraft.util.RandomSource r ? r.nextFloat() : ((java.util.Random) random).nextFloat();
    }

    // ---- 1.17 reshapes ------------------------------------------------------------------------------------------------------------------------

    /** {@code BucketPickup.takeLiquid(level, pos, state)}: 1.17 answers the filled bucket; the fluid is the bucket's. */
    public static net.minecraft.world.level.material.Fluid takeLiquid(net.minecraft.world.level.block.BucketPickup pickup,
            net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockState state) {
        ItemStack bucket = pickup.pickupBlock(null, level, pos, state);
        return bucket.getItem() instanceof net.minecraft.world.item.BucketItem b ? b.content : net.minecraft.world.level.material.Fluids.EMPTY;
    }

    /** Result of a legacy {@code takeLiquid} override as 1.17's {@code pickupBlock}: the fluid's bucket (empty for none). */
    public static ItemStack bucketOf(net.minecraft.world.level.material.Fluid fluid) {
        if (fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY) return ItemStack.EMPTY;
        Item bucket = fluid.getBucket();
        return bucket == null || bucket == net.minecraft.world.item.Items.AIR ? ItemStack.EMPTY : new ItemStack(bucket);
    }

    /** {@code ModList.getModFileById(id)}: Forge 36 typed the answer as the implementation class, which NeoForge's is. */
    public static net.neoforged.fml.loading.moddiscovery.ModFileInfo modFileById(net.neoforged.fml.ModList list, String modId) {
        return (net.neoforged.fml.loading.moddiscovery.ModFileInfo) list.getModFileById(modId);
    }

    /** {@code IForgeItem.getFontRenderer(stack)}: Forge 36's default, no font of the item's own (callers then use the game's). */
    public static Object noFont(Item item, ItemStack stack) {
        return null;
    }

    /** {@code BlockEntity.setPosition(pos)} (fixed at construction since 1.17; the layer's access transformer opens it). */
    public static void setPosition(net.minecraft.world.level.block.entity.BlockEntity be, BlockPos pos) {
        be.worldPosition = pos.immutable();
    }

    /** {@code Level.setBlockEntity(pos, be)}: 1.17 places a block entity at its own position, so the position is set first. */
    public static void setBlockEntity(Level level, BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity be) {
        if (be == null) {
            level.removeBlockEntity(pos);
            return;
        }
        if (!be.getBlockPos().equals(pos)) setPosition(be, pos);
        level.setBlockEntity(be);
    }

    /** {@code new BoundingBox(a, b)} (1.16): the box spanning both corners. */
    public static net.minecraft.world.level.levelgen.structure.BoundingBox box(Vec3i a, Vec3i b) {
        return net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(a, b);
    }

    /** {@code BoundingBox.createProper(x0, y0, z0, x1, y1, z1)}: the corners in either order. */
    public static net.minecraft.world.level.levelgen.structure.BoundingBox createProper(int x0, int y0, int z0, int x1, int y1, int z1) {
        return new net.minecraft.world.level.levelgen.structure.BoundingBox(Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1),
                Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1));
    }

    /** {@code box.expand(other)} (1.17: encapsulate, which answers the box). */
    public static void expand(net.minecraft.world.level.levelgen.structure.BoundingBox box, net.minecraft.world.level.levelgen.structure.BoundingBox other) {
        box.encapsulate(other);
    }

    /** {@code pos.distSqr(position, useCenter)}. */
    public static double distSqrPos(Vec3i pos, net.minecraft.core.Position p, boolean useCenter) {
        return useCenter ? pos.distToCenterSqr(p) : pos.distToLowCornerSqr(p.x(), p.y(), p.z());
    }

    /** {@code chunk.setBlockEntity(pos, be)}: as {@link #setBlockEntity}, for a chunk. */
    public static void chunkSetBlockEntity(net.minecraft.world.level.chunk.ChunkAccess chunk, BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity be) {
        if (be == null) {
            chunk.removeBlockEntity(pos);
            return;
        }
        if (!be.getBlockPos().equals(pos)) setPosition(be, pos);
        chunk.setBlockEntity(be);
    }

    /** {@code chunkSource.generator} (private since 1.17). */
    public static net.minecraft.world.level.chunk.ChunkGenerator generator(net.minecraft.server.level.ServerChunkCache cache) {
        return cache.getGenerator();
    }

    /** {@code new BoundingBox(box)} (1.16): a copy. */
    public static net.minecraft.world.level.levelgen.structure.BoundingBox copy(net.minecraft.world.level.levelgen.structure.BoundingBox b) {
        return new net.minecraft.world.level.levelgen.structure.BoundingBox(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
    }

    // ---- batch 6 ------------------------------------------------------------------------------------------------------------------------------

    /** {@code table.getRandomItems(context)}: the drops as a list (1.21.1 hands them to a consumer, split to stack size as before). */
    public static java.util.List<ItemStack> randomItems(net.minecraft.world.level.storage.loot.LootTable table, net.minecraft.world.level.storage.loot.LootContext context) {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        table.getRandomItems(context, out::add);
        return out;
    }

    /** Forge 36 {@code block.createTileEntity(state, world)}: the block's own block entity, without a place yet (origin; the world sets the real one). */
    public static net.minecraft.world.level.block.entity.BlockEntity createTileEntity(Block block, BlockState state, BlockGetter world) {
        return block instanceof EntityBlock entity ? entity.newBlockEntity(BlockPos.ZERO, state) : null;
    }

    /** The block state at a place, for calls 1.17 gave the state to ({@code stepOn}). */
    public static BlockState stateAt(Level level, BlockPos pos) {
        return level.getBlockState(pos);
    }

    /** {@code UniformInt.fixed(value)}: a range of one value. */
    public static net.minecraft.util.valueproviders.UniformInt fixed(int value) {
        return net.minecraft.util.valueproviders.UniformInt.of(value, value);
    }

    /**
     * 1.16's {@code UniformInt.codec(minBase, maxBase, maxSpread)}: a range whose base and spread are bounded. 1.17's int providers replaced it;
     * the data conversion writes 1.16's {@code {base, spread}} as a uniform provider (or a constant), read here within those bounds.
     */
    public static com.mojang.serialization.Codec<net.minecraft.util.valueproviders.UniformInt> uniformIntCodec(int minBase, int maxBase, int maxSpread) {
        return net.minecraft.util.valueproviders.IntProvider.codec(minBase, maxBase + maxSpread).xmap(
                p -> p instanceof net.minecraft.util.valueproviders.UniformInt u ? u
                        : net.minecraft.util.valueproviders.UniformInt.of(p.getMinValue(), p.getMaxValue()),
                u -> u);
    }

    /** Forge 36 {@code IForgeBlock.getBlock()} / {@code IForgeItemStack.getStack()} and the like: the object itself. */
    public static Object self(Object o) {
        return o;
    }

    /** {@code entity.maxUpStep} (1.20.5: the step height attribute). */
    public static float maxUpStep(Entity entity) {
        return entity.maxUpStep();
    }

    /** {@code entity.maxUpStep = height}: the base step height of a living entity (other entities have none to set). */
    public static void setMaxUpStep(Entity entity, float height) {
        if (entity instanceof LivingEntity living) {
            var attribute = living.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT);
            if (attribute != null) attribute.setBaseValue(height);
        }
    }

    /** {@code new TargetingConditions()} (1.16 {@code EntityPredicate}): 1.17's combat conditions, which the plain constructor was. */
    public static net.minecraft.world.entity.ai.targeting.TargetingConditions targeting() {
        return net.minecraft.world.entity.ai.targeting.TargetingConditions.forCombat();
    }

    /** {@code serverLevel.getEntities()} (a stream until 1.17). */
    public static Stream<Entity> entities(net.minecraft.server.level.ServerLevel level) {
        return java.util.stream.StreamSupport.stream(level.getAllEntities().spliterator(), false);
    }

    /** {@code chunkSource.isEntityTickingChunk(pos)}: a server chunk that ticks; a client one always did. */
    public static boolean isEntityTickingChunk(net.minecraft.world.level.chunk.ChunkSource source, ChunkPos pos) {
        return !(source instanceof net.minecraft.server.level.ServerChunkCache cache) || cache.isPositionTicking(pos.toLong());
    }

    // ---- batch 7 ------------------------------------------------------------------------------------------------------------------------------

    /** {@code CauldronBlock.LEVEL}: the water level moved to the water cauldron in 1.17 (1 to 3; an empty cauldron is its own block). */
    public static net.minecraft.world.level.block.state.properties.IntegerProperty cauldronLevel() {
        return net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL;
    }

    /** {@code cauldron.setWaterLevel(level, pos, state, n)}: the empty cauldron for 0, else the water cauldron at that level. */
    public static void setWaterLevel(Block cauldron, Level level, BlockPos pos, BlockState state, int n) {
        BlockState next = n <= 0 ? net.minecraft.world.level.block.Blocks.CAULDRON.defaultBlockState()
                : net.minecraft.world.level.block.Blocks.WATER_CAULDRON.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, Mth.clamp(n, 1, 3));
        level.setBlock(pos, next, 2);
        level.updateNeighbourForOutputSignal(pos, next.getBlock());
    }

    /** Forge 36 {@code item.getItemStackLimit(stack)}: the stack's size limit (a data component since 1.20.5). */
    public static int stackLimit(Item item, ItemStack stack) {
        return stack.getMaxStackSize();
    }

    /** {@code super.getItemStackLimit(stack)}: Forge 36's default, the item's own limit. */
    public static int defaultStackLimit(Item item, ItemStack stack) {
        return item.getDefaultMaxStackSize();
    }

    /** {@code AbstractContainerMenu.consideredTheSameItem(a, b)}: same item and same data. */
    public static boolean sameItem(ItemStack a, ItemStack b) {
        return ItemStack.isSameItemSameComponents(a, b);
    }

    /** {@code be.clearCache()}: 1.16 dropped the cached block state; 1.17 keeps it current, nothing to drop. */
    public static void clearCache(Object be) {
    }

    /** {@code type.isValid(block)} (1.17: by state). */
    public static boolean isValid(net.minecraft.world.level.block.entity.BlockEntityType<?> type, Block block) {
        return type.isValid(block.defaultBlockState());
    }

    /** {@code Entity.getHorizontalDistanceSqr(vec)}. */
    public static double horizontalDistanceSqr(net.minecraft.world.phys.Vec3 vec) {
        return vec.horizontalDistanceSqr();
    }

    /** {@code Player.createPlayerUUID(profile)}. */
    public static java.util.UUID playerUuid(com.mojang.authlib.GameProfile profile) {
        java.util.UUID id = profile.getId();
        return id != null ? id : net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(profile.getName());
    }

    /** {@code GameProfileCache.get(name)} (an Optional since 1.17). */
    public static com.mojang.authlib.GameProfile profile(net.minecraft.server.players.GameProfileCache cache, String name) {
        return cache.get(name).orElse(null);
    }

    /** {@code GameProfileCache.get(uuid)}. */
    public static com.mojang.authlib.GameProfile profile(net.minecraft.server.players.GameProfileCache cache, java.util.UUID id) {
        return cache.get(id).orElse(null);
    }

    /** {@code MobEffectUtil.formatDuration(effect, factor)}: the text (a component at the normal tick rate since 1.20.3). */
    public static String formatDuration(net.minecraft.world.effect.MobEffectInstance effect, float factor) {
        return net.minecraft.world.effect.MobEffectUtil.formatDuration(effect, factor, 20F).getString();
    }

    /** Forge 36 {@code BreakSpeed.getPos()} (an Optional since Forge 41). */
    public static BlockPos breakSpeedPos(net.neoforged.neoforge.event.entity.player.PlayerEvent.BreakSpeed event) {
        return event.getPosition().orElse(null);
    }

    /** {@code SpawnData.getTag()}. */
    public static net.minecraft.nbt.CompoundTag spawnTag(net.minecraft.world.level.SpawnData data) {
        return data.entityToSpawn();
    }

    /** {@code LootPool.Builder.bonusRolls(min, max)}. */
    public static net.minecraft.world.level.storage.loot.LootPool.Builder bonusRolls(net.minecraft.world.level.storage.loot.LootPool.Builder builder, float min, float max) {
        return builder.setBonusRolls(net.minecraft.world.level.storage.loot.providers.number.UniformGenerator.between(min, max));
    }

    /** {@code new WorldgenRandom()}: a legacy random of a fresh seed. */
    public static net.minecraft.world.level.levelgen.WorldgenRandom worldgenRandom() {
        return new net.minecraft.world.level.levelgen.WorldgenRandom(new net.minecraft.world.level.levelgen.LegacyRandomSource(net.minecraft.world.level.levelgen.RandomSupport.generateUniqueSeed()));
    }

    /** {@code new WorldgenRandom(seed)}: the legacy random 1.16 was. */
    public static net.minecraft.world.level.levelgen.WorldgenRandom worldgenRandom(long seed) {
        return new net.minecraft.world.level.levelgen.WorldgenRandom(new net.minecraft.world.level.levelgen.LegacyRandomSource(seed));
    }

    /** {@code templates.get(id)}: the template or null (an Optional since 1.17). */
    public static net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate template(
            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager manager, net.minecraft.resources.ResourceLocation id) {
        return manager.get(id).orElse(null);
    }

    /** {@code player.refreshContainer(menu)}: the whole menu to the client. */
    public static void refreshContainer(ServerPlayer player, net.minecraft.world.inventory.AbstractContainerMenu menu) {
        menu.sendAllDataToRemote();
    }

    /** {@code fluid.getTags()}: the ids of its tags. */
    public static java.util.Set<net.minecraft.resources.ResourceLocation> fluidTags(net.minecraft.world.level.material.Fluid fluid) {
        return fluid.builtInRegistryHolder().tags().map(net.minecraft.tags.TagKey::location).collect(java.util.stream.Collectors.toSet());
    }

    // ---- batch 8 ------------------------------------------------------------------------------------------------------------------------------

    /** Forge 36 {@code new EnderTeleportEvent(entity, x, y, z, damage)}: NeoForge's ender teleport event (it has no damage). */
    public static net.neoforged.neoforge.event.entity.EntityTeleportEvent enderTeleport(net.minecraft.world.entity.LivingEntity entity,
            double x, double y, double z, float damage) {
        return new net.neoforged.neoforge.event.entity.EntityTeleportEvent.EnderEntity(entity, x, y, z);
    }

    /** Forge 36 {@code EnderTeleportEvent.getEntityLiving()}: the teleporting entity when it is a living one. */
    public static net.minecraft.world.entity.LivingEntity teleportingEntity(net.neoforged.neoforge.event.entity.EntityTeleportEvent event) {
        return event.getEntity() instanceof net.minecraft.world.entity.LivingEntity living ? living : null;
    }

    // ---- batch 9 ------------------------------------------------------------------------------------------------------------------------------

    /** Forge 36 {@code AddReloadListenerEvent.getDataPackRegistries()}. */
    public static ServerResources1165 serverResources(net.neoforged.neoforge.event.AddReloadListenerEvent event) {
        return new ServerResources1165(event.getServerResources(), null);
    }

    /** Forge 36 {@code MinecraftServer.getDataPackRegistries()}. */
    public static ServerResources1165 serverResourcesOf(net.minecraft.server.MinecraftServer server) {
        return new ServerResources1165(null, server);
    }

    /** 1.16 {@code WorldgenRandom.setBaseChunkSeed(x, z)}. */
    public static long baseChunkSeed(net.minecraft.world.level.levelgen.WorldgenRandom random, int x, int z) {
        long seed = (long) x * 341873128712L + (long) z * 132897987541L;
        random.setSeed(seed);
        return seed;
    }

    /** 1.16 {@code WorldgenRandom.setFeatureSeed(seed, index, step)}: the seed set (1.17 answers nothing). */
    public static long featureSeed(net.minecraft.world.level.levelgen.WorldgenRandom random, long base, int index, int step) {
        long seed = base + (long) index + (long) (10000 * step);
        random.setSeed(seed);
        return seed;
    }

    /** 1.16 {@code WorldgenRandom.setLargeFeatureSeed(seed, x, z)}: the seed set. */
    public static long largeFeatureSeed(net.minecraft.world.level.levelgen.WorldgenRandom random, long base, int x, int z) {
        random.setSeed(base);
        long a = random.nextLong();
        long b = random.nextLong();
        long seed = (long) x * a ^ (long) z * b ^ base;
        random.setSeed(seed);
        return seed;
    }

    /** 1.16 {@code WorldgenRandom.seedSlimeChunk(x, z, worldSeed, salt)}: the slime chunk random 1.16 made. */
    public static java.util.Random slimeChunkRandom(int x, int z, long worldSeed, long salt) {
        return new java.util.Random(worldSeed + (long) (x * x * 4987142) + (long) (x * 5947611) + (long) (z * z) * 4392871L + (long) (z * 389711) ^ salt);
    }

    /** The octaves 1.16 gave as a stream ({@code new PerlinSimplexNoise(random, IntStream)}). */
    public static java.util.List<Integer> octaves(java.util.stream.IntStream octaves) {
        return octaves.boxed().toList();
    }

    /** 1.16 {@code new SpawnData(weight, entity)}: the entity to spawn (the weight moved to the spawner's list in 1.17). */
    public static net.minecraft.world.level.SpawnData spawnData(int weight, net.minecraft.nbt.CompoundTag entity) {
        return new net.minecraft.world.level.SpawnData(entity, java.util.Optional.empty(), java.util.Optional.empty());
    }

    /** 1.16 {@code new SpawnData(saved)}: from the tag {@link #spawnDataSave} writes. */
    public static net.minecraft.world.level.SpawnData spawnDataFrom(net.minecraft.nbt.CompoundTag saved) {
        return spawnData(saved.getInt("Weight"), saved.getCompound("Entity"));
    }

    /** 1.16 {@code spawnData.save()}: its weight (1) and entity. */
    public static net.minecraft.nbt.CompoundTag spawnDataSave(net.minecraft.world.level.SpawnData data) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.put("Entity", data.entityToSpawn());
        tag.putInt("Weight", 1);
        return tag;
    }

    /** 1.16 {@code spawnData.weight}: a single entry weighs 1. */
    public static int spawnDataWeight(net.minecraft.world.level.SpawnData data) {
        return 1;
    }

    // ---- batch 10: found by the first 1.16.5 server run

    /** 1.16's tree builder {@code heightmap(type)} and {@code maxWaterDepth(n)}: 1.17 trees have neither (dropped; the builder goes on). */
    public static net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration.TreeConfigurationBuilder treeSettingDropped(
            net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration.TreeConfigurationBuilder builder, Object ignored) {
        return builder;
    }

    public static net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration.TreeConfigurationBuilder treeSettingDropped(
            net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration.TreeConfigurationBuilder builder, int ignored) {
        return builder;
    }

    /** Forge 36 {@code FMLHandshakeHandler.indexFirst/biConsumerFor(ThreeConsumer)}: the handler's consumer of a login message. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static java.util.function.BiConsumer handshake(ThreeConsumer1165 consumer) {
        return legacyconnector.v1_20_1.net.minecraftforge.network.HandshakeHandler.biConsumerFor((h, m, c) -> consumer.accept(h, m, c));
    }

    /**
     * 1.16 {@code IRecipeType.register("modid:name")}: the id as written ({@code new ResourceLocation(key)}); 1.21.1's {@code RecipeType.register} puts
     * every name under {@code minecraft:}, so {@code "modid:name"} became an invalid {@code minecraft:modid:name}. Registered late like the layer's other
     * vanilla registry writes; the type's {@code toString} is the key, as in 1.16.
     */
    public static <T extends net.minecraft.world.item.crafting.Recipe<?>> net.minecraft.world.item.crafting.RecipeType<T> recipeType(String key) {
        net.minecraft.world.item.crafting.RecipeType<T> type = new net.minecraft.world.item.crafting.RecipeType<>() {
            @Override
            public String toString() {
                return key;
            }
        };
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.MiscCompat.registerLate(net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE,
                net.minecraft.resources.ResourceLocation.parse(key), type);
    }

    /** Forge 36's {@code DyeColor.getTag()} (the item tag of the dye, {@code forge:dyes/<color>}): NeoForge's dye tag of that colour. */
    public static org.kylepitcock.legacyconnector.v1_17_1.migrate.Tag1171.Named<Item> dyeTag(DyeColor color) {
        return new org.kylepitcock.legacyconnector.v1_17_1.migrate.NamedTag1171<>(color.getTag());
    }

    /** 1.16 {@code new ResourceLocation(String[] parts)} (a subclass's super call): an empty namespace is {@code minecraft}. */
    public static String rlNamespace(String[] parts) {
        return parts[0] == null || parts[0].isEmpty() ? "minecraft" : parts[0];
    }

    public static String rlPath(String[] parts) {
        return parts[1];
    }

    /**
     * {@code ForgeConfigSpec.Builder.comment(...)} with nothing but blank lines: Forge 36 wrote an empty comment, NeoForge refuses the option ("comprises
     * entirely of blank lines/whitespace"). Such a comment is left out; any other goes on as written.
     */
    public static net.neoforged.neoforge.common.ModConfigSpec.Builder configComment(net.neoforged.neoforge.common.ModConfigSpec.Builder builder, String comment) {
        return comment == null || comment.isBlank() ? builder : builder.comment(comment);
    }

    public static net.neoforged.neoforge.common.ModConfigSpec.Builder configComment(net.neoforged.neoforge.common.ModConfigSpec.Builder builder, String[] comment) {
        if (comment == null) return builder;
        for (String line : comment) if (line != null && !line.isBlank()) return builder.comment(comment);
        return builder;
    }

    /** 1.16's {@code Block.box} (pixels): inverted bounds gave an empty shape, where 1.17 throws. */
    public static net.minecraft.world.phys.shapes.VoxelShape box(double x1, double y1, double z1, double x2, double y2, double z2) {
        return net.minecraft.world.phys.shapes.Shapes.create(x1 / 16.0, y1 / 16.0, z1 / 16.0, x2 / 16.0, y2 / 16.0, z2 / 16.0);
    }

    /** 1.16's {@code Shapes.box} (block units): inverted bounds gave an empty shape, where 1.17 throws. */
    public static net.minecraft.world.phys.shapes.VoxelShape shapesBox(double x1, double y1, double z1, double x2, double y2, double z2) {
        return net.minecraft.world.phys.shapes.Shapes.create(x1, y1, z1, x2, y2, z2);
    }

    /** 1.16's {@code Item.Properties.durability(n)}: 0 meant not damageable (and a stack of one, until {@code stacksTo}); 1.21 would mark it damageable. */
    public static net.minecraft.world.item.Item.Properties durability(net.minecraft.world.item.Item.Properties properties, int maxDamage) {
        return maxDamage <= 0 ? properties.stacksTo(1) : properties.durability(maxDamage);
    }

    /**
     * 1.16's static {@code Level.isInWorldBounds(pos)} (1.17 made it an instance method over the level's own height): inside the world border's
     * 30 million blocks and within the widest height a 1.21 level can have (the level is not known here; 1.16 had 0 to 255).
     */
    public static boolean isInWorldBounds(net.minecraft.core.BlockPos pos) {
        return !isOutsideBuildHeight(pos) && pos.getX() >= -30000000 && pos.getZ() >= -30000000 && pos.getX() < 30000000 && pos.getZ() < 30000000;
    }

    /** 1.16's static {@code Level.isOutsideBuildHeight(pos)}: outside the widest height a 1.21 level can have. */
    public static boolean isOutsideBuildHeight(net.minecraft.core.BlockPos pos) {
        return isOutsideBuildHeight(pos.getY());
    }

    /** 1.16's static {@code Level.isOutsideBuildHeight(y)}. */
    public static boolean isOutsideBuildHeight(int y) {
        return y < net.minecraft.world.level.dimension.DimensionType.MIN_Y || y > net.minecraft.world.level.dimension.DimensionType.MAX_Y;
    }

    /** 1.16's {@code ArmorItem.slot}: the armor's equipment slot. */
    public static net.minecraft.world.entity.EquipmentSlot armorSlot(net.minecraft.world.item.ArmorItem item) {
        return item.getEquipmentSlot();
    }

    /**
     * Forge 36's {@code BannerPattern.create(enumName, fileName, hashName, hasPatternItem)}: a pattern whose asset is 1.16's texture name (1.16 read
     * {@code textures/entity/banner/<fileName>.png} in the minecraft namespace) and whose translation key is 1.16's
     * {@code block.minecraft.banner.<fileName>}. 1.21 patterns are data: this one is not in the banner pattern registry, so it is not offered on looms.
     */
    public static net.minecraft.world.level.block.entity.BannerPattern bannerPattern(String enumName, String fileName, String hashName, boolean hasPatternItem) {
        return new net.minecraft.world.level.block.entity.BannerPattern(net.minecraft.resources.ResourceLocation.withDefaultNamespace(fileName),
                "block.minecraft.banner." + fileName);
    }
}
