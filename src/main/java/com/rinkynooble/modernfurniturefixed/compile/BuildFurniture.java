package com.rinkynooble.modernfurniturefixed.compile;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import javax.annotation.Nullable;

/**
 * Compiles furniture outside the game: {@code BuildFurniture <pack> <output> [<mod>]}. The Gradle task compileFurniture runs
 * it on the mod's own furniture and puts the output into the jar; it checks any other pack the same way, and then needs the
 * mod's own resources, whose furniture and models a pack can use and change. Everything is worked out before anything is
 * written, and it fails if a piece has a problem.
 */
public final class BuildFurniture {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private final Path pack;
    /** The mod's own resources, or null if they are what is compiled. */
    @Nullable
    private final Path mod;
    private final Map<String, JsonObject> written = new TreeMap<>();
    private final FurnitureFiles.Shared shared = new FurnitureFiles.Shared();
    private final JsonArray index = new JsonArray();
    private final JsonObject materials = new JsonObject();
    private final Set<String> pieces = new HashSet<>();
    private int problems;

    private BuildFurniture(Path pack, @Nullable Path mod) {
        this.pack = pack;
        this.mod = mod;
    }

    public static void main(String[] args) throws IOException {
        BuildFurniture build = new BuildFurniture(Path.of(args[0]), args.length > 2 ? Path.of(args[2]) : null);
        if (!Files.isDirectory(build.pack.resolve("data"))) {
            System.err.println(build.pack + " has no data folder, so it isn't a furniture pack");
            System.exit(1);
        }
        try (Stream<Path> namespaces = Files.list(build.pack.resolve("data"))) {
            for (Path namespace : namespaces.sorted().toList()) {
                if (Files.isDirectory(namespace.resolve(FurnitureFiles.FOLDER))) {
                    build.compile(namespace.getFileName().toString(), namespace.resolve(FurnitureFiles.FOLDER));
                }
            }
        }
        if (build.problems > 0) {
            System.err.println(build.problems + " problems in the furniture, listed above");
            System.exit(1);
        }
        build.write(Path.of(args[1]));
    }

    private void compile(String namespace, Path folder) throws IOException {
        JsonObject defaults = this.shared(namespace, folder, FurnitureFiles.DEFAULTS);
        JsonObject named = this.shared(namespace, folder, FurnitureFiles.MATERIALS);
        if (named != null) {
            FurnitureFiles.fields(named).forEach((texture, material) -> {
                this.tried(texture, () -> Material.of(material));
                String path = "assets/" + texture.replace(":", "/textures/") + ".png";
                if (!Files.isRegularFile(this.pack.resolve(path)) && (this.mod == null || !Files.isRegularFile(this.mod.resolve(path)))) {
                    this.problem(texture, "has a material but is no texture of the pack");
                }
                this.materials.add(texture, material);
            });
        }
        Map<String, Path> files = FurnitureFiles.pieces(folder);
        for (Map.Entry<String, Path> file : files.entrySet()) {
            String id = file.getKey();
            this.tried(namespace + ":" + id, () -> {
                JsonObject own = this.mod != null ? this.ofMod(namespace, id) : null;
                this.piece(namespace, id, FurnitureFiles.merged(own != null ? own : defaults, read(file.getValue())));
            });
        }
        JsonObject tabs = this.shared(namespace, folder, FurnitureFiles.TABS);
        if (tabs != null) {
            this.written.put("mff/tabs.json", tabs);
            FurnitureFiles.fields(tabs).forEach((id, tab) -> this.tried("the tab " + id, () -> this.tab(namespace, id, tab.getAsJsonObject())));
        }
    }

    /** One of the files for a whole namespace, or null if there is none or it can't be read. */
    @Nullable
    private JsonObject shared(String namespace, Path folder, String name) {
        JsonObject[] json = new JsonObject[1];
        this.tried(namespace + "'s " + name, () -> json[0] = read(folder.resolve(name)));
        return json[0];
    }

    /** One of the mod's own pieces, with its defaults, or null if the mod has none of that name. */
    @Nullable
    private JsonObject ofMod(String namespace, String id) {
        Path folder = this.mod.resolve("data").resolve(namespace).resolve(FurnitureFiles.FOLDER);
        JsonObject own = read(folder.resolve(id + ".json"));
        return own != null ? FurnitureFiles.merged(read(folder.resolve(FurnitureFiles.DEFAULTS)), own) : null;
    }

    private void tab(String namespace, String id, JsonObject tab) {
        FurnitureFiles.items(tab).forEach(item -> {
            String key = item.contains(":") ? item : namespace + ":" + item;
            if (key.startsWith(namespace + ":") && !this.pieces.contains(key) && (this.mod == null || this.ofMod(namespace, key.substring(key.indexOf(':') + 1)) == null)
                    && !key.equals("mdm:furniture_parts")) {
                this.problem("the tab " + id, "lists " + item + ", which is no piece of the pack");
            }
        });
    }

    private void piece(String namespace, String id, JsonObject json) {
        FurnitureDefinition definition = new FurnitureDefinition(namespace, id, json);
        FurnitureCompiler.Compiled compiled = FurnitureCompiler.compile(definition, path -> {
            JsonObject own = read(this.pack.resolve(path));
            return own != null || this.mod == null || !path.contains("/models/") ? own : read(this.mod.resolve(path));
        });
        compiled.problems.forEach(problem -> this.problem(definition.key(), problem));
        this.pieces.add(definition.key());
        this.shared.add(definition);
        this.index.add(id);
        compiled.materials.forEach(this.materials::add);
        compiled.data.add("definition", json);
        this.written.putAll(compiled.files);
        this.written.put("mff/blocks/" + id + ".json", compiled.data);
    }

    private void tried(String what, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            this.problem(what, e.getMessage() != null ? e.getMessage() : e.toString());
        }
    }

    private void problem(String what, String problem) {
        System.err.println(what + ": " + problem);
        this.problems++;
    }

    private void write(Path out) throws IOException {
        this.written.putAll(this.shared.files());
        JsonObject list = new JsonObject();
        list.add("furniture", this.index);
        this.written.put("mff/index.json", list);
        this.written.put("mff/materials.json", this.materials);
        for (Map.Entry<String, JsonObject> entry : this.written.entrySet()) {
            Path target = out.resolve(entry.getKey());
            Files.createDirectories(target.getParent());
            Files.writeString(target, GSON.toJson(entry.getValue()), StandardCharsets.UTF_8);
        }
        System.out.println(this.index.size() + " pieces of furniture compiled into " + this.written.size() + " files");
    }

    @Nullable
    private static JsonObject read(Path file) {
        return FurnitureFiles.read(file);
    }
}
