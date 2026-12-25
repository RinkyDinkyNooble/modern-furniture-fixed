package com.rinkynooble.modernfurniturefixed.compile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.rinkynooble.modernfurniturefixed.compile.FurnitureDefinition.Joins;
import com.rinkynooble.modernfurniturefixed.compile.FurnitureDefinition.Mount;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import javax.annotation.Nullable;

/**
 * Works out everything a definition leaves out, from its models: a hitbox for every block state, the parts of furniture
 * larger than one block with a model each, how it sits on each surface, and the blockstate, item model, loot table and
 * recipe its pack doesn't have. The mod's own furniture is compiled when the jar is built, a pack's when the game starts.
 */
public final class FurnitureCompiler {
    private static final String[] FACINGS = {"north", "east", "south", "west"};
    private static final Set<Double> ANGLES = Set.of(-45.0, -22.5, 0.0, 22.5, 45.0);
    /** Minecraft's models that fill their block. */
    private static final Pattern WHOLE_BLOCKS = Pattern.compile("block/(cube|orientable).*|block/leaves");

    private final FurnitureDefinition definition;
    private final Function<String, JsonObject> files;
    private final Compiled out;
    /** Every model the furniture uses, by id. */
    private final Map<String, Model> models = new LinkedHashMap<>();
    /** How far each surface moves a joined piece's models. */
    private final Map<String, double[]> shifts = new LinkedHashMap<>();
    /** The model drawn for the item, and its elements. */
    private String shownId;
    private List<Element> shownElements;

    /** What the game needs to know of a piece, the files made for it, and what is wrong with it. */
    public static final class Compiled {
        /** The hitboxes, parts and storage, as {@code mff/blocks/<id>.json} holds them. */
        public final JsonObject data = new JsonObject();
        /** Resource and data files by path, such as {@code assets/mdm/blockstates/boxes.json}. */
        public final Map<String, JsonObject> files = new LinkedHashMap<>();
        /** Material by texture id. */
        public final Map<String, JsonElement> materials = new LinkedHashMap<>();
        public final List<String> problems = new ArrayList<>();
    }

    private FurnitureCompiler(FurnitureDefinition definition, Function<String, JsonObject> files) {
        this.definition = definition;
        this.files = files;
        this.out = new Compiled();
    }

    /** {@code files} gives a pack file's JSON by path, or null if there is none. */
    public static Compiled compile(FurnitureDefinition definition, Function<String, JsonObject> files) {
        return new FurnitureCompiler(definition, files).run();
    }

    private Compiled run() {
        FurnitureDefinition d = this.definition;
        this.out.data.add("variants", new JsonObject());
        if (!d.facing && d.mounts.containsKey("wall")) {
            this.problem("with \"facing\": false it can't turn to the wall it is placed on, and always stands at the south side of its block");
        }
        String blockstatePath = "assets/" + d.namespace + "/blockstates/" + d.id + ".json";
        JsonObject authored = this.files.apply(blockstatePath);
        List<Model> shown;
        if (authored != null || d.joins != null) {
            JsonObject blockstate = authored != null ? authored : this.joinedBlockstate();
            if (authored == null) {
                this.out.files.put(blockstatePath, blockstate);
            }
            shown = this.wholeStates(new BlockstateFile(blockstate));
        } else {
            JsonObject variants = new JsonObject();
            shown = this.pieces(variants);
            JsonObject blockstate = new JsonObject();
            blockstate.add("variants", variants);
            this.out.files.put(blockstatePath, blockstate);
        }
        this.materials();
        this.otherFiles(shown);
        return this.out;
    }

    private Model model(String id) {
        Model known = this.models.get(id);
        if (known != null) {
            return known;
        }
        FurnitureDefinition d = this.definition;
        if (!id.contains(":")) {
            this.problem("the model \"" + id + "\" has no namespace, so it is one of Minecraft's; a pack's is \"" + d.namespace + ":" + id + "\"");
        }
        Model model = Model.load(id, key -> {
            String[] at = key.split(":", 2);
            return this.files.apply("assets/" + at[0] + "/models/" + at[1] + ".json");
        });
        this.models.put(id, model);
        if (model.missing != null) {
            this.problem("no model " + model.missing);
        } else if (model.elements.isEmpty() && model.vanilla != null && !WHOLE_BLOCKS.matcher(model.vanilla).matches()
                && d.hitbox != null && !d.hitbox.equals("full")) {
            this.problem("model " + id + " has no boxes but those of Minecraft's " + model.vanilla
                    + ", which the mod doesn't read, so its hitbox is a whole block; copy that model into the pack, or list the boxes in \"hitbox\"");
        }
        for (Element element : model.elements) {
            if (!element.drawable()) {
                this.problem("model " + id + " has a box from " + Arrays.toString(element.from) + " to " + Arrays.toString(element.to)
                        + "; Minecraft only draws -16 to 32, low corner first");
            }
            if (!ANGLES.contains(element.angle())) {
                this.problem("model " + id + " has a box turned by " + element.angle() + "; Minecraft only takes steps of 22.5 up to 45");
            }
        }
        return model;
    }

    private void problem(String text) {
        if (!this.out.problems.contains(text)) {
            this.out.problems.add(text);
        }
    }

    // ------------------------------------------------------------------ pieces that stand alone

    /** One way the furniture is drawn: on a surface, open or closed. */
    private record Look(@Nullable String mount, @Nullable Boolean open, Model model, List<Element> elements, List<double[]> boxes) {
        String name() {
            String open = Boolean.TRUE.equals(this.open) ? "open" : "";
            return this.mount == null ? open : open.isEmpty() ? this.mount : this.mount + "_" + open;
        }

        String state(String facing) {
            List<String> pairs = new ArrayList<>();
            if (this.mount != null) {
                pairs.add("face=" + this.mount);
            }
            if (facing != null) {
                pairs.add("facing=" + facing);
            }
            if (this.open != null) {
                pairs.add("open=" + this.open);
            }
            return String.join(",", pairs);
        }
    }

    /** The looks of the furniture on each surface; those that share a surface share their parts. */
    private List<List<Look>> looks() {
        FurnitureDefinition d = this.definition;
        List<List<Look>> out = new ArrayList<>();
        Map<String, Mount> mounts = new LinkedHashMap<>(d.mounts);
        if (mounts.isEmpty()) {
            mounts.put("", new Mount(false, 0, null));
        }
        String openModel = d.storage != null ? d.storage.openModel() : null;
        mounts.forEach((name, mount) -> {
            Model model = this.model(mount.model() != null ? mount.model() : d.model);
            double[] by = mount.fit() ? shift(name, mount.gap(), model.elements) : new double[3];
            String at = d.mounts.size() > 1 ? name : null;
            List<Look> looks = new ArrayList<>();
            looks.add(this.look(at, openModel != null ? false : null, model, by));
            if (openModel != null) {
                looks.add(this.look(at, true, this.model(openModel), by));
            }
            out.add(looks);
        });
        return out;
    }

    private Look look(@Nullable String mount, @Nullable Boolean open, Model model, double[] by) {
        boolean moved = by[0] != 0 || by[1] != 0 || by[2] != 0;
        return new Look(mount, open, model, moved ? model.elements.stream().map(e -> e.moved(by)).toList() : model.elements, moved(this.definition.hitboxes, by));
    }

    private static List<double[]> moved(List<double[]> boxes, double[] by) {
        return boxes.stream().map(b -> new double[] {b[0] + by[0], b[1] + by[1], b[2] + by[2], b[3] + by[0], b[4] + by[1], b[5] + by[2]}).toList();
    }

    /** How far a model moves to touch the floor below it, the ceiling above it or the wall behind it. */
    private static double[] shift(String mount, double gap, List<Element> elements) {
        double[] by = new double[3];
        if (!elements.isEmpty()) {
            switch (mount) {
                case "floor" -> by[1] = gap - elements.stream().mapToDouble(e -> e.extent()[0][1]).min().orElse(0);
                case "ceiling" -> by[1] = 16 - gap - elements.stream().mapToDouble(e -> e.extent()[1][1]).max().orElse(16);
                default -> by[2] = 16 - gap - elements.stream().mapToDouble(e -> e.extent()[1][2]).max().orElse(16);
            }
        }
        return new double[] {0, Element.round(by[1]), Element.round(by[2])};
    }


    private List<Model> pieces(JsonObject blockstate) {
        FurnitureDefinition d = this.definition;
        List<List<Look>> looks = this.looks();
        List<List<Split.Cell>> cells = new ArrayList<>();
        for (List<Look> mounted : looks) {
            List<Element> all = new ArrayList<>();
            mounted.forEach(look -> all.addAll(look.elements()));
            cells.add(d.split ? Split.cells(all) : List.of(Split.Cell.MAIN));
        }
        boolean split = cells.stream().anyMatch(c -> c.size() > 1);
        Set<String> parts = new LinkedHashSet<>();
        Map<String, Double> filled = new LinkedHashMap<>();
        for (int i = 0; i < looks.size(); i++) {
            for (Look look : looks.get(i)) {
                this.piece(blockstate, look, cells.get(i), split, parts, filled);
            }
        }
        for (int i = 0; i < looks.size() && split; i++) {
            for (Look look : looks.get(i)) {
                this.unusedParts(blockstate, look, cells.get(i), parts);
            }
        }
        if (split) {
            JsonArray names = new JsonArray();
            parts.forEach(names::add);
            this.out.data.add("parts", names);
        }
        // On every surface it can be on, the piece has these parts; the one that keeps the items has to be among them.
        List<String> always = parts.stream().filter(part -> cells.stream().allMatch(all -> all.stream().anyMatch(cell -> cell.partName().equals(part)))).toList();
        this.storage(split, filled, always);
        if (d.mounts.isEmpty() && d.hitbox != null) {
            this.floating(looks.get(0).get(0).elements());
        }
        return List.of(looks.get(0).get(0).model());
    }

    private void piece(JsonObject blockstate, Look look, List<Split.Cell> cells, boolean split, Set<String> parts, Map<String, Double> filled) {
        String folder = this.definition.id + (look.name().isEmpty() ? "" : "/" + look.name());
        // A piece three blocks high that is moved to the floor is too high to draw from one block. Its parts still can be.
        List<Element> drawn = split && !drawable(look.elements()) ? look.model().elements : look.elements();
        String whole = drawn.isEmpty() ? look.model().id : this.generated(folder, look.model(), drawn);
        if (this.shownId == null) {
            this.shownId = whole;
            this.shownElements = drawn;
        }
        List<int[]> box = this.hitbox(look, drawn, Split.Cell.MAIN, List.of(), split ? -16 : 0, split ? 32 : 16);
        for (int turn = 0; turn < (this.definition.facing ? 4 : 1); turn++) {
            this.variant(blockstate, look, turn, split ? "whole" : null, whole, box, null);
        }
        if (!split) {
            filled.putIfAbsent("", Hitbox.filled(box));
            return;
        }
        Map<Split.Cell, String> models = new LinkedHashMap<>();
        Map<Split.Cell, List<int[]>> boxes = new LinkedHashMap<>();
        for (Split.Cell cell : cells) {
            List<Element> slice = Split.slice(look.elements(), cell, cells);
            models.put(cell, this.generated(folder + "/" + cell.partName(), look.model(), slice));
            boxes.put(cell, this.hitbox(look, slice, cell, cells, 0, 16));
            parts.add(cell.partName());
            filled.putIfAbsent(cell.partName(), Hitbox.filled(boxes.get(cell)));
        }
        for (int turn = 0; turn < (this.definition.facing ? 4 : 1); turn++) {
            for (Split.Cell cell : cells) {
                this.variant(blockstate, look, turn, cell.partName(), models.get(cell), boxes.get(cell), cell);
            }
        }
    }

    /** Parts the furniture only has on another surface: block states that exist and are never placed. */
    private void unusedParts(JsonObject blockstate, Look look, List<Split.Cell> cells, Set<String> parts) {
        for (String part : parts) {
            for (int turn = 0; turn < (this.definition.facing ? 4 : 1) && cells.stream().noneMatch(cell -> cell.partName().equals(part)); turn++) {
                this.variant(blockstate, look, turn, part, "minecraft:block/air", List.of(), null);
            }
        }
    }

    /** A model drawn with other elements, as a file of its own. */
    private String generated(String path, Model model, List<Element> drawn) {
        String ns = this.definition.namespace;
        if (drawable(model.elements) && !drawable(drawn)) {
            this.problem("moved to touch what it is placed on, model " + model.id + " reaches further than Minecraft draws, -16 to 32");
        }
        this.out.files.put("assets/" + ns + "/models/block/compiled/" + path + ".json", model.write(drawn));
        return ns + ":block/compiled/" + path;
    }

    private static boolean drawable(List<Element> elements) {
        return elements.stream().allMatch(Element::drawable);
    }

    private void variant(JsonObject blockstate, Look look, int turn, @Nullable String part, String model, List<int[]> boxes, @Nullable Split.Cell cell) {
        String state = look.state(this.definition.facing ? FACINGS[turn] : null);
        String key = part == null ? state : state.isEmpty() ? "part=" + part : state + ",part=" + part;
        JsonObject drawn = new JsonObject();
        drawn.addProperty("model", model);
        if (turn != 0) {
            drawn.addProperty("y", turn * 90);
        }
        blockstate.add(key, drawn);
        JsonObject data = new JsonObject();
        data.add("shape", shape(boxes, 0, turn * 90));
        if (cell != null) {
            int x = cell.x();
            int z = cell.z();
            for (int i = 0; i < turn; i++) {
                int swap = x;
                x = -z;
                z = swap;
            }
            data.add("offset", Element.array(x, cell.y(), z));
        }
        this.out.data.getAsJsonObject("variants").add(key, data);
    }

    /** The hitbox of the whole piece, or of one of its parts, which has none where nothing of the furniture is. */
    private List<int[]> hitbox(Look look, List<Element> elements, Split.Cell cell, List<Split.Cell> cells, int low, int high) {
        FurnitureDefinition d = this.definition;
        boolean whole = cells.isEmpty();
        List<int[]> boxes;
        if ("full".equals(d.hitbox)) {
            boxes = whole || !elements.isEmpty() ? Hitbox.full() : List.of();
        } else if (d.hitbox == null) {
            List<Element> listed = listed(look.boxes());
            boxes = Hitbox.every(whole ? listed : Split.slice(listed, cell, cells), low, high);
        } else {
            boxes = Hitbox.limited(Hitbox.of(look.model().merged(elements, d.hitboxMerge), low, high), "box".equals(d.hitbox) ? 1 : d.hitboxLimit);
        }
        return whole && boxes.isEmpty() ? Hitbox.full() : boxes;
    }

    private static List<Element> listed(List<double[]> boxes) {
        return boxes.stream().map(b -> Element.box(Arrays.copyOf(b, 3), Arrays.copyOfRange(b, 3, 6))).toList();
    }

    /** Warns about furniture that touches none of its block's sides. */
    private void floating(List<Element> elements) {
        if (elements.isEmpty()) {
            return;
        }
        double[] low = {16, 16, 16};
        double[] high = {0, 0, 0};
        for (Element element : elements) {
            for (int a = 0; a < 3; a++) {
                low[a] = Math.min(low[a], element.extent()[0][a]);
                high[a] = Math.max(high[a], element.extent()[1][a]);
            }
        }
        if (Math.min(low[0], Math.min(low[1], low[2])) > 0.5 && Math.max(high[0], Math.max(high[1], high[2])) < 15.5) {
            this.problem("it floats: its lowest point is " + Element.number(low[1]) + " pixels above the floor and its highest "
                    + Element.number(16 - high[1]) + " below the ceiling. \"mounts\" makes it touch what it is placed on");
        }
    }

    // ------------------------------------------------------------------ joined pieces, and packs' own blockstates

    /** The blockstate of a joined piece whose pack only names the models of its ends. */
    private JsonObject joinedBlockstate() {
        FurnitureDefinition d = this.definition;
        JsonArray multipart = new JsonArray();
        List<String> mounts = d.mounts.isEmpty() ? java.util.Collections.singletonList(null) : List.copyOf(d.mounts.keySet());
        for (String mount : mounts) {
            Mount how = mount == null ? new Mount(false, 0, null) : d.mounts.get(mount);
            Model body = this.model(how.model() != null ? how.model() : d.model);
            double[] by = how.fit() ? shift(mount, how.gap(), body.elements) : new double[3];
            this.shifts.put(mount, by);
            for (int turn = 0; turn < (d.facing ? 4 : 1); turn++) {
                JsonObject when = new JsonObject();
                if (mounts.size() > 1) {
                    when.addProperty("face", mount);
                }
                if (d.facing) {
                    when.addProperty("facing", FACINGS[turn]);
                }
                multipart.add(this.joinedPart(body, "body", by, mount, when, turn));
                List<String> sides = d.joins.kind().sides;
                for (Map.Entry<String, String> end : d.joins.ends().entrySet()) {
                    Model model = this.model(end.getValue());
                    if (d.joins.kind() != Joins.Kind.FLAT) {
                        JsonObject open = when.deepCopy();
                        open.addProperty(end.getKey(), "false");
                        multipart.add(this.joinedPart(model, end.getKey(), by, mount, open, turn));
                        continue;
                    }
                    for (int side = 0; side < 4; side++) {
                        JsonObject open = when.deepCopy();
                        open.addProperty(sides.get(side), "false");
                        if (end.getKey().equals("corner")) {
                            open.addProperty(sides.get((side + 1) % 4), "false");
                        }
                        multipart.add(this.joinedPart(model, end.getKey(), by, mount, open, side));
                    }
                }
            }
        }
        JsonObject blockstate = new JsonObject();
        blockstate.add("multipart", multipart);
        return blockstate;
    }

    /** {@code role}: "body", or the end the model is drawn at. */
    private JsonObject joinedPart(Model model, String role, double[] by, @Nullable String mount, JsonObject when, int turn) {
        String id = model.id;
        if ((by[1] != 0 || by[2] != 0) && !model.elements.isEmpty()) {
            id = this.generated(this.definition.id + "/" + mount + "/" + role, model, model.elements.stream().map(e -> e.moved(by)).toList());
        }
        JsonObject apply = new JsonObject();
        apply.addProperty("model", id);
        if (turn != 0) {
            apply.addProperty("y", turn * 90);
        }
        JsonObject part = new JsonObject();
        if (when.size() > 0) {
            part.add("when", when);
        }
        part.add("apply", apply);
        return part;
    }

    /** Hitboxes for a blockstate file drawn as it is, from the models each state shows. */
    private List<Model> wholeStates(BlockstateFile blockstate) {
        FurnitureDefinition d = this.definition;
        Map<String, List<String>> properties = new LinkedHashMap<>();
        if (d.mounts.size() > 1) {
            properties.put("face", List.copyOf(d.mounts.keySet()));
        }
        if (d.facing) {
            properties.put("facing", List.of(FACINGS));
        }
        if (d.storage != null && d.storage.openModel() != null) {
            properties.put("open", List.of("false", "true"));
        }
        if (d.joins != null) {
            d.joins.kind().sides.forEach(side -> properties.put(side, List.of("false", "true")));
        }
        List<Map<String, String>> states = new ArrayList<>(List.of(new LinkedHashMap<>()));
        properties.forEach((name, values) -> {
            List<Map<String, String>> grown = new ArrayList<>();
            for (Map<String, String> state : states) {
                for (String value : values) {
                    Map<String, String> next = new LinkedHashMap<>(state);
                    next.put(name, value);
                    grown.add(next);
                }
            }
            states.clear();
            states.addAll(grown);
        });
        Map<String, Model> models = new LinkedHashMap<>();
        List<Model> shown = List.of();
        double filled = -1;
        for (Map<String, String> state : states) {
            List<BlockstateFile.Placed> placed = blockstate.models(state);
            if (placed.isEmpty()) {
                this.problem("its blockstate file draws nothing for " + state);
            }
            List<int[]> boxes = new ArrayList<>();
            for (BlockstateFile.Placed one : placed) {
                Model model = models.computeIfAbsent(one.model(), this::generatedOrModel);
                for (int[] box : Hitbox.of(model.merged(model.elements, d.hitboxMerge), 0, 16)) {
                    boxes.add(turned(box, one.x(), one.y()));
                }
            }
            if (d.hitbox == null) {
                double[] by = this.shifts.getOrDefault(d.mounts.size() == 1 ? d.mounts.keySet().iterator().next() : state.get("face"), new double[3]);
                int y = d.facing ? 90 * List.of(FACINGS).indexOf(state.get("facing")) : 0;
                boxes = Hitbox.every(listed(moved(d.hitboxes, by)), 0, 16).stream().map(b -> turned(b, 0, y)).toList();
            } else if (!d.hitbox.equals("full")) {
                boxes = Hitbox.limited(boxes, "box".equals(d.hitbox) ? 1 : d.hitboxLimit);
            }
            if (boxes.isEmpty() || "full".equals(d.hitbox)) {
                boxes = Hitbox.full();
            }
            if (shown.isEmpty()) {
                shown = placed.stream().map(one -> models.get(one.model())).distinct().toList();
            }
            filled = filled < 0 ? Hitbox.filled(boxes) : filled;
            List<String> pairs = new ArrayList<>();
            state.forEach((name, value) -> pairs.add(name + "=" + value));
            JsonObject data = new JsonObject();
            data.add("shape", shape(Hitbox.outer(boxes), 0, 0));
            this.out.data.getAsJsonObject("variants").add(String.join(",", pairs), data);
        }
        if (shown.isEmpty()) {
            throw new IllegalArgumentException("its blockstate file draws nothing");
        }
        this.storage(false, Map.of("", filled), List.of());
        this.shownId = shown.get(0).id;
        this.shownElements = shown.stream().flatMap(model -> model.elements.stream()).toList();
        return shown;
    }

    private Model generatedOrModel(String id) {
        String[] at = id.split(":", 2);
        JsonObject made = at.length == 2 ? this.out.files.get("assets/" + at[0] + "/models/" + at[1] + ".json") : null;
        return made != null ? Model.load(id, key -> made) : this.model(id);
    }

    // ------------------------------------------------------------------ storage, materials and the other files

    private void storage(boolean split, Map<String, Double> filled, List<String> always) {
        FurnitureDefinition.Storage storage = this.definition.storage;
        if (storage == null) {
            return;
        }
        JsonObject json = new JsonObject();
        double fill = filled.getOrDefault("", 0.0);
        if (split) {
            List<String> parts = new ArrayList<>();
            for (String part : storage.parts() != null ? storage.parts() : List.<String>of()) {
                if (filled.containsKey(part)) {
                    parts.add(part);
                } else {
                    this.problem("storage.parts names \"" + part + "\", but its parts are " + String.join(", ", filled.keySet()));
                }
            }
            if (parts.isEmpty()) {
                filled.entrySet().stream().filter(e -> e.getValue() >= 0.3).forEach(e -> parts.add(e.getKey()));
            }
            if (parts.isEmpty()) {
                parts.add(filled.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey());
            }
            String keeps = parts.stream().filter(always::contains).findFirst().orElse(Split.Cell.MAIN.partName());
            if (!always.contains(parts.get(0))) {
                parts.remove(keeps);
                parts.add(0, keeps);
            }
            JsonArray names = new JsonArray();
            for (String part : parts) {
                names.add(part);
                fill = Math.max(fill, filled.get(part));
            }
            json.add("parts", names);
        }
        json.addProperty("rows", storage.rows() > 0 ? storage.rows() : fill < 0.2 ? 1 : fill < 0.5 ? 2 : 3);
        if (!storage.opensFrom().isEmpty()) {
            JsonArray faces = new JsonArray();
            storage.opensFrom().forEach(faces::add);
            json.add("faces", faces);
        }
        this.out.data.add("storage", json);
    }

    /** Resolves the texture names the definition's materials use to texture ids. */
    private void materials() {
        this.definition.materials.forEach((name, material) -> {
            Material.of(material);
            Set<String> textures = new LinkedHashSet<>();
            if (name.contains(":")) {
                textures.add(name);
            }
            for (Model model : this.models.values()) {
                if (model.textures.containsKey(name)) {
                    textures.add(model.texture("#" + name));
                }
            }
            for (String texture : textures) {
                if (!texture.contains(":") || texture.startsWith("minecraft:")) {
                    this.problem("materials can't change " + texture + ", which Minecraft's own blocks use; copy it into the pack");
                } else {
                    this.out.materials.put(texture, material);
                }
            }
            if (textures.isEmpty()) {
                this.problem("materials names \"" + name + "\", but the model has no texture of that name");
            }
        });
    }

    private void otherFiles(List<Model> shown) {
        FurnitureDefinition d = this.definition;
        this.add("assets/" + d.namespace + "/models/item/" + d.id + ".json", () -> ItemModel.of(this.shownId, shown, this.shownElements));
        this.add("data/" + d.namespace + "/loot_tables/blocks/" + d.id + ".json", () -> {
            JsonObject table = new JsonObject();
            table.addProperty("type", "minecraft:block");
            if (d.drops) {
                JsonObject entry = new JsonObject();
                entry.addProperty("type", "minecraft:item");
                entry.addProperty("name", d.key());
                JsonObject condition = new JsonObject();
                condition.addProperty("condition", "minecraft:survives_explosion");
                JsonObject pool = new JsonObject();
                pool.addProperty("rolls", 1);
                pool.add("entries", list(entry));
                pool.add("conditions", list(condition));
                table.add("pools", list(pool));
            }
            return table;
        });
        if (d.cutFrom != null) {
            this.add("data/" + d.namespace + "/recipes/cutting/" + d.id + ".json", () -> {
                JsonObject ingredient = new JsonObject();
                boolean tag = d.cutFrom.startsWith("#");
                ingredient.addProperty(tag ? "tag" : "item", tag ? d.cutFrom.substring(1) : d.cutFrom);
                JsonObject recipe = new JsonObject();
                recipe.addProperty("type", "minecraft:stonecutting");
                recipe.add("ingredient", ingredient);
                recipe.addProperty("result", d.key());
                recipe.addProperty("count", d.cutCount);
                return recipe;
            });
        }
    }

    private void add(String path, java.util.function.Supplier<JsonObject> file) {
        if (this.files.apply(path) == null) {
            this.out.files.put(path, file.get());
        }
    }

    private static JsonArray list(JsonElement element) {
        JsonArray out = new JsonArray();
        out.add(element);
        return out;
    }

    // ------------------------------------------------------------------ boxes

    private static JsonArray shape(List<int[]> boxes, int x, int y) {
        JsonArray out = new JsonArray();
        for (int[] box : boxes) {
            JsonArray one = new JsonArray();
            for (int value : turned(box, x, y)) {
                one.add(new JsonPrimitive(value));
            }
            out.add(one);
        }
        return out;
    }

    /** A box turned as a blockstate file turns its model: about x, then about y, in quarter turns. */
    private static int[] turned(int[] box, int x, int y) {
        int[] b = box;
        for (int i = 0; i < Math.floorMod(x / 90, 4); i++) {
            b = new int[] {b[0], b[2], 16 - b[4], b[3], b[5], 16 - b[1]};
        }
        for (int i = 0; i < Math.floorMod(y / 90, 4); i++) {
            b = new int[] {16 - b[5], b[1], b[0], 16 - b[2], b[4], b[3]};
        }
        return b;
    }
}
