package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class CompatBufferBuilderTest {

    private static final class CapturingDraw implements Consumer<MeshData> {
        private MeshData drawn;

        @Override
        public void accept(MeshData mesh) {
            drawn = mesh;
        }
    }

    @Test
    void renderTypeCompatibilityPathSortsTranslucentQuadsBeforeDrawing() {
        CompatBufferBuilder builder = new CompatBufferBuilder(256);
        CapturingDraw draw = new CapturingDraw();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        builder.vertex(0.0, 0.0, 0.0);
        builder.vertex(1.0, 0.0, 0.0);
        builder.vertex(1.0, 1.0, 0.0);
        builder.vertex(0.0, 1.0, 0.0);

        try {
            CompatBufferBuilder.drawWithRenderType(builder, true, VertexSorting.DISTANCE_TO_ORIGIN, draw);

            assertNotNull(draw.drawn, "the draw callback must receive the built mesh");
            assertNotNull(draw.drawn.indexBuffer(), "translucent quad indices must be sorted before draw");
        } finally {
            if (draw.drawn != null) draw.drawn.close();
            builder.discard();
        }
    }

    @Test
    void nonSortingRenderTypeDrawsWithoutCreatingSortedIndices() {
        CompatBufferBuilder builder = new CompatBufferBuilder(256);
        CapturingDraw draw = new CapturingDraw();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        builder.vertex(0.0, 0.0, 0.0);
        builder.vertex(1.0, 0.0, 0.0);
        builder.vertex(1.0, 1.0, 0.0);
        builder.vertex(0.0, 1.0, 0.0);

        try {
            CompatBufferBuilder.drawWithRenderType(builder, false, VertexSorting.DISTANCE_TO_ORIGIN, draw);

            assertNotNull(draw.drawn, "the draw callback must receive the built mesh");
            org.junit.jupiter.api.Assertions.assertNull(draw.drawn.indexBuffer(),
                    "non-translucent layers should not allocate sorted quad indices");
        } finally {
            if (draw.drawn != null) draw.drawn.close();
            builder.discard();
        }
    }

    /** A mod builder that halves every vertex's alpha through 1.20.1's {@code color(r, g, b, a)} (a ghost-block renderer). */
    private static final class HalfAlpha extends CompatBufferBuilder {
        int fullVertices;

        HalfAlpha() {
            super(256);
        }

        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer color(int r, int g, int b, int a) {
            return super.color(r, g, b, a / 2);
        }

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            fullVertices++;
            super.vertex(x, y, z, r, g, b, a / 2, u, v, overlay, light, nx, ny, nz);
        }
    }

    private static int alphaOfFirstVertex(MeshData mesh) {
        java.nio.ByteBuffer data = mesh.vertexBuffer();
        return data.get(data.position() + 15) & 0xFF;
    }

    @Test
    void aSubclassOverrideOfColorSeesTheModernColorCalls() {
        HalfAlpha builder = new HalfAlpha();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < 4; i++) builder.addVertex(i, 0, 0).setColor(255, 255, 255, 200);
        MeshData mesh = builder.end();
        try {
            assertNotNull(mesh);
            org.junit.jupiter.api.Assertions.assertEquals(100, alphaOfFirstVertex(mesh), "setColor reaches the override of color(r, g, b, a)");
        } finally {
            mesh.close();
            builder.discard();
        }
    }

    @Test
    void theBlockRenderersPackedVertexGoesThroughTheFullLegacyVertex() {
        HalfAlpha builder = new HalfAlpha();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < 4; i++) builder.addVertex(i, 0, 0, 0xC8FFFFFF, 0, 0, 0, 0, 0, 1, 0);
        MeshData mesh = builder.end();
        try {
            org.junit.jupiter.api.Assertions.assertEquals(4, builder.fullVertices, "putBulkData's vertices reach vertex(x, y, z, r, g, b, a, ...)");
            assertTrue(Math.abs(alphaOfFirstVertex(mesh) - 100) <= 1, "half of 200 (float colour, as 1.20.1 wrote it)");
        } finally {
            mesh.close();
            builder.discard();
        }
    }

    @Test
    void legacyBuildingAliasTracksTheActiveBuffer() {
        CompatBufferBuilder builder = new CompatBufferBuilder(256);

        assertFalse(builder.building());
        assertFalse(builder.isBuilding());

        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);

        assertTrue(builder.building());
        assertTrue(builder.isBuilding());

        builder.discard();

        assertFalse(builder.building());
        assertFalse(builder.isBuilding());
    }
}
