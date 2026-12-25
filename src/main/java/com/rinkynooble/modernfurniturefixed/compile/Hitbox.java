package com.rinkynooble.modernfurniturefixed.compile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Hitboxes made from a model's own boxes, in whole pixels. A hitbox is a list of {x0, y0, z0, x1, y1, z1}. */
final class Hitbox {
    /** The largest first. */
    private static final Comparator<int[]> ORDER = Comparator.<int[]>comparingInt(box -> -volume(box)).thenComparing(Arrays::compare);

    private Hitbox() {
    }

    /** A whole block. */
    static List<int[]> full() {
        return List.of(new int[] {0, 0, 0, 16, 16, 16});
    }

    /**
     * The elements as whole-pixel boxes inside [low, high] on every axis, turned ones as a staircase, leaving out small
     * details (handles, feet, thin trim) and boxes inside other boxes. If leaving the details out would lose most of the
     * object (a lantern made of thin glass, a lamp shade), every element counts. Empty if nothing is in there.
     */
    static List<int[]> of(List<Element> elements, int low, int high) {
        List<int[]> every = new ArrayList<>();
        List<int[]> main = new ArrayList<>();
        for (Element element : elements) {
            List<int[]> boxes = boxes(element, low, high);
            every.addAll(boxes);
            if (!detail(element)) {
                main.addAll(boxes);
            }
        }
        return outer(!main.isEmpty() && boundsVolume(main) >= 0.5 * boundsVolume(every) ? main : every);
    }

    /** Every element as whole-pixel boxes, small ones too; empty if there are none. */
    static List<int[]> every(List<Element> elements, int low, int high) {
        List<int[]> out = new ArrayList<>();
        elements.forEach(element -> out.addAll(boxes(element, low, high)));
        return outer(out);
    }

    /** The boxes without those inside another one, the largest first. */
    static List<int[]> outer(List<int[]> boxes) {
        TreeSet<int[]> sorted = new TreeSet<>(ORDER);
        sorted.addAll(boxes);
        List<int[]> kept = new ArrayList<>();
        for (int[] box : sorted) {
            if (kept.stream().noneMatch(k -> inside(box, k))) {
                kept.add(box);
            }
        }
        return kept;
    }

    private static boolean inside(int[] box, int[] other) {
        for (int a = 0; a < 3; a++) {
            if (box[a] < other[a] || box[a + 3] > other[a + 3]) {
                return false;
            }
        }
        return true;
    }

    private static int volume(int[] b) {
        return (b[3] - b[0]) * (b[4] - b[1]) * (b[5] - b[2]);
    }

    private static long boundsVolume(List<int[]> boxes) {
        return boxes.isEmpty() ? 0 : volume(bounds(boxes));
    }

    /** A box and the one after it in the list that it is best joined with, by the empty space that adds. */
    private static final class Joint {
        private final int[] box;
        private Joint with;
        private int added;

        private Joint(int[] box) {
            this.box = box;
        }

        private void findBest(List<Joint> after) {
            this.with = null;
            this.added = Integer.MAX_VALUE;
            for (Joint other : after) {
                int both = added(this.box, other.box);
                if (both < this.added) {
                    this.added = both;
                    this.with = other;
                }
            }
        }
    }

    /**
     * At most {@code limit} boxes, made by joining the two that add the least empty space, again and again. Each box
     * remembers its best partner, so a model with thousands of boxes takes no longer than a moment.
     */
    static List<int[]> limited(List<int[]> boxes, int limit) {
        if (boxes.size() <= limit) {
            return boxes;
        }
        if (limit == 1) {
            return List.of(bounds(boxes));
        }
        List<Joint> joints = new ArrayList<>();
        outer(boxes).forEach(box -> joints.add(new Joint(box)));
        for (int i = 0; i < joints.size(); i++) {
            joints.get(i).findBest(joints.subList(i + 1, joints.size()));
        }
        while (joints.size() > limit) {
            Joint best = joints.get(0);
            for (Joint joint : joints) {
                best = joint.added < best.added ? joint : best;
            }
            Joint both = new Joint(bounds(List.of(best.box, best.with.box)));
            Set<Joint> gone = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Joint joint : joints) {
                if (inside(joint.box, both.box)) {
                    gone.add(joint);
                }
            }
            joints.removeAll(gone);
            int at = 0;
            while (at < joints.size() && ORDER.compare(joints.get(at).box, both.box) < 0) {
                at++;
            }
            joints.add(at, both);
            for (int i = 0; i < joints.size(); i++) {
                Joint joint = joints.get(i);
                if (i == at || gone.contains(joint.with)) {
                    joint.findBest(joints.subList(i + 1, joints.size()));
                } else if (i < at) {
                    int added = added(joint.box, both.box);
                    if (added < joint.added || added == joint.added && ORDER.compare(both.box, joint.with.box) < 0) {
                        joint.added = added;
                        joint.with = both;
                    }
                }
            }
        }
        return joints.stream().map(joint -> joint.box).toList();
    }

    /** The empty space that one box round two others adds. */
    private static int added(int[] a, int[] b) {
        int all = 1;
        for (int i = 0; i < 3; i++) {
            all *= Math.max(a[i + 3], b[i + 3]) - Math.min(a[i], b[i]);
        }
        return all - volume(a) - volume(b);
    }

    /** One box round all of them. */
    private static int[] bounds(List<int[]> boxes) {
        int[] out = boxes.get(0).clone();
        for (int[] b : boxes) {
            for (int a = 0; a < 3; a++) {
                out[a] = Math.min(out[a], b[a]);
                out[a + 3] = Math.max(out[a + 3], b[a + 3]);
            }
        }
        return out;
    }

    /** How much of its block space a hitbox fills, from 0 to 1. */
    static double filled(List<int[]> boxes) {
        boolean[] grid = new boolean[4096];
        int count = 0;
        for (int[] b : boxes) {
            for (int x = Math.max(0, b[0]); x < Math.min(16, b[3]); x++) {
                for (int y = Math.max(0, b[1]); y < Math.min(16, b[4]); y++) {
                    for (int z = Math.max(0, b[2]); z < Math.min(16, b[5]); z++) {
                        int i = x << 8 | y << 4 | z;
                        count += grid[i] ? 0 : 1;
                        grid[i] = true;
                    }
                }
            }
        }
        return count / 4096.0;
    }

    private static boolean detail(Element element) {
        double[] size = {element.to[0] - element.from[0], element.to[1] - element.from[1], element.to[2] - element.from[2]};
        Arrays.sort(size);
        return size[0] >= 1 ? size[0] * size[1] * size[2] < 8 : size[1] * size[2] < 64;
    }

    private static List<int[]> boxes(Element element, int low, int high) {
        if (element.axis >= 0) {
            return staircase(element, low, high);
        }
        int[] box = new int[6];
        for (int a = 0; a < 3; a++) {
            // A flat element on the space's upper edge, such as a poster on a wall, is a pixel thick inside it.
            boolean onEdge = element.from[a] == high && element.to[a] == high;
            box[a] = onEdge ? high - 1 : Math.max(low, (int) Math.floor(element.from[a]));
            box[a + 3] = Math.min(high, Math.max((int) Math.ceil(element.to[a]), box[a] + 1));
            if (box[a + 3] <= box[a]) {
                return List.of();
            }
        }
        return List.of(box);
    }

    /** Whole-pixel boxes following a turned element; a thin one counts as a pixel thick, so its steps stay joined. */
    private static List<int[]> staircase(Element element, int low, int high) {
        double[] from = element.from.clone();
        double[] to = element.to.clone();
        for (int a = 0; a < 3; a++) {
            if (to[a] - from[a] < 1) {
                double middle = (from[a] + to[a]) / 2;
                from[a] = middle - 0.5;
                to[a] = middle + 0.5;
            }
        }
        double[][] bounds = element.turnedBounds(from, to);
        int[] start = new int[3];
        int[] size = new int[3];
        for (int a = 0; a < 3; a++) {
            start[a] = Math.max(low, (int) Math.floor(bounds[0][a]));
            size[a] = Math.min(high, (int) Math.ceil(bounds[1][a])) - start[a];
            if (size[a] <= 0) {
                return List.of();
            }
        }
        boolean[][][] solid = new boolean[size[1]][size[2]][size[0]];
        for (int y = 0; y < size[1]; y++) {
            for (int z = 0; z < size[2]; z++) {
                for (int x = 0; x < size[0]; x++) {
                    double[] p = element.turnBack(new double[] {start[0] + x + 0.5, start[1] + y + 0.5, start[2] + z + 0.5});
                    solid[y][z][x] = p[0] >= from[0] - 1e-6 && p[0] <= to[0] + 1e-6 && p[1] >= from[1] - 1e-6 && p[1] <= to[1] + 1e-6
                            && p[2] >= from[2] - 1e-6 && p[2] <= to[2] + 1e-6;
                }
            }
        }
        return merged(solid, start);
    }

    /** Boxes covering a grid of pixels (indexed y, z, x), each grown along x, then z, then y. */
    private static List<int[]> merged(boolean[][][] solid, int[] start) {
        List<int[]> out = new ArrayList<>();
        for (int y = 0; y < solid.length; y++) {
            for (int z = 0; z < solid[y].length; z++) {
                for (int x = 0; x < solid[y][z].length; x++) {
                    if (!solid[y][z][x]) {
                        continue;
                    }
                    int x1 = x + 1;
                    while (x1 < solid[y][z].length && solid[y][z][x1]) {
                        x1++;
                    }
                    int z1 = z + 1;
                    while (z1 < solid[y].length && all(solid, x, x1, y, y + 1, z1, z1 + 1)) {
                        z1++;
                    }
                    int y1 = y + 1;
                    while (y1 < solid.length && all(solid, x, x1, y1, y1 + 1, z, z1)) {
                        y1++;
                    }
                    for (int j = y; j < y1; j++) {
                        for (int k = z; k < z1; k++) {
                            Arrays.fill(solid[j][k], x, x1, false);
                        }
                    }
                    out.add(new int[] {start[0] + x, start[1] + y, start[2] + z, start[0] + x1, start[1] + y1, start[2] + z1});
                }
            }
        }
        return out;
    }

    private static boolean all(boolean[][][] solid, int x0, int x1, int y0, int y1, int z0, int z1) {
        for (int y = y0; y < y1; y++) {
            for (int z = z0; z < z1; z++) {
                for (int x = x0; x < x1; x++) {
                    if (!solid[y][z][x]) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
