package com.rinkynooble.modernfurniturefixed.compile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import javax.annotation.Nullable;

/** A block model with its parents' fields, as Minecraft puts them together. */
final class Model {
    private static final List<String> KEPT = List.of("render_type", "ambientocclusion", "gui_light");

    final String id;
    List<Element> elements = List.of();
    final Map<String, String> textures = new LinkedHashMap<>();
    /** The fields besides elements and textures that change how the model is drawn. */
    final JsonObject extra = new JsonObject();
    /** How the model is held and shown, by place. */
    final JsonObject display = new JsonObject();
    /** A model file that isn't there, or null. */
    @Nullable
    String missing;
    /** The model of Minecraft's own that the parents end at, or null. */
    @Nullable
    String vanilla;

    private Model(String id) {
        this.id = id;
    }

    /**
     * Reads a model through {@code files}, which gives a model id's JSON or null. Minecraft's own models aren't read: only a
     * client has them, and a server has to make the same hitboxes.
     */
    static Model load(String id, Function<String, JsonObject> files) {
        Model model = new Model(id);
        List<JsonObject> chain = new ArrayList<>();
        String at = id;
        while (at != null && chain.size() < 32) {
            JsonObject json = files.apply(at.contains(":") ? at : "minecraft:" + at);
            if (json == null) {
                if (at.contains(":") && !at.startsWith("minecraft:")) {
                    model.missing = at;
                } else {
                    model.vanilla = at.replace("minecraft:", "");
                }
                break;
            }
            chain.add(json);
            at = json.has("parent") ? json.get("parent").getAsString() : null;
        }
        for (int i = chain.size() - 1; i >= 0; i--) {
            JsonObject json = chain.get(i);
            if (json.has("textures")) {
                json.getAsJsonObject("textures").entrySet().forEach(e -> model.textures.put(e.getKey(), e.getValue().getAsString()));
            }
            for (String key : KEPT) {
                if (json.has(key)) {
                    model.extra.add(key, json.get(key));
                }
            }
            if (json.has("elements")) {
                model.elements = new ArrayList<>();
                for (JsonElement element : json.getAsJsonArray("elements")) {
                    model.elements.add(Element.read(element.getAsJsonObject()));
                }
            }
            if (json.has("display")) {
                json.getAsJsonObject("display").entrySet().forEach(e -> model.display.add(e.getKey(), e.getValue()));
            }
        }
        return model;
    }

    /** The texture a reference such as "#all" ends at. */
    String texture(String reference) {
        for (int i = 0; i < 16 && reference.startsWith("#"); i++) {
            reference = this.textures.getOrDefault(reference.substring(1), "");
        }
        return reference;
    }

    /** This model drawn with other elements, without the faces that can never be seen. */
    JsonObject write(List<Element> drawn) {
        JsonObject json = new JsonObject();
        JsonObject named = new JsonObject();
        this.textures.forEach(named::addProperty);
        json.add("textures", named);
        this.extra.entrySet().forEach(e -> json.add(e.getKey(), e.getValue()));
        JsonArray array = new JsonArray();
        Faces.trimmed(drawn, Faces.opaque(this.extra)).forEach(element -> array.add(element.write()));
        json.add("elements", array);
        return json;
    }

    /** The elements with those drawn only with the named textures (a plant's leaves) replaced by one box round them. */
    List<Element> merged(List<Element> from, Set<String> names) {
        if (names.isEmpty()) {
            return from;
        }
        List<Element> out = new ArrayList<>();
        double[] low = null;
        double[] high = null;
        for (Element element : from) {
            if (element.faces.isEmpty() || !element.faces.values().stream().allMatch(f -> names.contains(this.texture(f.get("texture").getAsString())))) {
                out.add(element);
                continue;
            }
            double[][] extent = element.extent();
            low = low == null ? extent[0].clone() : low;
            high = high == null ? extent[1].clone() : high;
            for (int a = 0; a < 3; a++) {
                low[a] = Math.min(low[a], extent[0][a]);
                high[a] = Math.max(high[a], extent[1][a]);
            }
        }
        if (low != null) {
            out.add(Element.box(low, high));
        }
        return out;
    }
}
