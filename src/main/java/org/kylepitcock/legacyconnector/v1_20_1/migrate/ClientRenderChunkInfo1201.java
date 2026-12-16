package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;

/**
 * Stand-in for 1.20.1's {@code LevelRenderer.RenderChunkInfo}, the entries of {@code LevelRenderer.renderChunksInFrustum} (the sections drawn this frame).
 * 1.21.1 removed the class and keeps the sections themselves in {@code visibleSections}. Mods read the list to draw their own things per visible section
 * (block entities of a section: {@code info.chunk.getCompiledChunk().getRenderableBlockEntities()}); the class is renamed to this one and the field read
 * answers {@link #inFrustum}. The entries of that list carry only {@code chunk}: the culling graph's directions and step have no 1.21.1 counterpart
 * on a visible section. With a renderer that replaces vanilla's section rendering (Sodium, as Embeddium in 1.20.1), vanilla's list is empty and so is this one.
 * <p>
 * Mods that walk their own culling graph (a camera that renders another place) build entries themselves with the 1.20.1 constructor
 * {@code (chunk, sourceDirection, step)} and use the direction bits as 1.20.1's class did; those members are kept as they were.
 */
public final class ClientRenderChunkInfo1201 {
    public final SectionRenderDispatcher.RenderSection chunk;
    private byte sourceDirections;
    public byte directions;
    public final int step;

    public ClientRenderChunkInfo1201(SectionRenderDispatcher.RenderSection chunk) {
        this(chunk, null, 0);
    }

    /** 1.20.1's {@code RenderChunkInfo(chunk, sourceDirection, step)}: the direction it was reached from (null for the first) and its distance in steps. */
    public ClientRenderChunkInfo1201(SectionRenderDispatcher.RenderSection chunk, net.minecraft.core.Direction sourceDirection, int step) {
        this.chunk = chunk;
        if (sourceDirection != null) addSourceDirection(sourceDirection);
        this.step = step;
    }

    public void setDirections(byte current, net.minecraft.core.Direction direction) {
        this.directions = (byte) (this.directions | current | 1 << direction.ordinal());
    }

    public boolean hasDirection(net.minecraft.core.Direction direction) {
        return (this.directions & 1 << direction.ordinal()) > 0;
    }

    public void addSourceDirection(net.minecraft.core.Direction direction) {
        this.sourceDirections = (byte) (this.sourceDirections | 1 << direction.ordinal());
    }

    public boolean hasSourceDirection(int ordinal) {
        return (this.sourceDirections & 1 << ordinal) > 0;
    }

    public boolean hasSourceDirections() {
        return this.sourceDirections != 0;
    }

    /** Whether the section lies on an axis through the section at (x, y, z) (section coordinates), as 1.20.1 answered it. */
    public boolean isAxisAlignedWith(int x, int y, int z) {
        net.minecraft.core.BlockPos origin = this.chunk.getOrigin();
        int sx = origin.getX() / 16, sy = origin.getY() / 16, sz = origin.getZ() / 16;
        return x == sx || z == sz || y == sy;
    }

    @Override
    public int hashCode() {
        return this.chunk.getOrigin().hashCode();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ClientRenderChunkInfo1201 info && this.chunk.getOrigin().equals(info.chunk.getOrigin());
    }

    private static final MethodHandle VISIBLE_SECTIONS = visibleSections();

    private static MethodHandle visibleSections() {
        try {
            Field f = LevelRenderer.class.getDeclaredField("visibleSections");
            f.setAccessible(true);
            return MethodHandles.lookup().unreflectGetter(f);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** {@code levelRenderer.renderChunksInFrustum}: the sections 1.21.1 draws this frame, each as a 1.20.1 entry (a fresh list, read once per call). */
    @SuppressWarnings("unchecked")
    public static ObjectArrayList<ClientRenderChunkInfo1201> inFrustum(LevelRenderer renderer) {
        ObjectArrayList<ClientRenderChunkInfo1201> out = new ObjectArrayList<>();
        if (renderer == null || VISIBLE_SECTIONS == null) return out;
        try {
            ObjectArrayList<SectionRenderDispatcher.RenderSection> sections = (ObjectArrayList<SectionRenderDispatcher.RenderSection>) VISIBLE_SECTIONS.invoke(renderer);
            if (sections == null) return out;
            out.ensureCapacity(sections.size());
            for (SectionRenderDispatcher.RenderSection section : sections) out.add(new ClientRenderChunkInfo1201(section));
        } catch (Throwable ignored) {
            // the field moved: nothing drawn this frame for the mod, as with a replacing renderer
        }
        return out;
    }
}
