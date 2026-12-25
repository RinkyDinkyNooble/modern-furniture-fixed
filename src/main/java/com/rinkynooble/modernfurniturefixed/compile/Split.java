package com.rinkynooble.modernfurniturefixed.compile;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Cuts a model larger than one block into one slice per block space it fills. A space is only used if the furniture
 * reaches far enough into it; shallower bits stay with the part next to them. Turned elements are cut only along their
 * rotation axis and otherwise stay in the space their middle is in, or the part nearest to it.
 */
final class Split {
    /** How far, in pixels, furniture must reach into a neighbouring space for it to become a part. */
    private static final double MIN_REACH = 4;

    /** A block space, relative to the one the furniture is placed in. */
    record Cell(int x, int y, int z) {
        static final Cell MAIN = new Cell(0, 0, 0);

        int on(int axis) {
            return axis == 0 ? this.x : axis == 1 ? this.y : this.z;
        }

        Cell next(int axis, int by) {
            return new Cell(this.x + (axis == 0 ? by : 0), this.y + (axis == 1 ? by : 0), this.z + (axis == 2 ? by : 0));
        }

        /** The part's name as seen by someone looking at the furniture's front: "main", "left", "top_right" and so on. */
        String partName() {
            if (this.equals(MAIN)) {
                return "main";
            }
            List<String> bits = new ArrayList<>();
            for (int axis : new int[] {1, 2, 0}) {
                int v = this.on(axis);
                if (v != 0) {
                    bits.add(new String[][] {{"right", "left"}, {"bottom", "top"}, {"front", "back"}}[axis][v < 0 ? 0 : 1] + (Math.abs(v) > 1 ? Math.abs(v) : ""));
                }
            }
            return String.join("_", bits);
        }
    }

    private Split() {
    }

    /** The spaces the furniture is split into, from the bottom up; only the main one if it isn't larger than a block. */
    static List<Cell> cells(Collection<Element> elements) {
        Set<Cell> cells = new LinkedHashSet<>(Set.of(Cell.MAIN));
        boolean oversized = elements.stream().anyMatch(e -> min(e.extent()[0]) < 0 || max(e.extent()[1]) > 16);
        if (oversized) {
            Set<Cell> reached = new LinkedHashSet<>();
            elements.forEach(e -> reached.addAll(cellsOf(e)));
            reached.stream().filter(cell -> reach(elements, cell) >= MIN_REACH).forEach(cells::add);
        }
        TreeSet<Cell> sorted = new TreeSet<>(Comparator.comparingInt(Cell::y).thenComparingInt(Cell::z).thenComparingInt(c -> -c.x()));
        sorted.addAll(cells);
        return List.copyOf(sorted);
    }

    /** One part's slice of the model, moved so the part's space is 0 to 16. */
    static List<Element> slice(Collection<Element> elements, Cell cell, Collection<Cell> cells) {
        List<Element> out = new ArrayList<>();
        for (Element element : elements) {
            Element cut = cut(element, cell, cells);
            if (cut != null) {
                out.add(cut);
            }
        }
        return out;
    }

    private static Element cut(Element element, Cell cell, Collection<Cell> cells) {
        double[] low = element.from.clone();
        double[] high = element.to.clone();
        Cell home = home(element, cells);
        for (int a = 0; a < 3; a++) {
            // Towards a space that isn't a part, a slice doesn't end.
            double start = cells.contains(cell.next(a, -1)) ? cell.on(a) * 16 : Double.NEGATIVE_INFINITY;
            double end = cells.contains(cell.next(a, 1)) ? cell.on(a) * 16 + 16 : Double.POSITIVE_INFINITY;
            if (element.axis >= 0 && a != element.axis) {
                if (cell.on(a) != home.on(a)) {
                    return null;
                }
            } else {
                low[a] = Math.max(low[a], start);
                high[a] = Math.min(high[a], end);
            }
            if (element.from[a] == element.to[a]) {
                // A flat element belongs to the space its plane is in; on a boundary, to the upper one.
                if (element.from[a] < start || element.from[a] >= end) {
                    return null;
                }
            } else if (high[a] <= low[a]) {
                return null;
            }
        }
        return element.cut(low, high, new double[] {-16 * cell.x(), -16 * cell.y(), -16 * cell.z()});
    }

    /** The space a turned element is drawn from: the one its middle is in, or the nearest that is a part. */
    private static Cell home(Element element, Collection<Cell> cells) {
        Cell middle = middle(element);
        Cell nearest = null;
        int least = Integer.MAX_VALUE;
        for (Cell cell : cells) {
            int away = 0;
            for (int a = 0; a < 3; a++) {
                away += a == element.axis ? 0 : Math.abs(cell.on(a) - middle.on(a));
            }
            if (away < least) {
                least = away;
                nearest = cell;
            }
        }
        return nearest != null ? nearest : middle;
    }

    private static Cell middle(Element element) {
        double[][] e = element.extent();
        return new Cell(floor((e[0][0] + e[1][0]) / 2), floor((e[0][1] + e[1][1]) / 2), floor((e[0][2] + e[1][2]) / 2));
    }

    private static int floor(double pixels) {
        return (int) Math.floor(pixels / 16);
    }

    private static List<Cell> cellsOf(Element element) {
        double[][] e = element.extent();
        Cell middle = middle(element);
        int[] low = new int[3];
        int[] high = new int[3];
        for (int a = 0; a < 3; a++) {
            if (element.axis >= 0 && a != element.axis) {
                low[a] = high[a] = middle.on(a);
            } else {
                low[a] = floor(e[0][a]);
                high[a] = Math.max(low[a], e[1][a] > e[0][a] ? (int) Math.ceil(e[1][a] / 16) - 1 : low[a]);
            }
        }
        List<Cell> out = new ArrayList<>();
        for (int x = low[0]; x <= high[0]; x++) {
            for (int y = low[1]; y <= high[1]; y++) {
                for (int z = low[2]; z <= high[2]; z++) {
                    out.add(new Cell(x, y, z));
                }
            }
        }
        return out;
    }

    /** How far, in pixels, the furniture reaches into a neighbouring space. */
    private static double reach(Collection<Element> elements, Cell cell) {
        double best = 0;
        for (Element element : elements) {
            double[][] e = element.extent();
            double depth = Double.POSITIVE_INFINITY;
            for (int a = 0; a < 3; a++) {
                int at = cell.on(a);
                double here;
                if (at > 0) {
                    here = e[1][a] - at * 16;
                } else if (at < 0) {
                    here = at * 16 + 16 - e[0][a];
                } else {
                    here = Math.min(e[1][a], 16) > Math.max(e[0][a], 0) || e[0][a] == e[1][a] ? 16 : -1;
                }
                depth = Math.min(depth, here);
            }
            best = Math.max(best, depth);
        }
        return best;
    }

    private static double min(double[] v) {
        return Math.min(v[0], Math.min(v[1], v[2]));
    }

    private static double max(double[] v) {
        return Math.max(v[0], Math.max(v[1], v[2]));
    }
}
