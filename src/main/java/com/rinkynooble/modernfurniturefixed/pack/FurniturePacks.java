package com.rinkynooble.modernfurniturefixed.pack;

import com.google.common.hash.Hashing;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.rinkynooble.modernfurniturefixed.Furniture;
import com.rinkynooble.modernfurniturefixed.ModernFurniture;
import com.rinkynooble.modernfurniturefixed.compile.FurnitureCompiler;
import com.rinkynooble.modernfurniturefixed.compile.FurnitureDefinition;
import com.rinkynooble.modernfurniturefixed.compile.FurnitureFiles;
import com.rinkynooble.modernfurniturefixed.compile.Material;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.forgespi.language.IModFileInfo;

/**
 * Loads all furniture: the mod's own, compiled into the jar, and what players and modpacks add in the
 * {@code furniture_packs} folder of the game. A pack is a folder or a zip laid out like a data pack and a resource pack in
 * one, with a file per piece in {@code data/<namespace>/furniture/}. Blocks are registered before any world or data pack
 * loads, which is why the folder is its own. docs/PACKS.md describes the format.
 */
public final class FurniturePacks {
    public static final String FOLDER = "furniture_packs";
    /** The version of a game without furniture packs. */
    public static final String NONE = "none";
    /** A recipe that is never loaded, in place of one in the mod's jar. */
    private static final JsonObject NO_RECIPE = JsonParser.parseString("{\"type\": \"minecraft:stonecutting\", \"conditions\": [{\"type\": \"forge:false\"}]}").getAsJsonObject();

    /** The packs by name; where two have the same file, the last one's counts. */
    private final List<Source> sources = new ArrayList<>();
    private final Map<ResourceLocation, Furniture> furniture = new LinkedHashMap<>();
    private final Map<ResourceLocation, FurnitureTab> tabs = new LinkedHashMap<>();
    /** The definitions that came from packs; what they look like is compiled again each time a client's resources load. */
    private final Map<ResourceLocation, FurnitureDefinition> added = new LinkedHashMap<>();
    /** The loot tables and recipes made for them, which no model changes. */
    private final Map<ResourceLocation, Map<String, JsonObject>> data = new HashMap<>();
    /** The mod's own pieces that packs change, as they are without them. */
    private final Map<ResourceLocation, Furniture> changed = new HashMap<>();
    /** What a server and its players must have alike, by piece. */
    private final Map<ResourceLocation, String> shared = new TreeMap<>();
    /** Material by texture id: the mod's, those that packs give to textures of their own accord, and their furniture's. */
    private final Map<String, JsonElement> materials = new ConcurrentHashMap<>();

    /** A pack's name and the folder that holds its {@code assets} and {@code data}. */
    private record Source(String name, Path root) {
    }

    private FurniturePacks() {
    }

    public static FurniturePacks load() {
        FurniturePacks packs = new FurniturePacks();
        long start = System.nanoTime();
        Map<JsonArray, Furniture.Look> looks = new ConcurrentHashMap<>();
        Map<ResourceLocation, JsonObject> builtIn = packs.loadBuiltIn(looks);
        long own = System.nanoTime();
        int count = packs.furniture.size();
        packs.findSources(FMLPaths.GAMEDIR.get().resolve(FOLDER));
        for (Source source : packs.sources) {
            try {
                packs.loadPack(source, builtIn, looks);
            } catch (IOException | RuntimeException e) {
                ModernFurniture.LOGGER.error("Furniture pack {} can't be read", source.name(), e);
            }
        }
        ModernFurniture.LOGGER.info("Loaded {} pieces of furniture in {} ms, and {} more or changed from {} packs in {} ms", count,
                (own - start) / 1_000_000, packs.added.size(), packs.sources.size(), (System.nanoTime() - own) / 1_000_000);
        return packs;
    }

    /**
     * Forgets a piece that couldn't be registered: a tag that names a block that isn't there would be lost whole. Gives the
     * mod's own piece if a pack was changing one, which would otherwise be gone from every world.
     */
    @Nullable
    public Furniture leaveOut(ResourceLocation id) {
        this.added.remove(id);
        return this.changed.remove(id);
    }

    public Collection<Furniture> furniture() {
        return this.furniture.values();
    }

    public Map<ResourceLocation, FurnitureTab> tabs() {
        return this.tabs;
    }

    /** The same on a server and a client whose packs give the same blocks, states and hitboxes, whatever else differs. */
    public String version() {
        return this.shared.isEmpty() ? NONE : Hashing.sha256().hashString(this.shared.toString(), StandardCharsets.UTF_8).toString().substring(0, 12);
    }

    // ------------------------------------------------------------------ the mod's own furniture

    private Map<ResourceLocation, JsonObject> loadBuiltIn(Map<JsonArray, Furniture.Look> looks) {
        List<String> ids = new ArrayList<>();
        ofMod("mff/index.json").getAsJsonArray("furniture").forEach(id -> ids.add(id.getAsString()));
        Map<ResourceLocation, JsonObject> definitions = new ConcurrentHashMap<>();
        List<Furniture> pieces = ids.parallelStream().map(id -> {
            JsonObject data = ofMod("mff/blocks/" + id + ".json");
            Furniture piece = new Furniture(new FurnitureDefinition(ModernFurniture.ID, id, data.getAsJsonObject("definition")), data, looks);
            definitions.put(piece.id, data.getAsJsonObject("definition"));
            return piece;
        }).toList();
        pieces.forEach(piece -> this.furniture.put(piece.id, piece));
        this.tabs.putAll(FurnitureTab.read(ModernFurniture.ID, ofMod("mff/tabs.json"), problem -> ModernFurniture.LOGGER.error("{}", problem)));
        this.materials.putAll(FurnitureFiles.fields(ofMod("mff/materials.json")));
        return definitions;
    }

    private static JsonObject ofMod(String path) {
        return FurnitureFiles.read(inMod(ModernFurniture.ID, path));
    }

    /** A file in a mod's jar, which may not exist, or null if the mod isn't installed. */
    @Nullable
    private static Path inMod(String namespace, String path) {
        IModFileInfo mod = ModList.get().getModFileById(namespace);
        return mod != null ? mod.getFile().findResource(path.split("/")) : null;
    }

    // ------------------------------------------------------------------ packs

    private void findSources(Path folder) {
        List<Path> found;
        try {
            Files.createDirectories(folder);
            try (Stream<Path> files = Files.list(folder)) {
                found = files.sorted(Comparator.comparing(file -> file.getFileName().toString())).toList();
            }
        } catch (IOException e) {
            ModernFurniture.LOGGER.error("The {} folder can't be read", FOLDER, e);
            return;
        }
        for (Path file : found) {
            String name = file.getFileName().toString();
            boolean zip = !Files.isDirectory(file) && name.toLowerCase(Locale.ROOT).endsWith(".zip");
            if (name.startsWith(".") || !zip && !Files.isDirectory(file)) {
                continue;
            }
            try {
                Path root = root(zip ? FileSystems.newFileSystem(file).getPath("/") : file);
                if (root != null) {
                    this.sources.add(new Source(zip ? name.substring(0, name.length() - ".zip".length()) : name, root));
                } else {
                    ModernFurniture.LOGGER.warn("Furniture pack {} is left out: it has no data and no assets folder", name);
                }
            } catch (IOException | RuntimeException e) {
                ModernFurniture.LOGGER.error("Furniture pack {} is left out, it can't be opened: {}", name, reason(e));
            }
        }
    }

    /** The folder with the pack's files: the pack itself, or the one folder in it that has them, as many zips are made. */
    @Nullable
    private static Path root(Path folder) throws IOException {
        if (hasFiles(folder)) {
            return folder;
        }
        try (Stream<Path> files = Files.list(folder)) {
            List<Path> inside = files.filter(FurniturePacks::hasFiles).toList();
            return inside.size() == 1 ? inside.get(0) : null;
        }
    }

    private static boolean hasFiles(Path folder) {
        return Files.isDirectory(folder.resolve("data")) || Files.isDirectory(folder.resolve("assets"));
    }

    private void loadPack(Source source, Map<ResourceLocation, JsonObject> known, Map<JsonArray, Furniture.Look> looks) throws IOException {
        Path data = source.root().resolve("data");
        if (!Files.isDirectory(data)) {
            return;
        }
        List<Path> namespaces;
        try (Stream<Path> files = Files.list(data)) {
            namespaces = files.sorted().toList();
        }
        for (Path path : namespaces) {
            String namespace = path.getFileName().toString().replace("/", "");
            Path folder = path.resolve(FurnitureFiles.FOLDER);
            if (!Files.isDirectory(folder)) {
                continue;
            }
            JsonObject defaults = readOrReport(source, folder.resolve(FurnitureFiles.DEFAULTS));
            JsonObject given = readOrReport(source, folder.resolve(FurnitureFiles.MATERIALS));
            if (given != null) {
                FurnitureFiles.fields(given).forEach((texture, material) -> this.loadMaterial(source, texture, material));
            }
            List<ResourceLocation> loaded = new ArrayList<>();
            FurnitureFiles.pieces(folder).forEach((id, file) -> {
                if (this.loadPiece(source, namespace, id, file, defaults, known, looks)) {
                    loaded.add(new ResourceLocation(namespace, id));
                }
            });
            this.loadTabs(source, namespace, readOrReport(source, folder.resolve(FurnitureFiles.TABS)), loaded);
        }
    }

    private void loadMaterial(Source source, String texture, JsonElement material) {
        try {
            Material.of(material);
            ResourceLocation id = ResourceLocation.tryParse(texture);
            if (id == null || id.getNamespace().equals("minecraft")) {
                throw new IllegalArgumentException("it has to be the id of a texture in a pack, such as \"mypack:block/chrome\"");
            }
            this.materials.put(id.toString(), material);
        } catch (RuntimeException e) {
            ModernFurniture.LOGGER.error("Furniture pack {}: the material of {} is left out: {}", source.name(), texture, reason(e));
        }
    }

    /** A tab that is there already gets the new items. Without a file, what no tab has goes into one with the pack's name. */
    private void loadTabs(Source source, String namespace, @Nullable JsonObject json, List<ResourceLocation> loaded) {
        if (json != null) {
            FurnitureTab.read(namespace, json, problem -> ModernFurniture.LOGGER.error("Furniture pack {}: {}", source.name(), problem))
                    .forEach((id, tab) -> this.tabs.merge(id, tab, FurnitureTab::with));
            return;
        }
        List<ResourceLocation> left = loaded.stream().filter(id -> this.tabs.values().stream().noneMatch(tab -> tab.items().contains(id))).toList();
        if (!left.isEmpty()) {
            this.tabs.merge(new ResourceLocation(namespace, "furniture"), new FurnitureTab(source.name(), left.get(0), left), FurnitureTab::with);
        }
    }

    /** A pack may also name furniture that is there already; its file then changes only the fields it has. */
    private boolean loadPiece(Source source, String namespace, String id, Path file, @Nullable JsonObject defaults, Map<ResourceLocation, JsonObject> known,
            Map<JsonArray, Furniture.Look> looks) {
        try {
            ResourceLocation key = new ResourceLocation(namespace, id);
            JsonObject json = FurnitureFiles.merged(known.containsKey(key) ? known.get(key) : defaults, FurnitureFiles.read(file));
            FurnitureDefinition definition = new FurnitureDefinition(namespace, id, json);
            FurnitureCompiler.Compiled compiled = FurnitureCompiler.compile(definition, this::file);
            Furniture piece = new Furniture(definition, compiled.data, looks);
            compiled.problems.forEach(problem -> ModernFurniture.LOGGER.warn("Furniture pack {}: {}: {}", source.name(), key, problem));
            Furniture before = this.furniture.put(key, piece);
            if (before != null && !this.added.containsKey(key)) {
                this.changed.put(key, before);
            }
            this.added.put(key, definition);
            this.data.put(key, compiled.files.entrySet().stream().filter(made -> made.getKey().startsWith("data/"))
                    .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
            this.materials.putAll(compiled.materials);
            this.shared.put(key, compiled.data + " " + definition.shared());
            known.put(key, json);
            return true;
        } catch (RuntimeException e) {
            ModernFurniture.LOGGER.error("Furniture pack {}: {}:{} is left out: {}", source.name(), namespace, id, reason(e));
            return false;
        }
    }

    private static String reason(Throwable e) {
        return e.getMessage() != null ? e.getMessage() : e.toString();
    }

    @Nullable
    private static JsonObject readOrReport(Source source, Path file) {
        try {
            return FurnitureFiles.read(file);
        } catch (RuntimeException e) {
            ModernFurniture.LOGGER.error("Furniture pack {}: {} is left out: {}", source.name(), file, reason(e));
            return null;
        }
    }

    /**
     * A pack file's JSON by path, the last pack's first; models of installed mods can be used too. Minecraft's own can't: a
     * server doesn't have them, and would make other hitboxes than its players.
     */
    @Nullable
    private JsonObject file(String path) {
        for (int i = this.sources.size() - 1; i >= 0; i--) {
            JsonObject json = FurnitureFiles.read(this.sources.get(i).root().resolve(path));
            if (json != null) {
                return json;
            }
        }
        if (!path.startsWith("assets/") || !path.contains("/models/") || path.startsWith("assets/minecraft/")) {
            return null;
        }
        // The mod's own models are in the jar twice: compiled, and as they were made, for packs that change its furniture.
        String own = "assets/" + ModernFurniture.ID + "/models/";
        return path.startsWith(own) ? ofMod("mff/models/" + path.substring(own.length())) : FurnitureFiles.read(inMod(path.split("/")[1], path));
    }

    // ------------------------------------------------------------------ handing the packs to the game

    /** The files made for the packs' furniture: for a client from their models as they are now. */
    private Map<String, JsonObject> generated(PackType type) {
        Map<String, JsonObject> files = new HashMap<>();
        FurnitureFiles.Shared all = new FurnitureFiles.Shared();
        this.added.forEach((id, definition) -> {
            all.add(definition);
            Furniture before = this.changed.get(id);
            if (before == null) {
                all.nameFromId(definition);
            } else {
                all.remove(before.definition, definition);
            }
            if (type == PackType.CLIENT_RESOURCES) {
                try {
                    files.putAll(FurnitureCompiler.compile(definition, this::file).files);
                } catch (RuntimeException e) {
                    ModernFurniture.LOGGER.error("Furniture {} can't be drawn: {}", id, reason(e));
                }
                return;
            }
            files.putAll(this.data.get(id));
            if (before != null && before.definition.cutFrom != null && definition.cutFrom == null) {
                files.put("data/" + id.getNamespace() + "/recipes/cutting/" + id.getPath() + ".json", NO_RECIPE);
            }
        });
        files.putAll(all.files());
        return files;
    }

    /** Material by texture id. */
    Map<String, JsonElement> materials() {
        return this.materials;
    }

    /** A texture's file in the packs or in an installed mod, or null. */
    @Nullable
    Path texture(ResourceLocation texture) {
        String path = "assets/" + texture.getNamespace() + "/textures/" + texture.getPath() + ".png";
        for (int i = this.sources.size() - 1; i >= 0; i--) {
            Path file = this.sources.get(i).root().resolve(path);
            if (Files.isRegularFile(file)) {
                return file;
            }
        }
        Path file = inMod(texture.getNamespace(), path);
        return file != null && Files.isRegularFile(file) ? file : null;
    }

    /**
     * All furniture packs are one pack to the game, over the mods' files, which they may change, and under a player's own
     * resource packs, once those are moved over it. The material maps are under everything, so any pack's own maps count.
     */
    public void addPackFinders(AddPackFindersEvent event) {
        event.addRepositorySource(packs -> {
            if (!this.sources.isEmpty()) {
                packs.accept(pack("modern_furniture_packs", "Furniture Packs", "From the " + FOLDER + " folder", event.getPackType(), Pack.Position.TOP,
                        id -> this.open(id, event.getPackType())));
            }
            if (event.getPackType() == PackType.CLIENT_RESOURCES) {
                packs.accept(pack("modern_furniture_materials", "Modern Furniture", "Materials for shaders", event.getPackType(), Pack.Position.BOTTOM,
                        id -> new MaterialPack(id, this)));
            }
        });
    }

    private PackResources open(String id, PackType type) {
        List<PackResources> packs = new ArrayList<>();
        for (int i = this.sources.size() - 1; i >= 0; i--) {
            packs.add(files(this.sources.get(i)));
        }
        packs.add(new GeneratedPack(id + "/generated", () -> this.generated(type)));
        return new CombinedPack(id, packs);
    }

    /** A pack's own files. Minecraft takes a zip without one of the two folders for a broken one, each time it loads. */
    private static PackResources files(Source source) {
        return new PathPackResources(FOLDER + "/" + source.name(), source.root(), false) {
            @Override
            public Set<String> getNamespaces(PackType type) {
                return Files.isDirectory(source.root().resolve(type.getDirectory())) ? super.getNamespaces(type) : Set.of();
            }
        };
    }

    private static Pack pack(String id, String title, String about, PackType type, Pack.Position position, Pack.ResourcesSupplier resources) {
        Pack.Info info = new Pack.Info(Component.literal(about), GeneratedPack.DATA_FORMAT, GeneratedPack.RESOURCE_FORMAT, FeatureFlagSet.of(), position == Pack.Position.BOTTOM);
        return Pack.create(id, Component.literal(title), true, resources, info, type, position, false, PackSource.BUILT_IN);
    }
}
