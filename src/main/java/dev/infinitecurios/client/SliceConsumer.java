package dev.infinitecurios.client;

import com.mojang.blaze3d.vertex.DefaultedVertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Clips source geometry in icon coordinates before the outer GUI, hand or world transform. */
final class SliceConsumer extends DefaultedVertexConsumer {
    private final Supplier<VertexConsumer> output;
    private final VertexFormat.Mode mode;
    private final VertexFormat format;
    private final PoseStack.Pose pose;
    private final float left;
    private final float right;
    private final List<Vertex> primitive = new ArrayList<>(4);
    private boolean reverseTriangle;
    private Vertex current = new Vertex();

    SliceConsumer(Supplier<VertexConsumer> output, VertexFormat.Mode mode, VertexFormat format,
                  PoseStack.Pose pose, float left, float right) {
        this.output = output;
        this.mode = mode;
        this.format = format;
        this.pose = pose;
        this.left = left;
        this.right = right;
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        current.set3(Vertex.POSITION, (float) x, (float) y, (float) z);
        return this;
    }

    @Override
    public VertexConsumer color(int r, int g, int b, int a) {
        current.set3(Vertex.COLOR, r, g, b);
        current.values[Vertex.COLOR + 3] = a;
        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v) {
        current.set2(Vertex.UV, u, v);
        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v) {
        current.set2(Vertex.OVERLAY, u, v);
        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v) {
        current.set2(Vertex.LIGHT, u, v);
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        current.set3(Vertex.NORMAL, x, y, z);
        return this;
    }

    @Override
    public VertexConsumer misc(VertexFormatElement element, int... data) {
        if (current.extra == null) current.extra = new HashMap<>();
        current.extra.put(element, data.clone());
        return this;
    }

    @Override
    public void endVertex() {
        if (defaultColorSet) color(defaultR, defaultG, defaultB, defaultA);
        primitive.add(current);
        current = new Vertex();
        if (primitive.size() < mode.primitiveLength) return;
        if (mode.primitiveLength == 2) {
            drawLine(primitive.get(0), primitive.get(1));
        } else {
            List<Vertex> polygon = reverseTriangle
                    ? List.of(primitive.get(1), primitive.get(0), primitive.get(2)) : primitive;
            drawPolygon(polygon);
        }
        switch (mode) {
            case TRIANGLE_FAN -> primitive.remove(1);
            case TRIANGLE_STRIP -> {
                primitive.remove(0);
                reverseTriangle = !reverseTriangle;
            }
            case LINE_STRIP, DEBUG_LINE_STRIP -> primitive.remove(0);
            default -> primitive.clear();
        }
    }

    private void drawLine(Vertex a, Vertex b) {
        if (Math.max(a.x(), b.x()) < left || Math.min(a.x(), b.x()) > right) return;
        VertexConsumer sink = output.get();
        Vertex start = a.x() < left || a.x() > right ? a.intersect(b, Mth.clamp(a.x(), left, right)) : a;
        Vertex end = b.x() < left || b.x() > right ? a.intersect(b, Mth.clamp(b.x(), left, right)) : b;
        start.emit(sink, pose, format);
        end.emit(sink, pose, format);
    }

    private void drawPolygon(List<Vertex> polygon) {
        float min = Float.POSITIVE_INFINITY;
        float max = Float.NEGATIVE_INFINITY;
        for (Vertex vertex : polygon) {
            min = Math.min(min, vertex.x());
            max = Math.max(max, vertex.x());
        }
        if (max < left || min > right) return;
        if (min < left) polygon = clip(polygon, left, true);
        if (max > right) polygon = clip(polygon, right, false);
        int size = polygon.size();
        if (size < 3) return;
        VertexConsumer sink = output.get();
        switch (mode) {
            case TRIANGLE_FAN -> polygon.forEach(v -> v.emit(sink, pose, format));
            case TRIANGLE_STRIP -> {
                polygon.get(0).emit(sink, pose, format);
                int low = 1;
                int high = size - 1;
                while (low <= high) {
                    polygon.get(low++).emit(sink, pose, format);
                    if (low <= high) polygon.get(high--).emit(sink, pose, format);
                }
            }
            case QUADS, TRIANGLES -> {
                if (mode == VertexFormat.Mode.QUADS && size == 4) {
                    polygon.forEach(v -> v.emit(sink, pose, format));
                    return;
                }
                for (int i = 1; i < size - 1; i++) {
                    polygon.get(0).emit(sink, pose, format);
                    polygon.get(i).emit(sink, pose, format);
                    polygon.get(i + 1).emit(sink, pose, format);
                    if (mode == VertexFormat.Mode.QUADS) polygon.get(i + 1).emit(sink, pose, format);
                }
            }
            default -> throw new IllegalStateException("Unsupported polygon mode " + mode);
        }
    }

    private static List<Vertex> clip(List<Vertex> polygon, float edge, boolean keepRight) {
        if (polygon.isEmpty()) return polygon;
        List<Vertex> result = new ArrayList<>(polygon.size() + 1);
        Vertex previous = polygon.get(polygon.size() - 1);
        for (Vertex next : polygon) {
            if ((previous.x() < edge && next.x() > edge) || (previous.x() > edge && next.x() < edge)) {
                result.add(previous.intersect(next, edge));
            }
            if (keepRight ? next.x() >= edge : next.x() <= edge) result.add(next);
            previous = next;
        }
        return result;
    }

    private static final class Vertex {
        static final int POSITION = 0, COLOR = 3, UV = 7, OVERLAY = 9, LIGHT = 11, NORMAL = 13;
        final float[] values = new float[16];
        Map<VertexFormatElement, int[]> extra;

        Vertex() {
            Arrays.fill(values, COLOR, COLOR + 4, 255);
        }

        float x() {
            return values[POSITION];
        }

        void set2(int offset, float a, float b) {
            values[offset] = a;
            values[offset + 1] = b;
        }

        void set3(int offset, float a, float b, float c) {
            set2(offset, a, b);
            values[offset + 2] = c;
        }

        Vertex intersect(Vertex other, float edge) {
            float t = (edge - x()) / (other.x() - x());
            Vertex result = new Vertex();
            for (int i = 0; i < values.length; i++) {
                result.values[i] = Mth.lerp(t, values[i], other.values[i]);
            }
            result.values[POSITION] = edge;
            result.extra = t < 0.5F ? extra : other.extra;
            return result;
        }

        private int integer(int offset) {
            return Math.round(values[offset]);
        }

        void emit(VertexConsumer sink, PoseStack.Pose pose, VertexFormat format) {
            for (VertexFormatElement element : format.getElements()) {
                switch (element.getUsage()) {
                    case POSITION -> sink.vertex(pose.pose(), values[POSITION], values[POSITION + 1], values[POSITION + 2]);
                    case COLOR -> sink.color(integer(COLOR), integer(COLOR + 1), integer(COLOR + 2), integer(COLOR + 3));
                    case UV -> {
                        switch (element.getIndex()) {
                            case 0 -> sink.uv(values[UV], values[UV + 1]);
                            case 1 -> sink.overlayCoords(integer(OVERLAY), integer(OVERLAY + 1));
                            case 2 -> sink.uv2(integer(LIGHT), integer(LIGHT + 1));
                            default -> writeExtra(sink, element);
                        }
                    }
                    case NORMAL -> sink.normal(pose.normal(), values[NORMAL], values[NORMAL + 1], values[NORMAL + 2]);
                    case PADDING -> { }
                    default -> writeExtra(sink, element);
                }
            }
            sink.endVertex();
        }

        private void writeExtra(VertexConsumer sink, VertexFormatElement element) {
            if (extra != null && extra.containsKey(element)) sink.misc(element, extra.get(element));
        }
    }
}
