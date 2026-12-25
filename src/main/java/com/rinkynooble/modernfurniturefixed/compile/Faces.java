package com.rinkynooble.modernfurniturefixed.compile;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Leaves out the faces of a model that can never be seen, and lets full blocks beside it hide those on the block's edge. */
final class Faces {
    private Faces() {
    }

    /** {@code opaque}: nothing of the model is see-through, so a box hides what is inside it or against it. */
    static List<Element> trimmed(List<Element> elements, boolean opaque) {
        List<Element> hiding = opaque ? elements.stream().filter(Faces::closed).toList() : List.of();
        List<Element> out = new ArrayList<>();
        for (Element element : elements) {
            Element kept = element.moved(new double[3]);
            for (Map.Entry<String, JsonObject> face : element.faces.entrySet()) {
                int[] side = Element.SIDES.get(face.getKey());
                if (!hasArea(element, side[0]) || element.axis < 0 && hidden(element, side[0], side[1] == 1, hiding)) {
                    kept.faces.remove(face.getKey());
                } else if (element.axis < 0 && element.atEdge(face.getKey())) {
                    kept.faces.get(face.getKey()).addProperty("cullface", face.getKey());
                }
            }
            if (!kept.faces.isEmpty()) {
                out.add(kept);
            }
        }
        return out;
    }

    /** A straight box drawn on all six sides. */
    private static boolean closed(Element element) {
        return element.axis < 0 && element.faces.size() == 6 && hasArea(element, 0) && hasArea(element, 1);
    }

    private static boolean hasArea(Element element, int except) {
        for (int a = 0; a < 3; a++) {
            if (a != except && element.to[a] <= element.from[a]) {
                return false;
            }
        }
        return true;
    }

    /** True if other boxes together cover the whole face from outside. */
    private static boolean hidden(Element element, int axis, boolean max, List<Element> hiding) {
        double plane = max ? element.to[axis] : element.from[axis];
        int u = (axis + 1) % 3;
        int v = (axis + 2) % 3;
        List<Element> over = new ArrayList<>();
        TreeSet<Double> us = new TreeSet<>(List.of(element.from[u], element.to[u]));
        TreeSet<Double> vs = new TreeSet<>(List.of(element.from[v], element.to[v]));
        for (Element other : hiding) {
            boolean outside = max ? other.from[axis] <= plane && other.to[axis] > plane : other.to[axis] >= plane && other.from[axis] < plane;
            if (other != element && outside && other.from[u] < element.to[u] && other.to[u] > element.from[u]
                    && other.from[v] < element.to[v] && other.to[v] > element.from[v]) {
                over.add(other);
                addInside(us, element, u, other);
                addInside(vs, element, v, other);
            }
        }
        if (over.isEmpty()) {
            return false;
        }
        Double[] ua = us.toArray(new Double[0]);
        Double[] va = vs.toArray(new Double[0]);
        for (int i = 0; i + 1 < ua.length; i++) {
            for (int j = 0; j + 1 < va.length; j++) {
                double um = (ua[i] + ua[i + 1]) / 2;
                double vm = (va[j] + va[j + 1]) / 2;
                if (over.stream().noneMatch(o -> o.from[u] < um && o.to[u] > um && o.from[v] < vm && o.to[v] > vm)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void addInside(TreeSet<Double> cuts, Element element, int axis, Element other) {
        for (double at : new double[] {other.from[axis], other.to[axis]}) {
            if (at > element.from[axis] && at < element.to[axis]) {
                cuts.add(at);
            }
        }
    }

    /** True if a model with these fields is drawn without any see-through pixels. */
    static boolean opaque(JsonObject extra) {
        JsonElement type = extra.get("render_type");
        return type == null || type.getAsString().replace("minecraft:", "").equals("solid");
    }
}
