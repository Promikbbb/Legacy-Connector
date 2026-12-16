package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.util.function.Supplier;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;

/**
 * The fixed-function OpenGL state 1.17 removed (forward stage A1, 1.16.5 -> 1.17.1), translated to what replaced it:
 * <ul>
 *   <li>the current color ({@code color4f}) is the shader color;</li>
 *   <li>the GL model-view matrix ({@code pushMatrix}, {@code translatef}, ...) is {@link RenderSystem#getModelViewStack()}, applied after each change;</li>
 *   <li>the bound texture ({@code TextureManager.bind}) is shader texture 0;</li>
 *   <li>{@code BufferBuilder.begin(int glMode, format)} takes a {@link VertexFormat.Mode}, and the draw needs a shader: the one of the format, as
 *       1.17's own code picks it;</li>
 *   <li>alpha test, lighting, normal rescaling, shade model and color material have no state any more (the core shaders discard transparent
 *       fragments and light per vertex themselves): no-ops.</li>
 * </ul>
 */
public final class Render1165 {
    private Render1165() {}

    private static final int GL_POINTS = 0, GL_LINES = 1, GL_LINE_LOOP = 2, GL_LINE_STRIP = 3, GL_TRIANGLES = 4, GL_TRIANGLE_STRIP = 5,
            GL_TRIANGLE_FAN = 6, GL_QUADS = 7;
    private static final int GL_MODELVIEW = 0x1700;

    /** {@code glMatrixMode}: only the model-view matrix exists as state the layer can reach; the others are left alone. */
    private static int matrixMode = GL_MODELVIEW;

    // ------------------------------------------------------------------ color

    public static void color4f(float r, float g, float b, float a) {
        RenderSystem.setShaderColor(r, g, b, a);
    }

    public static void color3f(float r, float g, float b) {
        RenderSystem.setShaderColor(r, g, b, 1.0F);
    }

    // ------------------------------------------------------------------ texture

    /** {@code TextureManager.bind(location)}: the texture the next draw samples. */
    public static void bind(TextureManager manager, ResourceLocation location) {
        RenderSystem.setShaderTexture(0, location);
    }

    // ------------------------------------------------------------------ model-view matrix

    private static Matrix4fStack stack() {
        return RenderSystem.getModelViewStack();
    }

    private static boolean modelView() {
        return matrixMode == GL_MODELVIEW;
    }

    public static void pushMatrix() {
        if (!modelView()) return;
        stack().pushMatrix();
    }

    public static void popMatrix() {
        if (!modelView()) return;
        stack().popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    public static void translatef(float x, float y, float z) {
        if (!modelView()) return;
        stack().translate(x, y, z);
        RenderSystem.applyModelViewMatrix();
    }

    public static void translated(double x, double y, double z) {
        translatef((float) x, (float) y, (float) z);
    }

    public static void scalef(float x, float y, float z) {
        if (!modelView()) return;
        stack().scale(x, y, z);
        RenderSystem.applyModelViewMatrix();
    }

    public static void scaled(double x, double y, double z) {
        scalef((float) x, (float) y, (float) z);
    }

    /** {@code glRotatef(angle in degrees, axis)}; GL normalizes the axis, so the rotation does too. */
    public static void rotatef(float degrees, float x, float y, float z) {
        if (!modelView()) return;
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        if (length == 0.0F) return;
        stack().rotate((float) Math.toRadians(degrees), x / length, y / length, z / length);
        RenderSystem.applyModelViewMatrix();
    }

    public static void multMatrix(Matrix4f matrix) {
        if (!modelView()) return;
        stack().mul(matrix);
        RenderSystem.applyModelViewMatrix();
    }

    public static void loadIdentity() {
        if (!modelView()) return;
        stack().identity();
        RenderSystem.applyModelViewMatrix();
    }

    public static void matrixMode(int mode) {
        matrixMode = mode;
    }

    // ------------------------------------------------------------------ lighting and state that no longer exists

    /** {@code Lighting.turnBackOn()} (1.16's standard item lighting): the two item lights of 1.21.1. */
    public static void turnBackOn() {
        Lighting.setupFor3DItems();
    }

    /** {@code disableFog()}: 1.17's fog is shader state; turned off the way 1.17 code does it. */
    public static void noFog() {
        FogRenderer.setupNoFog();
    }

    /** A fixed-function switch 1.17 removed: nothing to do. */
    public static void none() {}

    public static void none(int a) {}

    public static void none(int a, float b) {}

    public static void none(float a, float b, float c) {}

    public static void none(int a, float b, float c) {}

    // ------------------------------------------------------------------ immediate drawing

    /** {@code BufferBuilder.begin(int glMode, VertexFormat)}: the mode as 1.17's enum, and the shader of the format (fixed function needed none). */
    public static void begin(CompatBufferBuilder builder, int glMode, VertexFormat format) {
        Supplier<ShaderInstance> shader = shaderFor(format);
        if (shader != null) RenderSystem.setShader(shader);
        builder.begin(mode(glMode, format), format);
    }

    static VertexFormat.Mode mode(int glMode, VertexFormat format) {
        boolean normal = format.contains(VertexFormatElement.NORMAL);
        return switch (glMode) {
            case GL_QUADS -> VertexFormat.Mode.QUADS;
            case GL_TRIANGLES -> VertexFormat.Mode.TRIANGLES;
            case GL_TRIANGLE_STRIP -> VertexFormat.Mode.TRIANGLE_STRIP;
            case GL_TRIANGLE_FAN -> VertexFormat.Mode.TRIANGLE_FAN;
            case GL_LINES -> normal ? VertexFormat.Mode.LINES : VertexFormat.Mode.DEBUG_LINES;
            case GL_LINE_STRIP, GL_LINE_LOOP -> normal ? VertexFormat.Mode.LINE_STRIP : VertexFormat.Mode.DEBUG_LINE_STRIP;
            // points have no 1.17 mode: drawn as line pieces rather than failing the frame
            case GL_POINTS -> VertexFormat.Mode.DEBUG_LINES;
            default -> throw new IllegalArgumentException("Unknown OpenGL primitive mode " + glMode);
        };
    }

    /** The core shader 1.17's own code uses with a format, or null (the mod's or the caller's current shader stays). */
    static Supplier<ShaderInstance> shaderFor(VertexFormat format) {
        if (format == DefaultVertexFormat.POSITION) return GameRenderer::getPositionShader;
        if (format == DefaultVertexFormat.POSITION_COLOR) return GameRenderer::getPositionColorShader;
        if (format == DefaultVertexFormat.POSITION_TEX) return GameRenderer::getPositionTexShader;
        if (format == DefaultVertexFormat.POSITION_TEX_COLOR) return GameRenderer::getPositionTexColorShader;
        if (format == DefaultVertexFormat.POSITION_COLOR_LIGHTMAP) return GameRenderer::getPositionColorLightmapShader;
        if (format == DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP) return GameRenderer::getPositionColorTexLightmapShader;
        if (format == DefaultVertexFormat.POSITION_COLOR_NORMAL) return GameRenderer::getRendertypeLinesShader;
        return null;
    }

    // ------------------------------------------------------------------ item rendering (1.17 added a random seed, 1.19.4 the level)

    public static void renderStatic(ItemRenderer renderer, ItemStack stack, ItemDisplayContext context, int light, int overlay, PoseStack pose,
            MultiBufferSource buffers) {
        renderer.renderStatic(stack, context, light, overlay, pose, buffers, Minecraft.getInstance().level, 0);
    }

    public static void renderStatic(ItemRenderer renderer, LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
            MultiBufferSource buffers, Level level, int light, int overlay) {
        renderer.renderStatic(entity, stack, context, leftHand, pose, buffers, level, light, overlay, entity == null ? 0 : entity.getId());
    }

    public static BakedModel getModel(ItemRenderer renderer, ItemStack stack, Level level, LivingEntity entity) {
        return renderer.getModel(stack, level, entity, 0);
    }

    // ------------------------------------------------------------------ renderer constructors (1.17: a provider context instead of the dispatcher)

    /** The context a 1.17+ block entity renderer is built with, for a legacy renderer built with the dispatcher. */
    public static BlockEntityRendererProvider.Context blockEntityContext(BlockEntityRenderDispatcher dispatcher) {
        Minecraft mc = Minecraft.getInstance();
        return new BlockEntityRendererProvider.Context(dispatcher != null ? dispatcher : mc.getBlockEntityRenderDispatcher(), mc.getBlockRenderer(),
                mc.getItemRenderer(), mc.getEntityRenderDispatcher(), mc.getEntityModels(), mc.font);
    }

    /** The context a 1.17+ entity renderer is built with, for a legacy renderer built with the dispatcher. */
    public static EntityRendererProvider.Context entityContext(EntityRenderDispatcher dispatcher) {
        Minecraft mc = Minecraft.getInstance();
        EntityRenderDispatcher d = dispatcher != null ? dispatcher : mc.getEntityRenderDispatcher();
        return new EntityRendererProvider.Context(d, mc.getItemRenderer(), mc.getBlockRenderer(), d.getItemInHandRenderer(), mc.getResourceManager(),
                mc.getEntityModels(), mc.font);
    }

    /** {@code new ItemStackTileEntityRenderer()}: 1.17's item renderer is built with the block entity dispatcher and the entity models. */
    public static BlockEntityRenderDispatcher itemRendererDispatcher() {
        return Minecraft.getInstance().getBlockEntityRenderDispatcher();
    }

    public static net.minecraft.client.model.geom.EntityModelSet itemRendererModels() {
        return Minecraft.getInstance().getEntityModels();
    }

    // ---- batch 4 (2026-12-14)

    /** {@code BlockEntityRenderDispatcher.instance} (static until 1.17): the game's dispatcher. */
    public static BlockEntityRenderDispatcher blockEntityDispatcher() {
        return Minecraft.getInstance().getBlockEntityRenderDispatcher();
    }

    /** {@code Minecraft.getItemInHandRenderer()} (1.16): the entity render dispatcher's since 1.17. */
    public static ItemInHandRenderer itemInHandRenderer(Minecraft mc) {
        return mc.getEntityRenderDispatcher().getItemInHandRenderer();
    }

    /**
     * Forge 36's {@code GuiUtils.drawHoveringText(poseStack, lines, mouseX, mouseY, screenWidth, screenHeight, maxTextWidth, font)}: the vanilla tooltip
     * (which wraps and keeps itself on screen) at the pose the caller drew with.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void drawHoveringText(PoseStack poseStack, List lines, int mouseX, int mouseY, int screenWidth, int screenHeight, int maxTextWidth, Font font) {
        if (lines == null || lines.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        g.pose().last().pose().mul(poseStack.last().pose());
        g.renderComponentTooltip(font, (List<? extends FormattedText>) lines, mouseX, mouseY, ItemStack.EMPTY);
        g.flush();
    }

    /** {@code MinecraftForgeClient.getRenderLayer()} (Forge 36, the layer a chunk was being built for): Forge 37 dropped it; null is "not known". */
    public static RenderType getRenderLayer() {
        return null;
    }

    /** {@code ForgeHooksClient.setRenderLayer(layer)}: nothing reads it any more. */
    public static void setRenderLayer(RenderType layer) {
    }

    /** {@code BlockRenderDispatcher.renderBlock(state, pose, buffers, light, overlay, modelData)} (Forge 36): the single-block render with every render type. */
    public static void renderBlock(net.minecraft.client.renderer.block.BlockRenderDispatcher dispatcher, net.minecraft.world.level.block.state.BlockState state,
            PoseStack pose, MultiBufferSource buffers, int light, int overlay, net.neoforged.neoforge.client.model.data.ModelData data) {
        dispatcher.renderSingleBlock(state, pose, buffers, light, overlay, data, null);
    }

    /** The seed 1.17 added to {@code renderAndDecorateItem(entity, stack, x, y)}: 0, as the game's own overload without a seed passed. */
    public static int noSeed() {
        return 0;
    }

    /** {@code renderAndDecorateItem(entity, stack, x, y)}: 1.17 added a seed (0, as the overload without one passed); drawn as the 1.19.2 layer draws it. */
    public static void renderAndDecorateItem(Object renderer, LivingEntity entity, ItemStack stack, int x, int y) {
        org.kylepitcock.legacyconnector.v1_19_2.migrate.Gui1192.renderAndDecorateItem(renderer, entity, stack, x, y, 0);
    }

    /** {@code ScreenEvent.Init.Post.addListener(widget)} (Forge 36 took a widget, NeoForge any listener). */
    public static void addListener(net.neoforged.neoforge.client.event.ScreenEvent.Init event, net.minecraft.client.gui.components.AbstractWidget widget) {
        event.addListener(widget);
    }

    /** Forge 36 {@code ForgeHooksClient.handlePerspective(model, transform, pose)}: the model's own transform (right hand, as Forge 36 had no hand). */
    public static net.minecraft.client.resources.model.BakedModel handlePerspective(net.minecraft.client.resources.model.BakedModel model,
            ItemDisplayContext context, PoseStack pose) {
        return net.neoforged.neoforge.client.ClientHooks.handleCameraTransforms(pose, model, context, false);
    }

    /** {@code BlockEntityRenderDispatcher.getFont()}: the game's font. */
    public static Font dispatcherFont(BlockEntityRenderDispatcher dispatcher) {
        return Minecraft.getInstance().font;
    }

    /** {@code LocalPlayer.chat(message)}: a command when it starts with '/', else a chat message. */
    public static void chat(net.minecraft.client.player.LocalPlayer player, String message) {
        if (message.startsWith("/")) player.connection.sendCommand(message.substring(1));
        else player.connection.sendChat(message);
    }

    /** Forge 36 {@code FMLClientSetupEvent.getMinecraftSupplier()}. */
    public static Supplier<Minecraft> minecraftSupplier(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        return Minecraft::getInstance;
    }

    /** {@code EntityRenderDispatcher.getFont()}: the game's font. */
    public static Font entityDispatcherFont(EntityRenderDispatcher dispatcher) {
        return Minecraft.getInstance().font;
    }

    // ---- batch 8 ------------------------------------------------------------------------------------------------------------------------------

    /** The root 1.16's {@code new HumanoidModel(scale)} built in code: the humanoid mesh inflated by {@code scale}, 64x32. */
    public static net.minecraft.client.model.geom.ModelPart humanoidRoot(float scale) {
        return humanoidRoot(scale, 0.0F, 64, 32);
    }

    /** {@code new HumanoidModel(scale, yOffset, texWidth, texHeight)}. */
    public static net.minecraft.client.model.geom.ModelPart humanoidRoot(float scale, float yOffset, int texWidth, int texHeight) {
        return net.minecraft.client.model.geom.builders.LayerDefinition.create(net.minecraft.client.model.HumanoidModel.createMesh(
                new net.minecraft.client.model.geom.builders.CubeDeformation(scale), yOffset), texWidth, texHeight).bakeRoot();
    }

    /** {@code new PlayerModel(scale, slim)}: the player mesh, 64x64. */
    public static net.minecraft.client.model.geom.ModelPart playerRoot(float scale, boolean slim) {
        return net.minecraft.client.model.geom.builders.LayerDefinition.create(net.minecraft.client.model.PlayerModel.createMesh(
                new net.minecraft.client.model.geom.builders.CubeDeformation(scale), slim), 64, 64).bakeRoot();
    }

    /** {@code new BookModel()}: the enchanting table's book. */
    public static net.minecraft.client.model.geom.ModelPart bookRoot() {
        return net.minecraft.client.model.BookModel.createBodyLayer().bakeRoot();
    }

    /** The baked entity model layers, for layers 1.17 gave them ({@code new ElytraLayer(parent)}). */
    public static net.minecraft.client.model.geom.EntityModelSet entityModels() {
        return Minecraft.getInstance().getEntityModels();
    }

    /** The held-item renderer, for {@code new ItemInHandLayer(parent)}. */
    public static net.minecraft.client.renderer.ItemInHandRenderer itemInHandRenderer() {
        return Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer();
    }

    private static final ClassValue<java.lang.invoke.MethodHandle> TOOLTIPS = new ClassValue<>() {
        @Override
        protected java.lang.invoke.MethodHandle computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != net.minecraft.client.gui.components.AbstractWidget.class; c = c.getSuperclass()) {
                try {
                    java.lang.reflect.Method m = c.getDeclaredMethod("renderToolTip", com.mojang.blaze3d.vertex.PoseStack.class, int.class, int.class);
                    m.setAccessible(true);
                    return java.lang.invoke.MethodHandles.lookup().unreflect(m);
                } catch (NoSuchMethodException ignored) {
                    // not this class: its super
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return null;
                }
            }
            return null;
        }
    };

    /**
     * {@code widget.renderToolTip(pose, mouseX, mouseY)}: 1.16's tooltip hook, which mods override and screens call for the hovered widget. The
     * widget's own override runs; the vanilla widgets draw their tooltips themselves since 1.19.3, so for them it does nothing.
     */
    public static void renderToolTip(net.minecraft.client.gui.components.AbstractWidget widget, com.mojang.blaze3d.vertex.PoseStack pose, int mouseX, int mouseY) {
        java.lang.invoke.MethodHandle h = TOOLTIPS.get(widget.getClass());
        if (h == null) return;
        try {
            h.invoke(widget, pose, mouseX, mouseY);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }

    /** {@code super.renderToolTip(...)}: 1.16's base widget drew nothing. */
    public static void noToolTip(Object widget, Object pose, int mouseX, int mouseY) {
    }

    // ---- batch 9 ------------------------------------------------------------------------------------------------------------------------------

    /** The random a sound takes since 1.19 ({@code new SimpleSoundInstance(...)} built one itself). */
    public static net.minecraft.util.RandomSource soundRandom() {
        return net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom();
    }

    /** Forge 36 {@code GuiUtils.preItemToolTip(stack)}: remembered the stack for the tooltip events, which carry it themselves now. */
    public static void preItemToolTip(net.minecraft.world.item.ItemStack stack) {
    }

    /** Forge 36 {@code GuiUtils.postItemToolTip()}. */
    public static void postItemToolTip() {
    }

    /** 1.16 {@code particle.init(pos)}: the tint of the block there, which 1.21's particle takes from its own position. */
    public static net.minecraft.client.particle.TerrainParticle particleAt(net.minecraft.client.particle.TerrainParticle particle, net.minecraft.core.BlockPos pos) {
        return particle;
    }

    /** 1.16 {@code new VertexBuffer(VertexFormat)}: 1.17+ takes {@code VertexBuffer.Usage} instead of the format. */
    public static com.mojang.blaze3d.vertex.VertexBuffer newVertexBuffer(com.mojang.blaze3d.vertex.VertexFormat format) {
        return new com.mojang.blaze3d.vertex.VertexBuffer(com.mojang.blaze3d.vertex.VertexBuffer.Usage.STATIC);
    }

    /** 1.16 {@code new Framebuffer(w, h, useDepth, clearError)}: 1.17+ made {@code RenderTarget} abstract and moved the concrete constructor to {@code TextureTarget}. */
    public static com.mojang.blaze3d.pipeline.RenderTarget newRenderTarget(int width, int height, boolean useDepth, boolean clearError) {
        return new com.mojang.blaze3d.pipeline.TextureTarget(width, height, useDepth, clearError);
    }
}
