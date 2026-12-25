package com.rinkynooble.modernfurniturefixed.compile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import javax.annotation.Nullable;

/** Where furniture files are, how a namespace's defaults apply to them, and the files many pieces share. */
public final class FurnitureFiles {
    /** The folder under {@code data/<namespace>/}. */
    public static final String FOLDER = "furniture";
    /** Fields every piece of a namespace starts from. */
    public static final String DEFAULTS = "_defaults.json";

    /** The namespace's creative tabs. */
    public static final String TABS = "_tabs.json";
    /** Materials by texture, for all of a namespace's textures. */
    public static final String MATERIALS = "_materials.json";

    private FurnitureFiles() {
    }

    /** A file's fields without its notes, which start with an underscore. */
    public static Map<String, JsonElement> fields(JsonObject json) {
        Map<String, JsonElement> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            if (!entry.getKey().startsWith("_")) {
                out.put(entry.getKey(), entry.getValue());
            }
        }
        return out;
    }

    /** {@code own} on top of {@code defaults}: objects are merged field by field, everything else is replaced. */
    public static JsonObject merged(@Nullable JsonObject defaults, JsonObject own) {
        if (defaults == null) {
            return own;
        }
        JsonObject out = defaults.deepCopy();
        for (Map.Entry<String, JsonElement> entry : own.entrySet()) {
            JsonElement under = out.get(entry.getKey());
            out.add(entry.getKey(), under != null && under.isJsonObject() && entry.getValue().isJsonObject()
                    ? merged(under.getAsJsonObject(), entry.getValue().getAsJsonObject()) : entry.getValue());
        }
        return out;
    }

    /** A tab's items as its file lists them. */
    public static List<String> items(JsonObject tab) {
        if (!tab.has("items") || !tab.get("items").isJsonArray() || tab.getAsJsonArray("items").isEmpty()) {
            throw new IllegalArgumentException("a tab needs \"items\", a list of furniture");
        }
        List<String> out = new ArrayList<>();
        tab.getAsJsonArray("items").forEach(item -> out.add(item.getAsString()));
        return out;
    }

    /** The files of a namespace's pieces by id, in folders too, in the order of their ids. */
    public static Map<String, Path> pieces(Path folder) throws IOException {
        Map<String, Path> out = new TreeMap<>();
        try (Stream<Path> found = Files.walk(folder)) {
            found.filter(file -> file.toString().endsWith(".json")).forEach(file -> {
                String name = folder.relativize(file).toString().replace('\\', '/');
                if (!name.startsWith("_")) {
                    out.put(name.substring(0, name.length() - ".json".length()), file);
                }
            });
        }
        return out;
    }

    /** A file's JSON, or null if there is no such file. */
    @Nullable
    public static JsonObject read(@Nullable Path file) {
        if (file == null || !Files.isRegularFile(file)) {
            return null;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException e) {
            throw new IllegalArgumentException(file.getFileName() + " isn't valid JSON: " + e.getMessage());
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read " + file, e);
        }
    }

    /** The block tags (what mines each piece faster, all furniture, all storage) and the names of pieces that give one. */
    public static final class Shared {
        private final Map<String, TreeSet<String>> tags = new TreeMap<>();
        private final Map<String, TreeSet<String>> removed = new TreeMap<>();
        private final Map<String, JsonObject> names = new TreeMap<>();

        public void add(FurnitureDefinition definition) {
            tagsOf(definition).forEach(path -> this.tags.computeIfAbsent(path, t -> new TreeSet<>()).add(definition.key()));
            definition.names.forEach((language, name) -> this.name(definition, language, "block", name));
            if (definition.storage != null) {
                if (definition.storage.title() != null) {
                    this.name(definition, "en_us", "container", definition.storage.title());
                } else {
                    definition.names.forEach((language, name) -> this.name(definition, language, "container", name));
                }
            }
        }

        /** Names a piece whose file gives no English name after its id. */
        public void nameFromId(FurnitureDefinition definition) {
            if (!definition.names.containsKey("en_us")) {
                this.name(definition, "en_us", "block", definition.englishName());
            }
        }

        /** Takes a piece out of the tags it had {@code before} it was changed and has no longer. */
        public void remove(FurnitureDefinition before, FurnitureDefinition definition) {
            TreeSet<String> gone = tagsOf(before);
            gone.removeAll(tagsOf(definition));
            gone.forEach(path -> this.removed.computeIfAbsent(path, t -> new TreeSet<>()).add(definition.key()));
        }

        private static TreeSet<String> tagsOf(FurnitureDefinition definition) {
            TreeSet<String> paths = new TreeSet<>();
            definition.tools.forEach(tool -> paths.add("minecraft/tags/blocks/mineable/" + tool));
            paths.add("mdm/tags/blocks/furniture");
            if (definition.storage != null) {
                paths.add("mdm/tags/blocks/storage");
            }
            return paths;
        }

        private void name(FurnitureDefinition definition, String language, String kind, String name) {
            this.names.computeIfAbsent("assets/" + definition.namespace + "/lang/" + language + ".json", l -> new JsonObject())
                    .addProperty(kind + "." + definition.namespace + "." + definition.id.replace('/', '.'), name);
        }

        public Map<String, JsonObject> files() {
            Map<String, JsonObject> out = new TreeMap<>(this.names);
            TreeSet<String> paths = new TreeSet<>(this.tags.keySet());
            paths.addAll(this.removed.keySet());
            for (String path : paths) {
                JsonObject tag = new JsonObject();
                tag.add("values", list(this.tags.get(path)));
                if (this.removed.containsKey(path)) {
                    tag.add("remove", list(this.removed.get(path)));
                }
                out.put("data/" + path + ".json", tag);
            }
            return out;
        }

        private static JsonArray list(@Nullable TreeSet<String> ids) {
            JsonArray out = new JsonArray();
            if (ids != null) {
                ids.forEach(out::add);
            }
            return out;
        }
    }
}
