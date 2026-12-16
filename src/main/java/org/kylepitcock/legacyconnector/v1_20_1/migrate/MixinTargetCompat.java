package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;

/**
 * Helpers of {@code mixin-targets.tsv}: the old arguments a 1.20.1 mixin handler expects, rebuilt from what the 1.21.1 target method passes
 * (see {@code TargetRemap} in the loader), and the Forge particle render call.
 */
public final class MixinTargetCompat {
    private MixinTargetCompat() {}

    /** The {@code PoseStack} parameter 1.21.1 dropped from {@code LevelRenderer.renderLevel} and {@code ParticleEngine.render}: an empty stack (the camera matrices are passed separately now). */
    public static PoseStack freshPoseStack() {
        return new PoseStack();
    }

    /** {@code renderLevel}'s {@code float partialTick}: the delta tracker's. */
    public static float partialTick(DeltaTracker tracker) {
        return tracker.getGameTimeDeltaPartialTick(false);
    }

    /** The old {@code float} colour channels of a packed ARGB {@code int} (1.21.1 passes one packed colour where 1.20.1 took four floats). */
    public static float colorRed(int argb) {
        return (argb >> 16 & 255) / 255.0F;
    }

    public static float colorGreen(int argb) {
        return (argb >> 8 & 255) / 255.0F;
    }

    public static float colorBlue(int argb) {
        return (argb & 255) / 255.0F;
    }

    public static float colorAlpha(int argb) {
        return (argb >>> 24) / 255.0F;
    }

    /** An {@code int} parameter 1.21.1 dropped (a tick count such as {@code ChatComponent.addMessage}'s): zero. */
    public static int zeroInt() {
        return 0;
    }

    /** The {@code CompoundTag} parameter 1.21.1 removed from {@code Mob.finalizeSpawn} (spawn-time entity data): none. */
    public static net.minecraft.nbt.CompoundTag nullTag() {
        return null;
    }

    /** {@code appendHoverText(ItemStack, Level, ...)} became {@code (ItemStack, Item.TooltipContext, ...)}: the context's level (null on the main menu, like before). */
    public static net.minecraft.world.level.Level levelOf(net.minecraft.world.item.Item.TooltipContext context) {
        return context.level();
    }

    /**
     * Forge 1.20.1's {@code Entity.updateFluidHeightAndDoFluidPushing(Predicate<FluidState>)} (which fluids to update) became NeoForge's no-argument method,
     * which updates every fluid type: a predicate that accepts every fluid.
     */
    public static java.util.function.Predicate<?> anyFluid() {
        return fluid -> true;
    }

    /** A {@code boolean} parameter 1.21.1 dropped: false. */
    public static boolean noFlag() {
        return false;
    }

    /** 1.20.1's {@code onDisconnect(Component reason)}: the reason of 1.21.1's {@code DisconnectionDetails}. */
    public static net.minecraft.network.chat.Component disconnectReason(net.minecraft.network.DisconnectionDetails details) {
        return details.reason();
    }

    /** 1.20.1 passed a {@code MobEffect}, 1.21.1 passes its holder. */
    public static net.minecraft.world.effect.MobEffect effectOf(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect) {
        return effect.value();
    }

    /**
     * A target that returned a value in 1.20.1 and returns void now: the old handler takes a {@code CallbackInfoReturnable}, made from the new target's
     * {@code CallbackInfo} (same id and cancellability, no value).
     */
    public static org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object> returnableOf(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        return new org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<>(ci.getId(), ci.isCancellable(), null);
    }

    /**
     * A returnable for a handler of an old boolean "did it break" result that now runs where the new target breaks the item ({@code breakAt}): the answer
     * starts as {@code true}, since the target is about to break it.
     */
    public static org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object> returnableBreaking(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        return new org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<>(ci.getId(), ci.isCancellable(), Boolean.TRUE);
    }

    /** After such a handler: an answer of {@code false} ("it did not break") skips the break; {@code true} lets the target go on. */
    public static void propagateBreak(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object> cir, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (Boolean.FALSE.equals(cir.getReturnValue()) && ci.isCancellable()) ci.cancel();
    }

    /** The {@code RandomSource} 1.20.1's {@code ItemStack.hurt} was given (the level's; 1.21.1 takes the level). */
    public static net.minecraft.util.RandomSource levelRandom(net.minecraft.server.level.ServerLevel level) {
        return level.getRandom();
    }

    /** The {@code ServerPlayer} (or null) 1.20.1 passed where 1.21.1 passes any living entity. */
    public static net.minecraft.server.level.ServerPlayer serverPlayerOf(net.minecraft.world.entity.LivingEntity entity) {
        return entity instanceof net.minecraft.server.level.ServerPlayer p ? p : null;
    }

    /** The entity id 1.20.1's {@code ClientLevel.addEntity(int, Entity)} was given (1.21.1 reads it from the entity). */
    public static int entityId(net.minecraft.world.entity.Entity entity) {
        return entity.getId();
    }

    /** The packet consumer 1.20.1's {@code ServerEntity.sendPairingData} was given: 1.21.1 passes NeoForge's acceptor of packets and payloads. */
    public static java.util.function.Consumer<net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener>> packetSink(
            net.neoforged.neoforge.network.bundle.PacketAndPayloadAcceptor<net.minecraft.network.protocol.game.ClientGamePacketListener> acceptor) {
        return acceptor::accept;
    }

    /** After the old handler ran: a cancelled returnable cancels the info (the return value of a void target is dropped). */
    public static void propagate(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object> cir, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (cir.isCancelled() && ci.isCancellable()) ci.cancel();
    }

    /** {@code renderLevel}'s {@code long finishNanoTime} (a frame limiter budget): gone in 1.21.1, no deadline. */
    public static long noTime() {
        return 0L;
    }

    /** The buffer source Forge's {@code ParticleEngine.render} took (the level renderer's). */
    public static MultiBufferSource.BufferSource particleBuffers() {
        return Minecraft.getInstance().renderBuffers().bufferSource();
    }

    /**
     * Forge 1.20.1's {@code ParticleEngine.render(PoseStack, BufferSource, LightTexture, Camera, float, Frustum)} drew the particles before the entities (the
     * opaque ones; the vanilla pass followed). 1.21.1's engine splits the passes itself by {@code ParticleRenderType.isTranslucent}: the call draws the
     * opaque types and the types of mods (which the 1.20.1 call drew too and filter themselves, like Photon's layers), vanilla's translucent ones come in the
     * level renderer's own passes.
     */
    public static void particleRenderOpaque(ParticleEngine engine, PoseStack poseStack, MultiBufferSource.BufferSource buffers, LightTexture light, Camera camera,
            float partialTick, Frustum frustum) {
        engine.render(light, camera, partialTick, frustum, type -> !type.isTranslucent() || !type.getClass().getName().startsWith("net.minecraft."));
    }

    /**
     * A mod particle's 1.20.1 {@code shouldCull()} (Forge's frustum switch of {@code ParticleEngine.render}) as the 1.21.1 render box: 1.21.1's engine culls by
     * {@code getRenderBoundingBox} alone, so a particle that opted out of culling gets an unbounded box; one that wants culling keeps its bounding box.
     */
    public static net.minecraft.world.phys.AABB renderBox(boolean shouldCull, Object particle) {
        return shouldCull ? ((net.minecraft.client.particle.Particle) particle).getBoundingBox() : net.minecraft.world.phys.AABB.INFINITE;
    }

    /** {@code BufferUploader.drawWithShader(RenderedBuffer)} of a builder that wrote no vertex: 1.21.1's {@code build()} answers null for it, 1.20.1's empty buffer drew nothing. */
    public static void uploadShader(com.mojang.blaze3d.vertex.MeshData mesh) {
        if (mesh != null) com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(mesh);
    }

    /** {@code BufferUploader.draw(RenderedBuffer)}, see {@link #uploadShader}. */
    public static void upload(com.mojang.blaze3d.vertex.MeshData mesh) {
        if (mesh != null) com.mojang.blaze3d.vertex.BufferUploader.draw(mesh);
    }

    /** 1.20.1 passed an {@code Enchantment}, 1.21.1 passes its holder ({@code ItemStack.enchant}, {@code EnchantRandomlyFunction.enchantItem}). */
    public static net.minecraft.world.item.enchantment.Enchantment enchantmentOf(net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment) {
        return enchantment.value();
    }

    /** 1.20.1 passed a {@code GameEvent}, 1.21.1 passes its holder ({@code ServerLevel.gameEvent}, the vibration users' {@code canReceiveVibration}). */
    public static net.minecraft.world.level.gameevent.GameEvent gameEventOf(net.minecraft.core.Holder<net.minecraft.world.level.gameevent.GameEvent> event) {
        return event.value();
    }

    /** 1.20.1 passed a {@code Recipe}, 1.21.1 passes its {@code RecipeHolder} (the recipe book, {@code handlePlaceRecipe}). */
    public static net.minecraft.world.item.crafting.Recipe<?> recipeOf(net.minecraft.world.item.crafting.RecipeHolder<?> holder) {
        return holder.value();
    }

    /** {@code Entity.changeDimension(ServerLevel)} became {@code changeDimension(DimensionTransition)}: the destination level the old handler was handed. */
    public static net.minecraft.server.level.ServerLevel destinationLevel(net.minecraft.world.level.portal.DimensionTransition transition) {
        return transition.newLevel();
    }

    /** {@code ClientChunkCache.drop(int, int)} became {@code drop(ChunkPos)}. */
    public static int chunkX(net.minecraft.world.level.ChunkPos pos) {
        return pos.x;
    }

    public static int chunkZ(net.minecraft.world.level.ChunkPos pos) {
        return pos.z;
    }

    private static final java.util.Set<String> PLUGIN_FAILURES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** A guarded mixin config plugin callback threw ({@code MixinPluginGuard1201}): logged once per callback, the callback answers "nothing applies". */
    public static void pluginFailed(Throwable error, String callback) {
        if (PLUGIN_FAILURES.add(callback)) {
            System.err.println("[LegacyConnector] mixin config plugin callback " + callback + " threw " + error + "; the mod's mixins of that config are skipped, the game continues");
            error.printStackTrace();
        }
    }

    /** The old {@code Map<Enchantment, Integer>} parameter of {@code EnchantmentHelper.setEnchantments}, rebuilt from 1.21.1's {@code ItemEnchantments}. */
    public static java.util.Map<LegacyEnchantment, Integer> enchantmentMap(net.minecraft.world.item.enchantment.ItemEnchantments enchantments) {
        java.util.Map<LegacyEnchantment, Integer> map = new java.util.LinkedHashMap<>();
        if (enchantments != null) for (var e : enchantments.entrySet()) map.put(LegacyEnchantment.of(e.getKey()), e.getIntValue());
        return map;
    }

    /** 1.20.1's {@code Player.disableShield(boolean becauseOfAxe)}: 1.21.1 disables a shield only for an axe hit, so the flag is always true. */
    public static boolean shieldDisabledByAxe() {
        return true;
    }

    /** After an old handler of a value-adapted target ran: a cancelled old returnable hands its converted value to the real one (see {@code TargetRemap.Entry.valueAdapted}). */
    public static void propagateValue(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object> old,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Object> current, Object converted) {
        if (old.isCancelled() && current.isCancellable() && converted != null) current.setReturnValue(converted);
    }

    /**
     * 1.20.1's {@code getPassengersRidingOffset()} / {@code getMountedHeightOffset()} (a {@code double}: the height of the seat above the vehicle's feet) as 1.21.1's
     * {@code getPassengerAttachmentPoint(...)} {@code Vec3}: its height. Null stays null (a {@code @Inject} at HEAD has no value yet).
     */
    public static Object attachmentToHeight(Object attachment) {
        return attachment instanceof net.minecraft.world.phys.Vec3 v ? (Object) v.y : null;
    }

    /** The reverse of {@link #attachmentToHeight}: the handler's height replaces the height of the real attachment point (which keeps its horizontal offset, zero when there is none yet). */
    public static Object heightToAttachment(Object height, Object original) {
        if (!(height instanceof Number n)) return null;
        net.minecraft.world.phys.Vec3 o = original instanceof net.minecraft.world.phys.Vec3 v ? v : net.minecraft.world.phys.Vec3.ZERO;
        return new net.minecraft.world.phys.Vec3(o.x, n.doubleValue(), o.z);
    }

    // 1.20.1's cape/elytra getters (PlayerInfo.getCapeLocation, AbstractClientPlayer.getCloakTextureLocation/getElytraTextureLocation/isCapeLoaded) became one PlayerSkin record (getSkin())

    private static net.minecraft.client.resources.PlayerSkin skin(Object o) {
        return o instanceof net.minecraft.client.resources.PlayerSkin s ? s : null;
    }

    private static Object withTextures(Object original, net.minecraft.resources.ResourceLocation cape, net.minecraft.resources.ResourceLocation elytra, boolean setCape, boolean setElytra) {
        net.minecraft.client.resources.PlayerSkin s = skin(original);
        if (s == null) return null;
        return new net.minecraft.client.resources.PlayerSkin(s.texture(), s.textureUrl(), setCape ? cape : s.capeTexture(), setElytra ? elytra : s.elytraTexture(), s.model(), s.secure());
    }

    public static Object capeOfSkin(Object skin) {
        return skin(skin) == null ? null : skin(skin).capeTexture();
    }

    public static Object skinWithCape(Object cape, Object original) {
        return cape instanceof net.minecraft.resources.ResourceLocation c ? withTextures(original, c, null, true, false) : null;
    }

    public static Object elytraOfSkin(Object skin) {
        return skin(skin) == null ? null : skin(skin).elytraTexture();
    }

    public static Object skinWithElytra(Object elytra, Object original) {
        return elytra instanceof net.minecraft.resources.ResourceLocation c ? withTextures(original, null, c, false, true) : null;
    }

    public static Object capeLoadedOfSkin(Object skin) {
        return skin(skin) == null ? null : (Object) (skin(skin).capeTexture() != null);
    }

    /** {@code isCapeLoaded()} answered false: the skin loses its cape; true leaves it as it is. */
    public static Object skinWithCapeLoaded(Object loaded, Object original) {
        return Boolean.FALSE.equals(loaded) ? withTextures(original, null, null, true, false) : null;
    }

    /** {@code Camera.getMaxZoom(double)} (1.20.1) became {@code getMaxZoom(float)}: the argument as the old double. */
    public static double floatToDouble(float value) {
        return value;
    }

    /** The old handler's double result as the new float result. */
    public static Object doubleToFloat(Object value, Object original) {
        return value instanceof Number n ? (Object) n.floatValue() : null;
    }

    /** The new float value as the old double (null stays null). */
    public static Object floatToDoubleBox(Object value) {
        return value instanceof Number n ? (Object) n.doubleValue() : null;
    }

    /**
     * {@code ModelBakery.bakeModels(BiFunction<ResourceLocation, Material, TextureAtlasSprite>)} (1.20.1) takes a {@code TextureGetter} in 1.21.1, which is
     * keyed by a {@code ModelResourceLocation}: the old function over it (a mod's model location as a standalone model location; the vanilla getter uses it
     * only to name the model in its missing-texture warning). Balm resolves the models its mods asked it to bake at the end of {@code bakeModels}.
     */
    public static java.util.function.BiFunction<net.minecraft.resources.ResourceLocation, net.minecraft.client.resources.model.Material,
            net.minecraft.client.renderer.texture.TextureAtlasSprite> spriteFunction(net.minecraft.client.resources.model.ModelBakery.TextureGetter getter) {
        return getter == null ? null : (location, material) -> getter.get(
                net.minecraft.client.resources.model.ModelResourceLocation.standalone(location), material);
    }
}
