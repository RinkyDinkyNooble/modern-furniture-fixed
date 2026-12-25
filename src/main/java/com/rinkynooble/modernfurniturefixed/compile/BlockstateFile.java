package com.rinkynooble.modernfurniturefixed.compile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Reads which models a blockstate file draws for a block state, as Minecraft does. */
final class BlockstateFile {
    private final JsonObject json;

    /** A model and how it is turned, in degrees. */
    record Placed(String model, int x, int y) {
        static Placed of(JsonElement json) {
            JsonObject first = (json.isJsonArray() ? json.getAsJsonArray().get(0) : json).getAsJsonObject();
            return new Placed(first.get("model").getAsString(), first.has("x") ? first.get("x").getAsInt() : 0, first.has("y") ? first.get("y").getAsInt() : 0);
        }
    }

    BlockstateFile(JsonObject json) {
        this.json = json;
    }

    List<Placed> models(Map<String, String> state) {
        List<Placed> out = new ArrayList<>();
        if (this.json.has("variants")) {
            for (Map.Entry<String, JsonElement> variant : this.json.getAsJsonObject("variants").entrySet()) {
                if (matches(variant.getKey(), state)) {
                    return List.of(Placed.of(variant.getValue()));
                }
            }
        }
        if (this.json.has("multipart")) {
            for (JsonElement element : this.json.getAsJsonArray("multipart")) {
                JsonObject part = element.getAsJsonObject();
                if (!part.has("when") || matches(part.getAsJsonObject("when"), state)) {
                    out.add(Placed.of(part.get("apply")));
                }
            }
        }
        return out;
    }

    private static boolean matches(String variant, Map<String, String> state) {
        for (String pair : variant.split(",")) {
            int at = pair.indexOf('=');
            if (at > 0 && state.containsKey(pair.substring(0, at)) && !pair.substring(at + 1).equals(state.get(pair.substring(0, at)))) {
                return false;
            }
        }
        return true;
    }

    private static boolean matches(JsonObject when, Map<String, String> state) {
        if (when.has("OR") || when.has("AND")) {
            JsonArray all = when.getAsJsonArray(when.has("OR") ? "OR" : "AND");
            for (JsonElement one : all) {
                if (matches(one.getAsJsonObject(), state) == when.has("OR")) {
                    return when.has("OR");
                }
            }
            return !when.has("OR");
        }
        for (Map.Entry<String, JsonElement> entry : when.entrySet()) {
            String value = state.get(entry.getKey());
            String wanted = entry.getValue().getAsString();
            boolean not = wanted.startsWith("!");
            if (value != null && List.of((not ? wanted.substring(1) : wanted).split("\\|")).contains(value) == not) {
                return false;
            }
        }
        return true;
    }
}
