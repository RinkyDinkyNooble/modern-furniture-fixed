package com.rinkynooble.modernfurniturefixed.compile;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;

/** The item model of a piece of furniture whose pack has none: its block models, shown at a size that fits. */
final class ItemModel {
    /** Minecraft's own block display: turn, move and scale by where the item is shown. */
    private static final Object[][] SHOWN = {
        {"gui", new double[] {30, 225, 0}, new double[] {0, 0, 0}, 0.625},
        {"ground", new double[] {0, 0, 0}, new double[] {0, 3, 0}, 0.25},
        {"fixed", new double[] {0, 0, 0}, new double[] {0, 0, 0}, 0.5},
        {"thirdperson_righthand", new double[] {75, 45, 0}, new double[] {0, 2.5, 0}, 0.375},
        {"firstperson_righthand", new double[] {0, 45, 0}, new double[] {0, 0, 0}, 0.4},
        {"firstperson_lefthand", new double[] {0, 225, 0}, new double[] {0, 0, 0}, 0.4}
    };

    private ItemModel() {
    }

    /** {@code id} is the block model drawn, if it is a single one, and {@code drawn} the elements to fit into the slot. */
    static JsonObject of(String id, List<Model> models, List<Element> drawn) {
        JsonObject json = new JsonObject();
        if (models.size() == 1) {
            json.addProperty("parent", id);
        } else {
            json = combined(models);
        }
        double[][] bounds = bounds(drawn);
        double size = Math.max(bounds[1][0] - bounds[0][0], Math.max(bounds[1][1] - bounds[0][1], bounds[1][2] - bounds[0][2]));
        double fit = Math.min(1, 16 / Math.max(size, 1));
        json.addProperty("gui_light", "side");
        JsonObject display = models.get(0).display.deepCopy();
        for (Object[] shown : SHOWN) {
            if (display.has((String) shown[0])) {
                continue;
            }
            double scale = (double) shown[3] * fit;
            double[] turn = (double[]) shown[1];
            double[] move = ((double[]) shown[2]).clone();
            double[] middle = new double[3];
            for (int a = 0; a < 3; a++) {
                middle[a] = ((bounds[0][a] + bounds[1][a]) / 2 - 8) * scale;
            }
            middle = turned(middle, turn);
            for (int a = 0; a < 3; a++) {
                move[a] -= middle[a];
            }
            JsonObject at = new JsonObject();
            at.add("rotation", Element.array(turn));
            at.add("translation", Element.array(move));
            at.add("scale", Element.array(scale, scale, scale));
            display.add((String) shown[0], at);
        }
        json.add("display", display);
        return json;
    }

    /** Turned about y, then about x, in degrees. */
    private static double[] turned(double[] v, double[] degrees) {
        double y = Math.toRadians(degrees[1]);
        double x = v[0] * Math.cos(y) + v[2] * Math.sin(y);
        double z = -v[0] * Math.sin(y) + v[2] * Math.cos(y);
        double t = Math.toRadians(degrees[0]);
        return new double[] {x, v[1] * Math.cos(t) - z * Math.sin(t), v[1] * Math.sin(t) + z * Math.cos(t)};
    }

    /** One model of several, each one's texture names kept apart by its number. */
    private static JsonObject combined(List<Model> models) {
        JsonObject json = new JsonObject();
        JsonObject textures = new JsonObject();
        JsonArray elements = new JsonArray();
        for (int i = 0; i < models.size(); i++) {
            Model model = models.get(i);
            model.extra.entrySet().forEach(e -> json.add(e.getKey(), e.getValue()));
            for (String name : model.textures.keySet()) {
                textures.addProperty(name.equals("particle") ? name : name + "_" + i, model.texture("#" + name));
            }
            for (Element element : model.elements) {
                JsonObject copy = element.write().deepCopy();
                for (String side : copy.getAsJsonObject("faces").keySet()) {
                    JsonObject face = copy.getAsJsonObject("faces").getAsJsonObject(side);
                    face.addProperty("texture", face.get("texture").getAsString() + "_" + i);
                }
                elements.add(copy);
            }
        }
        json.add("textures", textures);
        json.add("elements", elements);
        return json;
    }

    private static double[][] bounds(List<Element> elements) {
        double[][] out = null;
        for (Element element : elements) {
            double[][] e = element.extent();
            if (out == null) {
                out = new double[][] {e[0].clone(), e[1].clone()};
            }
            for (int a = 0; a < 3; a++) {
                out[0][a] = Math.min(out[0][a], e[0][a]);
                out[1][a] = Math.max(out[1][a], e[1][a]);
            }
        }
        return out != null ? out : new double[][] {{0, 0, 0}, {16, 16, 16}};
    }
}
