package com.rinkynooble.modernfurniturefixed.compile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import javax.annotation.Nullable;

/**
 * One piece of furniture as its file describes it ({@code data/<namespace>/furniture/<id>.json}). Every field has a
 * default, so an empty file with a model beside it is a whole piece of furniture. docs/PACKS.md lists the fields.
 */
public final class FurnitureDefinition {
    private static final Set<String> FIELDS = Set.of("name", "model", "facing", "mounts", "split", "hitbox", "hitbox_merge", "hitbox_limit", "passable", "solid",
            "light", "glowing", "sound", "hardness", "resistance", "tools", "burns", "waterloggable", "joins", "storage", "materials", "recipe", "drops");

    private static final List<String> SOUNDS = List.of("break", "step", "place", "hit", "fall");
    /** What Minecraft takes as an id, with or without a namespace. */
    private static final Pattern ID = Pattern.compile("([a-z0-9_.-]+:)?[a-z0-9_./-]+");

    public final String namespace;
    public final String id;
    /** The name by language code; a plain string in the file is English. */
    public final Map<String, String> names = new LinkedHashMap<>();
    public final String model;
    public final boolean facing;
    /** How the piece sits on each surface it can be placed on; empty if it is drawn the same everywhere. */
    public final Map<String, Mount> mounts = new LinkedHashMap<>();
    public final boolean split;
    /** "model", "box" or "full", or null if the file lists the boxes. */
    @Nullable
    public final String hitbox;
    public final List<double[]> hitboxes = new ArrayList<>();
    public final Set<String> hitboxMerge;
    /** The most boxes the hitbox may have. */
    public final int hitboxLimit;
    public final boolean passable;
    public final boolean solid;
    public final int light;
    public final boolean glowing;
    /** A block of Minecraft's that the furniture sounds like, or an object with sounds of its own. */
    public final JsonElement sound;
    public final float hardness;
    public final float resistance;
    public final List<String> tools;
    public final boolean burns;
    public final boolean waterloggable;
    @Nullable
    public final Joins joins;
    @Nullable
    public final Storage storage;
    /** Texture name in the model, or texture id, to a material's name or its values. */
    public final Map<String, JsonElement> materials = new LinkedHashMap<>();
    /** The item a stonecutter cuts this piece from, or null for no recipe. */
    @Nullable
    public final String cutFrom;
    public final int cutCount;
    public final boolean drops;

    /** {@code fit}: moved until it touches the surface, but for {@code gap} pixels. A model of its own if it has one. */
    public record Mount(boolean fit, double gap, @Nullable String model) {
    }

    /**
     * How blocks of a kind become one drawing side by side. A row joins left and right, a column up and down, a flat piece
     * on its four sides. {@code ends} are the models drawn where nothing follows.
     */
    public record Joins(Kind kind, List<String> with, Map<String, String> ends) {
        public enum Kind {
            ROW("left", "right"),
            COLUMN("up", "down"),
            FLAT("north", "east", "south", "west");

            public final List<String> sides;

            Kind(String... sides) {
                this.sides = List.of(sides);
            }
        }
    }

    /** {@code rows} is 0 for a size worked out from how much of its space the furniture fills. */
    public record Storage(int rows, @Nullable List<String> parts, List<String> opensFrom, @Nullable String title, @Nullable String openModel,
            @Nullable String openSound, @Nullable String closeSound) {
    }

    public FurnitureDefinition(String namespace, String id, JsonObject json) {
        this.namespace = namespace;
        this.id = id;
        unknown(json, FIELDS, "");
        if (json.has("name")) {
            if (json.get("name").isJsonObject()) {
                FurnitureFiles.fields(json.getAsJsonObject("name")).forEach((language, name) -> this.names.put(language, name.getAsString()));
            } else {
                this.names.put("en_us", json.get("name").getAsString());
            }
        }
        this.model = json.has("model") ? id(json, "model", "") : namespace + ":block/" + id;
        this.facing = bool(json, "facing", true);
        if (json.has("mounts")) {
            this.readMounts(json.get("mounts"));
        }
        this.split = bool(json, "split", true);
        JsonElement box = json.has("hitbox") ? json.get("hitbox") : new JsonPrimitive("model");
        if (box.isJsonArray()) {
            this.hitbox = null;
            for (JsonElement element : box.getAsJsonArray()) {
                double[] values = Element.doubles(element.getAsJsonArray());
                check(values.length == 6 && values[0] <= values[3] && values[1] <= values[4] && values[2] <= values[5],
                        "a hitbox box is [x0, y0, z0, x1, y1, z1], low corner first");
                this.hitboxes.add(values);
            }
            check(!this.hitboxes.isEmpty(), "\"hitbox\" lists no boxes, so nobody could aim at it; \"passable\" lets players walk through");
        } else {
            this.hitbox = oneOf(box.getAsString(), "hitbox", "model", "box", "full");
        }
        this.hitboxMerge = Set.copyOf(strings(json, "hitbox_merge"));
        this.hitboxLimit = json.has("hitbox_limit") ? json.get("hitbox_limit").getAsInt() : Integer.MAX_VALUE;
        check(this.hitboxLimit > 0, "hitbox_limit is 1 or more");
        this.passable = bool(json, "passable", false);
        this.solid = bool(json, "solid", false);
        this.light = json.has("light") ? json.get("light").getAsInt() : 0;
        check(this.light >= 0 && this.light <= 15, "light is 0 to 15");
        this.glowing = bool(json, "glowing", false);
        this.sound = json.has("sound") ? readSound(json.get("sound")) : new JsonPrimitive("oak_planks");
        this.hardness = json.has("hardness") ? json.get("hardness").getAsFloat() : 1;
        this.resistance = json.has("resistance") ? json.get("resistance").getAsFloat() : 10;
        this.tools = json.has("tools") ? strings(json, "tools") : List.of("axe", "pickaxe");
        this.tools.forEach(tool -> oneOf(tool, "tools", "axe", "pickaxe", "shovel", "hoe"));
        this.burns = bool(json, "burns", false);
        this.waterloggable = bool(json, "waterloggable", false);
        this.joins = json.has("joins") ? readJoins(json.get("joins")) : null;
        this.storage = json.has("storage") && !json.get("storage").equals(new JsonPrimitive(false)) ? readStorage(json.get("storage")) : null;
        if (json.has("materials")) {
            this.materials.putAll(FurnitureFiles.fields(json.getAsJsonObject("materials")));
        }
        if (json.has("recipe") && json.get("recipe").isJsonObject()) {
            JsonObject recipe = json.getAsJsonObject("recipe");
            unknown(recipe, Set.of("cut_from", "count"), "recipe.");
            required(recipe, "cut_from", "recipe.");
            this.cutFrom = checkedId(recipe.get("cut_from").getAsString(), "recipe.cut_from", true);
            this.cutCount = recipe.has("count") ? recipe.get("count").getAsInt() : 1;
        } else {
            this.cutFrom = null;
            this.cutCount = 1;
        }
        this.drops = bool(json, "drops", true);
        check(this.joins == null || this.storage == null || this.storage.openModel() == null, "joined furniture can't have an open_model");
    }

    public String key() {
        return this.namespace + ":" + this.id;
    }

    /** The settings besides the hitboxes that a server and its players have to have alike. */
    public String shared() {
        return this.passable + " " + this.solid + " " + this.light + " " + this.waterloggable + " " + this.hardness + " " + this.tools
                + (this.joins != null ? " " + this.joins.with() : "");
    }

    /** The English name, or one made from the id. */
    public String englishName() {
        String name = this.names.get("en_us");
        if (name != null) {
            return name;
        }
        StringBuilder out = new StringBuilder();
        for (String word : this.id.split("[_/]+")) {
            if (!word.isEmpty()) {
                out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        return out.toString();
    }

    private void readMounts(JsonElement json) {
        if (json.isJsonArray()) {
            json.getAsJsonArray().forEach(name -> this.mounts.put(oneOf(name.getAsString(), "mounts", "floor", "wall", "ceiling"), new Mount(true, 0, null)));
            return;
        }
        for (Map.Entry<String, JsonElement> entry : FurnitureFiles.fields(json.getAsJsonObject()).entrySet()) {
            JsonObject mount = entry.getValue().getAsJsonObject();
            String where = "mounts." + entry.getKey() + ".";
            unknown(mount, Set.of("fit", "gap", "model"), where);
            this.mounts.put(oneOf(entry.getKey(), "mounts", "floor", "wall", "ceiling"),
                    new Mount(bool(mount, "fit", true), mount.has("gap") ? mount.get("gap").getAsDouble() : 0, id(mount, "model", where)));
        }
    }

    private static Joins readJoins(JsonElement json) {
        JsonObject joins = json.isJsonObject() ? json.getAsJsonObject() : new JsonObject();
        unknown(joins, Set.of("kind", "with", "ends"), "joins.");
        if (json.isJsonObject()) {
            required(joins, "kind", "joins.");
        }
        String kind = oneOf(json.isJsonObject() ? joins.get("kind").getAsString() : json.getAsString(), "joins", "row", "column", "flat");
        Map<String, String> ends = new LinkedHashMap<>();
        if (joins.has("ends")) {
            for (Map.Entry<String, JsonElement> end : FurnitureFiles.fields(joins.getAsJsonObject("ends")).entrySet()) {
                String[] known = switch (kind) {
                    case "row" -> new String[] {"left", "right"};
                    case "column" -> new String[] {"up", "down"};
                    default -> new String[] {"side", "corner"};
                };
                ends.put(oneOf(end.getKey(), "joins.ends", known), checkedId(end.getValue().getAsString(), "joins.ends." + end.getKey(), false));
            }
        }
        List<String> with = strings(joins, "with");
        with.forEach(name -> checkedId(name, "joins.with", true));
        return new Joins(Joins.Kind.valueOf(kind.toUpperCase(java.util.Locale.ROOT)), with, ends);
    }

    private static Storage readStorage(JsonElement json) {
        JsonObject storage = json.isJsonObject() ? json.getAsJsonObject() : new JsonObject();
        unknown(storage, Set.of("rows", "parts", "opens_from", "title", "open_model", "open_sound", "close_sound"), "storage.");
        int rows = storage.has("rows") ? storage.get("rows").getAsInt() : 0;
        check(rows >= 0 && rows <= 6, "storage.rows is 1 to 6");
        List<String> from = strings(storage, "opens_from");
        from.forEach(side -> oneOf(side, "storage.opens_from", "front", "back", "left", "right", "top", "bottom"));
        return new Storage(rows, storage.has("parts") ? strings(storage, "parts") : null, from, storage.has("title") ? storage.get("title").getAsString() : null,
                id(storage, "open_model", "storage."), id(storage, "open_sound", "storage."), id(storage, "close_sound", "storage."));
    }

    private static JsonElement readSound(JsonElement json) {
        if (!json.isJsonObject()) {
            checkedId(json.getAsString(), "sound", false);
            return json;
        }
        JsonObject sound = json.getAsJsonObject();
        Set<String> known = new HashSet<>(SOUNDS);
        known.addAll(List.of("like", "volume", "pitch"));
        unknown(sound, known, "sound.");
        id(sound, "like", "sound.");
        SOUNDS.forEach(name -> id(sound, name, "sound."));
        return json;
    }

    // ------------------------------------------------------------------ reading

    private static void check(boolean good, String problem) {
        if (!good) {
            throw new IllegalArgumentException(problem);
        }
    }

    private static void unknown(JsonObject json, Set<String> known, String where) {
        for (String key : json.keySet()) {
            check(known.contains(key) || key.startsWith("_"), "unknown field \"" + where + key + "\"");
        }
    }

    private static void required(JsonObject json, String field, String where) {
        check(json.has(field), "\"" + where + field + "\" is missing");
    }

    /** An id that Minecraft would refuse is found here: once the game runs, it would stop the game. */
    private static String checkedId(String value, String field, boolean orTag) {
        check(ID.matcher(orTag && value.startsWith("#") ? value.substring(1) : value).matches(),
                "\"" + field + "\" can't be \"" + value + "\": an id has only lowercase letters, numbers and _ - . /");
        return value;
    }

    /** A field that names a model or a sound, or null if it isn't there. */
    @Nullable
    private static String id(JsonObject json, String field, String where) {
        return json.has(field) ? checkedId(json.get(field).getAsString(), where + field, false) : null;
    }

    private static String oneOf(String value, String field, String... values) {
        check(List.of(values).contains(value), "\"" + field + "\" can't be \"" + value + "\", only " + String.join(", ", values));
        return value;
    }

    private static boolean bool(JsonObject json, String field, boolean fallback) {
        return json.has(field) ? json.get(field).getAsBoolean() : fallback;
    }


    private static List<String> strings(JsonObject json, String field) {
        List<String> out = new ArrayList<>();
        if (json.has(field)) {
            JsonElement value = json.get(field);
            JsonArray array = value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
            if (!value.isJsonArray()) {
                array.add(value);
            }
            array.forEach(e -> out.add(e.getAsString()));
        }
        return out;
    }
}
