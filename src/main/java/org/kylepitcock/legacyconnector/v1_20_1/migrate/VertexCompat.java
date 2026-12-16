package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The 1.20.1 {@link VertexConsumer} calls ({@code vertex(..).color(..).uv(..).endVertex()}) on a 1.21.1 consumer ({@code addVertex}/{@code setColor}/...,
 * the vertex is finished by the next {@code addVertex} or by building). The loader redirects every call on a {@code VertexConsumer} here, receiver first.
 */
public final class VertexCompat {
    private VertexCompat() {}

    public static VertexConsumer vertex(VertexConsumer c, double x, double y, double z) {
        return c.addVertex((float) x, (float) y, (float) z);
    }

    public static VertexConsumer vertex(VertexConsumer c, Matrix4f pose, float x, float y, float z) {
        return c.addVertex(pose, x, y, z);
    }

    public static VertexConsumer color(VertexConsumer c, int r, int g, int b, int a) {
        return c.setColor(r, g, b, a);
    }

    public static VertexConsumer color(VertexConsumer c, float r, float g, float b, float a) {
        return c.setColor(r, g, b, a);
    }

    public static VertexConsumer color(VertexConsumer c, int argb) {
        return c.setColor(argb);
    }

    public static VertexConsumer uv(VertexConsumer c, float u, float v) {
        return c.setUv(u, v);
    }

    public static VertexConsumer uv2(VertexConsumer c, int u, int v) {
        return c.setUv2(u, v);
    }

    public static VertexConsumer uv2(VertexConsumer c, int packedLight) {
        return c.setLight(packedLight);
    }

    public static VertexConsumer overlayCoords(VertexConsumer c, int u, int v) {
        return c.setUv1(u, v);
    }

    public static VertexConsumer overlayCoords(VertexConsumer c, int packedOverlay) {
        return c.setOverlay(packedOverlay);
    }

    public static VertexConsumer normal(VertexConsumer c, float x, float y, float z) {
        return c.setNormal(x, y, z);
    }

    public static VertexConsumer normal(VertexConsumer c, Matrix3f normalMatrix, float x, float y, float z) {
        Vector3f v = normalMatrix.transform(x, y, z, new Vector3f());
        return c.setNormal(v.x(), v.y(), v.z());
    }

    private static final java.util.Map<VertexConsumer, int[]> DEFAULT_COLORS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static volatile boolean anyDefaultColor;

    /** {@code defaultColor(r, g, b, a)} on a consumer: the colour for the vertices that write none, written by {@link #endVertex}. */
    public static void defaultColor(VertexConsumer c, int r, int g, int b, int a) {
        if (c instanceof CompatBufferBuilder cb) cb.defaultColor(r, g, b, a);
        else if (c instanceof Round15ClientDefaultedVertexConsumer d) d.defaultColor(r, g, b, a);
        else if (c instanceof com.mojang.blaze3d.vertex.BufferBuilder || SharedBufferCompat.isShared(c)) {
            // only real buffer builders and the shared buffer source consumer (it passes setColor straight to one): a wrapper's setColor may overwrite a
            // colour the mod wrote (1.21.1 BufferBuilder ignores a second colour)
            DEFAULT_COLORS.put(c, new int[] {r, g, b, a});
            anyDefaultColor = true;
        }
    }

    public static void unsetDefaultColor(VertexConsumer c) {
        if (c instanceof CompatBufferBuilder cb) cb.unsetDefaultColor();
        else if (c instanceof Round15ClientDefaultedVertexConsumer d) d.unsetDefaultColor();
        else if (c != null) DEFAULT_COLORS.remove(c);
    }

    /**
     * A vertex is complete once the next one starts: nothing to do, except for the quad baker that emits a quad after its fourth, and for a consumer with a
     * {@link #defaultColor}: its colour is written now ({@code setColor} is ignored when the vertex has a colour already or the format has none; 1.21.1
     * throws "Missing elements in vertex" for a colour that is never written).
     */
    public static void endVertex(VertexConsumer c) {
        if (c instanceof CompatBufferBuilder cb) {
            cb.endVertex(); // its own default colour
            return;
        }
        if (anyDefaultColor) {
            int[] d = DEFAULT_COLORS.get(c);
            if (d != null) {
                try {
                    c.setColor(d[0], d[1], d[2], d[3]);
                } catch (RuntimeException ignored) {
                    // no vertex started (BufferBuilder.beginElement: "Not currently building vertex"): nothing to colour
                }
            }
        }
        if (c instanceof LegacyQuadBakingVertexConsumer q) q.endLegacyVertex();
        else if (c instanceof LegacyEndVertexConsumer legacy) legacy.legacyEndVertex();
        else if (c != null) {
            // a 1.20.1 mod's own consumer (a delegating wrapper passing it on, a quad collector finishing its vertex) keeps its endVertex()
            java.lang.invoke.MethodHandle own = MOD_END_VERTEX.get(c.getClass()).orElse(null);
            if (own != null) {
                try {
                    own.invoke(c);
                } catch (RuntimeException | Error e) {
                    throw e;
                } catch (Throwable t) {
                    throw new IllegalStateException(t);
                }
            } else {
                // Forge 1.20.1's VertexConsumerWrapper.endVertex() passed the call to its parent (a mod's transforming pipeline over a quad baker):
                // NeoForge's has no endVertex, so the baker below never finished a vertex. By name: this class also links on a dedicated server.
                java.lang.reflect.Field parentField = WRAPPER_PARENT.get(c.getClass()).orElse(null);
                if (parentField != null) {
                    try {
                        Object parent = parentField.get(c);
                        if (parent instanceof VertexConsumer p && p != c) endVertex(p);
                    } catch (IllegalAccessException ignored) {
                        // not readable: nothing to pass on
                    }
                }
            }
        }
    }

    private static final String NEOFORGE_WRAPPER = "net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper";

    /** NeoForge's {@code VertexConsumerWrapper.parent} for a class extending it, per class. */
    private static final ClassValue<java.util.Optional<java.lang.reflect.Field>> WRAPPER_PARENT = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.reflect.Field> computeValue(Class<?> type) {
            for (Class<?> k = type; k != null; k = k.getSuperclass()) {
                if (!k.getName().equals(NEOFORGE_WRAPPER)) continue;
                try {
                    java.lang.reflect.Field f = k.getDeclaredField("parent");
                    f.setAccessible(true);
                    return java.util.Optional.of(f);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return java.util.Optional.empty();
                }
            }
            return java.util.Optional.empty();
        }
    };

    /** The public {@code endVertex()} a class outside the game declares (1.21.1's VertexConsumer has none), per class. */
    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> MOD_END_VERTEX = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.invoke.MethodHandle> computeValue(Class<?> type) {
            try {
                java.lang.reflect.Method m = type.getMethod("endVertex");
                Class<?> owner = m.getDeclaringClass();
                String n = owner.getName();
                if (m.getReturnType() != void.class || n.startsWith("net.minecraft.") || n.startsWith("com.mojang.") || n.startsWith("net.neoforged.")
                        || n.startsWith("org.kylepitcock.")) return java.util.Optional.empty();
                return java.util.Optional.of(java.lang.invoke.MethodHandles.publicLookup().unreflect(m));
            } catch (NoSuchMethodException | IllegalAccessException | RuntimeException e) {
                return java.util.Optional.empty();
            }
        }
    };

    /** {@code VertexConsumer.vertex(x, y, z, r, g, b, a, u, v, overlay, light, nx, ny, nz)} (a whole vertex in one call): {@code addVertex} with a packed colour. */
    public static void vertex(VertexConsumer c, float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        c.addVertex(x, y, z, net.minecraft.util.FastColor.ARGB32.colorFromFloat(a, r, g, b), u, v, overlay, light, nx, ny, nz);
    }
}
