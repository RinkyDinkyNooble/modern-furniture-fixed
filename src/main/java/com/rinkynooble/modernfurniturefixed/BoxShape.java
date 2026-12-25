package com.rinkynooble.modernfurniturefixed;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Shapes from lists of boxes in pixels. Minecraft's own way of joining boxes cuts the block along even steps, which leaves
 * many cells that a ray or a mob has to be tested against; a shape cut only where a box starts or ends is used instead
 * where it has at most half as many.
 */
public final class BoxShape extends ArrayVoxelShape {
    private BoxShape(DiscreteVoxelShape cells, double[] x, double[] y, double[] z) {
        super(cells, x, y, z);
    }

    public static VoxelShape of(JsonArray boxes) {
        List<double[]> list = new ArrayList<>();
        for (JsonElement element : boxes) {
            double[] box = new double[6];
            for (int i = 0; i < 6; i++) {
                box[i] = element.getAsJsonArray().get(i).getAsDouble() / 16;
            }
            list.add(box);
        }
        VoxelShape joined = Shapes.empty();
        for (double[] b : list) {
            joined = Shapes.joinUnoptimized(joined, Shapes.box(b[0], b[1], b[2], b[3], b[4], b[5]), BooleanOp.OR);
        }
        joined = joined.optimize();
        if (list.size() < 2) {
            return joined;
        }
        double[][] cuts = {cuts(list, 0), cuts(list, 1), cuts(list, 2)};
        int cells = (cuts[0].length - 1) * (cuts[1].length - 1) * (cuts[2].length - 1);
        return cells * 2 <= cells(joined) ? exact(list, cuts) : joined;
    }

    /** How many cells Minecraft cuts a shape into: a box on even steps brings the whole grid of its step size. */
    private static int cells(VoxelShape shape) {
        List<TreeSet<Double>> lines = List.of(new TreeSet<>(), new TreeSet<>(), new TreeSet<>());
        shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
            double[] low = {x0, y0, z0};
            double[] high = {x1, y1, z1};
            int[] steps = {steps(x0, x1), steps(y0, y1), steps(z0, z1)};
            boolean even = steps[0] > 0 && steps[1] > 0 && steps[2] > 0;
            for (int axis = 0; axis < 3; axis++) {
                for (int i = 0; even && i <= steps[axis]; i++) {
                    lines.get(axis).add((double) i / steps[axis]);
                }
                lines.get(axis).add(low[axis]);
                lines.get(axis).add(high[axis]);
            }
        });
        return (lines.get(0).size() - 1) * (lines.get(1).size() - 1) * (lines.get(2).size() - 1);
    }

    /** The coarsest even steps, down to an eighth of a block, that a box starts and ends on, or 0. */
    private static int steps(double low, double high) {
        for (int steps = 1; steps <= 8 && low >= 0 && high <= 1; steps *= 2) {
            if (low * steps == Math.rint(low * steps) && high * steps == Math.rint(high * steps)) {
                return steps;
            }
        }
        return 0;
    }

    private static double[] cuts(List<double[]> boxes, int axis) {
        TreeSet<Double> cuts = new TreeSet<>();
        for (double[] box : boxes) {
            cuts.add(box[axis]);
            cuts.add(box[axis + 3]);
        }
        return cuts.stream().mapToDouble(Double::doubleValue).toArray();
    }

    private static VoxelShape exact(List<double[]> boxes, double[][] cuts) {
        BitSetDiscreteVoxelShape cells = new BitSetDiscreteVoxelShape(cuts[0].length - 1, cuts[1].length - 1, cuts[2].length - 1);
        DoubleList[] at = {DoubleArrayList.wrap(cuts[0]), DoubleArrayList.wrap(cuts[1]), DoubleArrayList.wrap(cuts[2])};
        for (double[] box : boxes) {
            for (int x = at[0].indexOf(box[0]); x < at[0].indexOf(box[3]); x++) {
                for (int y = at[1].indexOf(box[1]); y < at[1].indexOf(box[4]); y++) {
                    for (int z = at[2].indexOf(box[2]); z < at[2].indexOf(box[5]); z++) {
                        cells.fill(x, y, z);
                    }
                }
            }
        }
        return new BoxShape(cells, cuts[0], cuts[1], cuts[2]);
    }
}
