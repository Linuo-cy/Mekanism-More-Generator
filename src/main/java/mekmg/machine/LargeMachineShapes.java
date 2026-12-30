package mekmg.machine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Server and client use the same bundled geometry, independent of client resource packs. */
public enum LargeMachineShapes {
    OSMOTIC("large_osmotic_generator", 0),
    HYDRO("large_hydro_generator", 1);

    private final VoxelShape[][] cells = new VoxelShape[4][27];

    LargeMachineShapes(String model, int lift) {
        String path = "/assets/mekmg/models/block/" + model + ".json";
        List<AABB> boxes = new ArrayList<>();
        try (var reader = new InputStreamReader(Objects.requireNonNull(
                LargeMachineShapes.class.getResourceAsStream(path), path), StandardCharsets.UTF_8)) {
            for (var element : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("elements")) {
                addElement(boxes, element.getAsJsonObject());
            }
        } catch (IOException ex) {
            throw new IllegalStateException(path, ex);
        }
        for (var dir : Direction.Plane.HORIZONTAL) {
            var parts = cells[dir.get2DDataValue()];
            List<List<VoxelShape>> pieces = new ArrayList<>(parts.length);
            for (int i = 0; i < parts.length; i++) pieces.add(new ArrayList<>());
            for (var b : boxes) {
                var box = b.move(0, lift, 0);
                for (int i = 0; i < ((dir.get2DDataValue() + 2) % 4); i++) {
                    box = new AABB(1 - box.maxZ, box.minY, box.minX, 1 - box.minZ, box.maxY, box.maxX);
                }
                for (int x = -1; x <= 1; x++) for (int y = 0; y <= 2; y++) for (int z = -1; z <= 1; z++) {
                    var cell = new AABB(x, y, z, x + 1, y + 1, z + 1);
                    if (!box.intersects(cell)) continue;
                    int index = index(x, y, z);
                    var piece = Shapes.create(box.intersect(cell).move(-x, -y, -z));
                    pieces.get(index).add(piece);
                }
            }
            for (int i = 0; i < parts.length; i++) parts[i] = merge(pieces.get(i), 0, pieces.get(i).size()).optimize();
        }
    }

    private static VoxelShape merge(List<VoxelShape> shapes, int start, int end) {
        if (start == end) return Shapes.empty();
        if (start + 1 == end) return shapes.get(start);
        int mid = (start + end) / 2;
        return Shapes.joinUnoptimized(merge(shapes, start, mid), merge(shapes, mid, end), BooleanOp.OR);
    }

    private static int index(int x, int y, int z) { return y * 9 + (x + 1) * 3 + z + 1; }

    public VoxelShape at(Direction dir, BlockPos offset) {
        int x = offset.getX(), y = offset.getY(), z = offset.getZ();
        if (x < -1 || x > 1 || z < -1 || z > 1 || y < 0 || y > 2) return Shapes.empty();
        return cells[dir.get2DDataValue()][index(x, y, z)];
    }

    private static double[] vector(JsonArray a) {
        return new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()};
    }

    private static void box(List<AABB> boxes, double[] min, double[] max) {
        boxes.add(new AABB(min[0] / 16, min[1] / 16, min[2] / 16, max[0] / 16, max[1] / 16, max[2] / 16));
    }

    private static void addElement(List<AABB> boxes, JsonObject element) {
        var lo = vector(element.getAsJsonArray("from"));
        var hi = vector(element.getAsJsonArray("to"));
        if (!element.has("rotation")) {
            if (hi[0] > lo[0] && hi[1] > lo[1] && hi[2] > lo[2]) box(boxes, lo, hi);
            return;
        }
        var rotation = element.getAsJsonObject("rotation");
        var origin = vector(rotation.getAsJsonArray("origin"));
        int axis = "xyz".indexOf(rotation.get("axis").getAsString());
        int u = (axis + 1) % 3, v = (axis + 2) % 3;
        double angle = Math.toRadians(rotation.get("angle").getAsDouble());
        double c = Math.cos(angle), s = Math.sin(angle);
        // Slice along the long axis of the keyboard, monitor or folded tank corner.
        if (hi[v] - lo[v] > hi[u] - lo[u]) {
            int swap = u; u = v; v = swap; s = -s;
        }
        double length = hi[u] - lo[u];
        int steps = (int) Math.ceil(length * 4);
        for (int i = 0; i < steps; i++) {
            double[] a = lo.clone(), b = hi.clone();
            a[u] = a[v] = Double.POSITIVE_INFINITY;
            b[u] = b[v] = Double.NEGATIVE_INFINITY;
            for (int k = 0; k < 4; k++) {
                double x = lo[u] + length * (i + (k & 1)) / steps - origin[u];
                double y = ((k & 2) == 0 ? lo[v] : hi[v]) - origin[v];
                double p = origin[u] + x * c - y * s, q = origin[v] + x * s + y * c;
                a[u] = Math.min(a[u], p); b[u] = Math.max(b[u], p);
                a[v] = Math.min(a[v], q); b[v] = Math.max(b[v], q);
            }
            // Share grid planes across adjacent slices rather than multiplying unrelated
            // floating-point coordinates in the voxel union of the console and tray.
            a[u] = Math.round(a[u] * 4) / 4.0;
            a[v] = Math.round(a[v] * 4) / 4.0;
            b[u] = Math.round(b[u] * 4) / 4.0;
            b[v] = Math.round(b[v] * 4) / 4.0;
            if (a[u] < b[u] && a[v] < b[v]) box(boxes, a, b);
        }
    }
}
