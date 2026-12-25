package com.rinkynooble.modernfurniturefixed.compile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * One box of a block model, with the arithmetic for cutting, moving and turning it. Coordinates are model pixels,
 * 16 to a block; axes are 0 x, 1 y, 2 z.
 */
final class Element {
    /** Each face's vertices in Minecraft's order, as (max side?) per axis. */
    private static final Map<String, int[][]> VERTICES = Map.of(
            "down", new int[][] {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}},
            "up", new int[][] {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
            "north", new int[][] {{1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 1, 0}},
            "south", new int[][] {{0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}},
            "west", new int[][] {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}},
            "east", new int[][] {{1, 1, 1}, {1, 0, 1}, {1, 0, 0}, {1, 1, 0}});
    /** The axis each face lies on, and 1 if it is on the box's max side. */
    static final Map<String, int[]> SIDES = Map.of("down", new int[] {1, 0}, "up", new int[] {1, 1}, "north", new int[] {2, 0},
            "south", new int[] {2, 1}, "west", new int[] {0, 0}, "east", new int[] {0, 1});
    /** The two axes a rotation turns, in right-handed order around each axis. */
    private static final int[][] TURNED = {{1, 2}, {2, 0}, {0, 1}};
    private static final Set<String> READ = Set.of("from", "to", "faces", "rotation");

    final double[] from;
    final double[] to;
    final Map<String, JsonObject> faces = new LinkedHashMap<>();
    /** The rotation's axis, or -1 for a box that isn't turned. */
    final int axis;
    private final double angle;
    private final double[] origin;
    private final double scale;
    /** The element's other fields (shade, light and so on), kept as they are. */
    private final JsonObject rest;
    private double[][] extent;

    private Element(double[] from, double[] to, JsonObject rotation, JsonObject rest) {
        this.from = from;
        this.to = to;
        this.rest = rest;
        this.angle = rotation != null && rotation.has("angle") ? rotation.get("angle").getAsDouble() : 0;
        this.axis = this.angle != 0 ? "xyz".indexOf(rotation.get("axis").getAsString()) : -1;
        this.origin = rotation != null && rotation.has("origin") ? doubles(rotation.getAsJsonArray("origin")) : new double[] {8, 8, 8};
        this.scale = this.axis >= 0 && rotation.has("rescale") && rotation.get("rescale").getAsBoolean()
                ? 1 / Math.cos(Math.toRadians(Math.abs(this.angle))) : 1;
    }

    static Element read(JsonObject json) {
        JsonObject rest = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            if (!READ.contains(entry.getKey())) {
                rest.add(entry.getKey(), entry.getValue());
            }
        }
        Element element = new Element(doubles(json.getAsJsonArray("from")), doubles(json.getAsJsonArray("to")), json.getAsJsonObject("rotation"), rest);
        if (json.has("faces")) {
            for (Map.Entry<String, JsonElement> face : json.getAsJsonObject("faces").entrySet()) {
                element.faces.put(face.getKey(), face.getValue().getAsJsonObject());
            }
        }
        return element;
    }

    /** A plain box with no faces: only its hitbox matters. */
    static Element box(double[] from, double[] to) {
        return new Element(from, to, null, new JsonObject());
    }

    private Element with(double[] newFrom, double[] newTo, double[] moved) {
        JsonObject rotation = null;
        if (this.axis >= 0) {
            rotation = this.rotation(new double[] {this.origin[0] + moved[0], this.origin[1] + moved[1], this.origin[2] + moved[2]});
        }
        return new Element(newFrom, newTo, rotation, this.rest);
    }

    private JsonObject rotation(double[] at) {
        JsonObject rotation = new JsonObject();
        rotation.addProperty("angle", number(this.angle));
        rotation.addProperty("axis", "xyz".substring(this.axis, this.axis + 1));
        rotation.add("origin", array(at));
        if (this.scale != 1) {
            rotation.addProperty("rescale", true);
        }
        return rotation;
    }

    JsonObject write() {
        JsonObject json = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : this.rest.entrySet()) {
            json.add(entry.getKey(), entry.getValue());
        }
        json.add("from", array(this.from));
        json.add("to", array(this.to));
        if (this.axis >= 0) {
            json.add("rotation", this.rotation(this.origin));
        }
        JsonObject drawn = new JsonObject();
        this.faces.forEach(drawn::add);
        json.add("faces", drawn);
        return json;
    }

    // ------------------------------------------------------------------ turning

    /** Turns a point the way Minecraft turns this element. */
    private double[] turn(double[] point) {
        double[] p = {point[0] - this.origin[0], point[1] - this.origin[1], point[2] - this.origin[2]};
        int a = TURNED[this.axis][0];
        int b = TURNED[this.axis][1];
        double cos = Math.cos(Math.toRadians(this.angle));
        double sin = Math.sin(Math.toRadians(this.angle));
        double u = (p[a] * cos - p[b] * sin) * this.scale;
        double v = (p[a] * sin + p[b] * cos) * this.scale;
        p[a] = u;
        p[b] = v;
        return new double[] {p[0] + this.origin[0], p[1] + this.origin[1], p[2] + this.origin[2]};
    }

    /** The point that {@link #turn} would bring to this one. */
    double[] turnBack(double[] point) {
        double[] p = {point[0] - this.origin[0], point[1] - this.origin[1], point[2] - this.origin[2]};
        int a = TURNED[this.axis][0];
        int b = TURNED[this.axis][1];
        double cos = Math.cos(Math.toRadians(this.angle));
        double sin = Math.sin(Math.toRadians(this.angle));
        double u = p[a] / this.scale;
        double v = p[b] / this.scale;
        p[a] = u * cos + v * sin;
        p[b] = -u * sin + v * cos;
        return new double[] {p[0] + this.origin[0], p[1] + this.origin[1], p[2] + this.origin[2]};
    }

    double angle() {
        return this.angle;
    }

    /** Where the element really reaches after its rotation: its lowest and highest corner. */
    double[][] extent() {
        if (this.extent == null) {
            this.extent = this.axis < 0 ? new double[][] {this.from, this.to} : this.turnedBounds(this.from, this.to);
        }
        return this.extent;
    }

    /** The bounds of a box given in the element's own frame, once turned. */
    double[][] turnedBounds(double[] low, double[] high) {
        double[] min = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
        double[] max = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (int i = 0; i < 8; i++) {
            double[] corner = this.turn(new double[] {(i & 1) != 0 ? high[0] : low[0], (i & 2) != 0 ? high[1] : low[1], (i & 4) != 0 ? high[2] : low[2]});
            for (int a = 0; a < 3; a++) {
                min[a] = Math.min(min[a], corner[a]);
                max[a] = Math.max(max[a], corner[a]);
            }
        }
        return new double[][] {min, max};
    }

    /** True if a side lies on its block's edge and doesn't reach past it, so that a full block beside it hides all of it. */
    boolean atEdge(String side) {
        int on = SIDES.get(side)[0];
        boolean max = SIDES.get(side)[1] == 1;
        for (int a = 0; a < 3; a++) {
            if (a == on ? (max ? this.to[a] != 16 : this.from[a] != 0) : this.from[a] < 0 || this.to[a] > 16) {
                return false;
            }
        }
        return true;
    }

    /** True if Minecraft can draw a box this size in this place. */
    boolean drawable() {
        for (int a = 0; a < 3; a++) {
            if (this.from[a] < -16 || this.to[a] > 32 || this.from[a] > this.to[a]) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ moving and cutting

    /** The element moved by some pixels, its texture staying where it was on it. */
    Element moved(double[] by) {
        Element out = this.with(sum(this.from, by), sum(this.to, by), by);
        this.faces.forEach((side, face) -> {
            JsonObject copy = face.deepCopy();
            if (!copy.has("uv")) {
                copy.add("uv", array(defaultUv(side, this.from, this.to)));
            }
            keepCullfaceAtEdge(copy, side, out);
            out.faces.put(side, copy);
        });
        return out;
    }

    /** The element cut down to [low, high] and moved by {@code by}; faces on a cut side are left out. */
    Element cut(double[] low, double[] high, double[] by) {
        Element out = this.with(rounded(sum(low, by)), rounded(sum(high, by)), by);
        this.faces.forEach((side, face) -> {
            int on = SIDES.get(side)[0];
            boolean max = SIDES.get(side)[1] == 1;
            if ((max ? this.to[on] != high[on] : this.from[on] != low[on]) || flat(low, high, on)) {
                return;
            }
            JsonObject copy = face.deepCopy();
            double[] uv = copy.has("uv") ? doubles(copy.getAsJsonArray("uv")) : defaultUv(side, this.from, this.to);
            int rotation = copy.has("rotation") ? copy.get("rotation").getAsInt() : 0;
            copy.add("uv", array(insideTexture(this.cutUv(side, low, high, uv, rotation))));
            keepCullfaceAtEdge(copy, side, out);
            out.faces.put(side, copy);
        });
        return out;
    }

    private static boolean flat(double[] low, double[] high, int except) {
        for (int a = 0; a < 3; a++) {
            if (a != except && high[a] <= low[a]) {
                return true;
            }
        }
        return false;
    }

    /** A face away from its block's edge, or reaching past it, must be drawn whatever stands beside the block. */
    private static void keepCullfaceAtEdge(JsonObject face, String side, Element element) {
        if (face.has("cullface") && !(element.atEdge(side) && face.get("cullface").getAsString().equals(side))) {
            face.remove("cullface");
        }
    }

    private static double[] defaultUv(String side, double[] f, double[] t) {
        return switch (side) {
            case "down" -> new double[] {f[0], 16 - t[2], t[0], 16 - f[2]};
            case "up" -> new double[] {f[0], f[2], t[0], t[2]};
            case "north" -> new double[] {16 - t[0], 16 - t[1], 16 - f[0], 16 - f[1]};
            case "south" -> new double[] {f[0], 16 - t[1], t[0], 16 - f[1]};
            case "west" -> new double[] {f[2], 16 - t[1], t[2], 16 - f[1]};
            default -> new double[] {16 - t[2], 16 - t[1], 16 - f[2], 16 - f[1]};
        };
    }

    /** A texture area past the texture's edge, moved back by whole textures: a box wider than a block repeats its texture. */
    private static double[] insideTexture(double[] uv) {
        for (int i = 0; i < 2; i++) {
            double over = Math.floor(Math.min(uv[i], uv[i + 2]) / 16) * 16;
            if (Math.max(uv[i], uv[i + 2]) <= over + 16) {
                uv[i] -= over;
                uv[i + 2] -= over;
            }
        }
        return uv;
    }

    /** The texture area a face keeps once the element is cut to [low, high]. */
    private double[] cutUv(String side, double[] low, double[] high, double[] uv, int rotation) {
        int[][] vertices = VERTICES.get(side);
        double[][] old = new double[4][];
        for (int i = 0; i < 4; i++) {
            int s = (i + rotation / 90) % 4;
            old[i] = new double[] {s == 0 || s == 1 ? uv[0] : uv[2], s == 0 || s == 3 ? uv[1] : uv[3]};
        }
        int on = SIDES.get(side)[0];
        double[] first = null;
        double[] last = null;
        for (int i = 0; i < 4; i++) {
            int s = (i + rotation / 90) % 4;
            if (s != 0 && s != 2) {
                continue;
            }
            int base = vertex(vertices, on, -1);
            double[] at = old[base].clone();
            for (int a = 0; a < 3; a++) {
                if (a == on) {
                    continue;
                }
                double span = this.to[a] - this.from[a];
                double k = span != 0 ? ((vertices[i][a] == 1 ? high[a] : low[a]) - this.from[a]) / span : 0;
                double[] along = old[vertex(vertices, on, a)];
                at[0] += (along[0] - old[base][0]) * k;
                at[1] += (along[1] - old[base][1]) * k;
            }
            if (s == 0) {
                first = at;
            } else {
                last = at;
            }
        }
        return rounded(new double[] {first[0], first[1], last[0], last[1]});
    }

    /** The face's vertex at the low corner, or the one a step along {@code towards} from it. */
    private static int vertex(int[][] vertices, int on, int towards) {
        for (int i = 0; i < 4; i++) {
            boolean match = true;
            for (int a = 0; a < 3; a++) {
                match &= a == on || vertices[i][a] == (a == towards ? 1 : 0);
            }
            if (match) {
                return i;
            }
        }
        throw new IllegalStateException();
    }

    // ------------------------------------------------------------------ numbers

    static double[] doubles(JsonArray json) {
        double[] out = new double[json.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = json.get(i).getAsDouble();
        }
        return out;
    }

    static JsonArray array(double... values) {
        JsonArray out = new JsonArray();
        for (double value : values) {
            out.add(number(value));
        }
        return out;
    }

    /** Whole numbers without a decimal point, others to a ten-thousandth of a pixel. */
    static Number number(double value) {
        double v = round(value);
        if (v == Math.rint(v)) {
            return (int) v;
        }
        return v;
    }

    static double round(double value) {
        return Math.rint(value * 10000) / 10000;
    }

    private static double[] rounded(double[] values) {
        double[] out = new double[values.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = round(values[i]);
        }
        return out;
    }

    private static double[] sum(double[] a, double[] b) {
        return new double[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]};
    }
}
