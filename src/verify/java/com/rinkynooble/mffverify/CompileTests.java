package com.rinkynooble.mffverify;

import static com.rinkynooble.mffverify.Verify.check;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.rinkynooble.modernfurniturefixed.compile.FurnitureCompiler;
import com.rinkynooble.modernfurniturefixed.compile.FurnitureDefinition;
import com.rinkynooble.modernfurniturefixed.compile.Material;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What the compiler makes of small packs, and what it says of their mistakes. Needs nothing of Minecraft. */
final class CompileTests {
    private final Map<String, JsonObject> files = new HashMap<>();

    static void all() {
        CompileTests tests = new CompileTests();
        tests.hitboxes();
        tests.models();
        tests.joined();
        tests.review();
        tests.mistakes();
    }

    // ------------------------------------------------------------------ tools

    private static JsonObject json(String text) {
        return JsonParser.parseString(text.replace('\'', '"')).getAsJsonObject();
    }

    /** A model of boxes, each {x0, y0, z0, x1, y1, z1}, with one texture under the name {@code texture}. */
    private void model(String id, String texture, double[]... boxes) {
        JsonArray elements = new JsonArray();
        for (double[] b : boxes) {
            StringBuilder faces = new StringBuilder();
            for (String side : List.of("north", "east", "south", "west", "up", "down")) {
                faces.append(faces.isEmpty() ? "" : ",").append("'").append(side).append("':{'texture':'#").append(texture).append("'}");
            }
            elements.add(json("{'from':[" + b[0] + "," + b[1] + "," + b[2] + "],'to':[" + b[3] + "," + b[4] + "," + b[5] + "],'faces':{" + faces + "}}"));
        }
        JsonObject model = json("{'textures':{'" + texture + "':'tp:block/" + texture + "'}}");
        model.add("elements", elements);
        this.put(id, model);
    }

    private void put(String id, JsonObject model) {
        this.files.put("assets/" + id.split(":")[0] + "/models/" + id.split(":")[1] + ".json", model);
    }

    private FurnitureCompiler.Compiled compile(String id, String definition) {
        return FurnitureCompiler.compile(new FurnitureDefinition("tp", id, json(definition)), this.files::get);
    }

    private static String shape(FurnitureCompiler.Compiled compiled, String state) {
        return compiled.data.getAsJsonObject("variants").getAsJsonObject(state).get("shape").toString();
    }

    private static JsonObject gui(FurnitureCompiler.Compiled compiled, String id) {
        return compiled.files.get("assets/tp/models/item/" + id + ".json").getAsJsonObject("display").getAsJsonObject("gui");
    }

    /** The sides of a model's first box that a block beside it can hide. */
    private static String hidden(JsonObject model) {
        StringBuilder out = new StringBuilder();
        model.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces").entrySet().forEach(face -> {
            if (face.getValue().getAsJsonObject().has("cullface")) {
                out.append(out.isEmpty() ? "" : " ").append(face.getKey());
            }
        });
        return out.toString();
    }

    /** Every generated model within what Minecraft draws, and every file under a name it takes. */
    private static boolean loads(FurnitureCompiler.Compiled compiled) {
        for (Map.Entry<String, JsonObject> file : compiled.files.entrySet()) {
            if (!file.getKey().matches("[a-z0-9_./-]+")) {
                return false;
            }
            JsonElement elements = file.getValue().get("elements");
            for (JsonElement element : elements != null ? elements.getAsJsonArray() : new JsonArray()) {
                for (String corner : List.of("from", "to")) {
                    for (JsonElement at : element.getAsJsonObject().getAsJsonArray(corner)) {
                        if (at.getAsDouble() < -16 || at.getAsDouble() > 32) {
                            return false;
                        }
                    }
                }
            }
        }
        return true;
    }

    /** Why a definition is refused, or "taken". */
    private String refused(String definition) {
        try {
            this.compile("piece", definition);
            return "taken";
        } catch (RuntimeException e) {
            return String.valueOf(e.getMessage());
        }
    }

    private static void says(String what, String text, String part) {
        check(what + " (" + text + ")", text.contains(part));
    }

    // ------------------------------------------------------------------ the tests

    private void hitboxes() {
        this.model("tp:block/cupboard", "wood", new double[] {0, 0, 0, 16, 16, 16});
        this.model("tp:block/cupboard_open", "hinge", new double[] {0, 0, 1, 16, 16, 16}, new double[] {0, 0, -14, 1, 16, 1});
        FurnitureCompiler.Compiled cupboard = this.compile("cupboard", "{'storage':{'open_model':'tp:block/cupboard_open'},'materials':{'wood':'wood','hinge':'iron'}}");
        check("a closed cupboard has nothing before it", shape(cupboard, "facing=north,open=false,part=front"), "[]");
        check("its open door is there", shape(cupboard, "facing=north,open=true,part=front"), "[[0,0,2,1,16,16]]");
        check("the space of the door doesn't open it", cupboard.data.getAsJsonObject("storage").get("parts"), "[\"main\"]");
        check("materials of the open model count", cupboard.materials.keySet().equals(Set.of("tp:block/wood", "tp:block/hinge")));
        check("a cupboard's problems", cupboard.problems, List.of());
        check("a whole block has nothing before it either", shape(this.compile("cupboard", "{'hitbox':'full','storage':{'open_model':'tp:block/cupboard_open'}}"),
                "facing=north,open=false,part=front"), "[]");
        this.put("tp:block/nothing", json("{'textures':{}}"));
        check("a piece without boxes can be aimed at", shape(this.compile("nothing", "{'facing':false}"), ""), "[[0,0,0,16,16,16]]");
    }

    private void models() {
        this.model("tp:block/locker", "tin", new double[] {0, 0, 0, 16, 32, 16});
        FurnitureCompiler.Compiled locker = this.compile("locker", "{'split':false}");
        check("a side higher than its block is never hidden", hidden(locker.files.get("assets/tp/models/block/compiled/locker.json")), "down");
        FurnitureCompiler.Compiled parts = this.compile("locker", "{}");
        check("a part's sides are", hidden(parts.files.get("assets/tp/models/block/compiled/locker/main.json")), "north east south west down");

        this.model("tp:block/pillar", "tin", new double[] {4, -16, 4, 12, 32, 12});
        FurnitureCompiler.Compiled pillar = this.compile("pillar", "{'mounts':['floor']}");
        check("three blocks high on the floor: its problems", pillar.problems, List.of());
        check("every model of it can be drawn", loads(pillar));
        check("its parts", pillar.data.get("parts"), "[\"main\",\"top\",\"top2\"]");
        says("in one block it can't be", String.valueOf(this.compile("pillar", "{'mounts':['floor'],'split':false}").problems), "reaches further than Minecraft draws");

        this.model("tp:block/chandelier", "tin", new double[] {4, 0, 4, 12, 6, 12});
        this.model("tp:block/chandelier_up", "tin", new double[] {4, 10, 4, 12, 16, 12});
        check("the icon of a piece moved to the ceiling is centred", gui(this.compile("chandelier", "{'mounts':['ceiling']}"), "chandelier"),
                gui(this.compile("chandelier_up", "{}"), "chandelier_up"));

        this.put("tp:block/half", json("{'parent':'minecraft:block/slab','textures':{'side':'tp:block/tin'}}"));
        says("boxes of Minecraft's", String.valueOf(this.compile("half", "{}").problems), "block/slab, which the mod doesn't read");
        this.put("tp:block/crate", json("{'parent':'minecraft:block/cube_all','textures':{'all':'tp:block/tin'}}"));
        check("a whole block of Minecraft's is fine", this.compile("crate", "{}").problems, List.of());
        says("a model without a namespace", String.valueOf(this.compile("piece", "{'model':'block/stool'}").problems), "a pack's is \"tp:block/stool\"");
        check("no drops is an empty loot table", this.compile("crate", "{'drops':false}").files.get("data/tp/loot_tables/blocks/crate.json"), "{\"type\":\"minecraft:block\"}");
    }

    /** What the review of 1.1.0's code found. */
    private void review() {
        this.model("tp:block/poster", "paper", new double[] {0, 0, 8, 16, 16, 8});
        check("a flat poster on a wall is a pixel thick", shape(this.compile("poster", "{'mounts':['wall']}"), "facing=north"), "[[0,0,15,16,16,16]]");
        this.model("tp:block/sheet", "paper", new double[] {0, 8, 0, 16, 8, 16});
        check("and a sheet under a ceiling", shape(this.compile("sheet", "{'mounts':['ceiling']}"), "facing=north"), "[[0,15,0,16,16,16]]");

        this.model("tp:block/urn", "clay", new double[] {6, 0, 6, 10, 16, 10}, new double[] {0, 16, 0, 16, 32, 16});
        FurnitureCompiler.Compiled urn = this.compile("urn", "{'mounts':['floor','ceiling'],'storage':{}}");
        check("the part that keeps the items is there on every surface", urn.data.getAsJsonObject("storage").getAsJsonArray("parts").get(0).getAsString(), "main");
        FurnitureCompiler.Compiled misspelt = this.compile("urn", "{'storage':{'parts':['mian']}}");
        check("a misspelt part leaves one storage", misspelt.data.getAsJsonObject("storage").get("parts"), "[\"top\"]");
        says("and says so", String.valueOf(misspelt.problems), "mian");

        // Turned about y, with its middle behind the block, where the piece doesn't reach far enough for a part.
        JsonObject chair = json("{'textures':{'t':'tp:block/tin'},'elements':[]}");
        String faces = "'faces':{'up':{'texture':'#t'},'north':{'texture':'#t'}}";
        chair.getAsJsonArray("elements").add(json("{'from':[0,0,0],'to':[16,24,16]," + faces + "}"));
        chair.getAsJsonArray("elements").add(json("{'from':[5,23,15.6],'to':[11,24,18.7],'rotation':{'angle':22.5,'axis':'x','origin':[8,23,17]}," + faces + "}"));
        this.put("tp:block/chair", chair);
        FurnitureCompiler.Compiled seat = this.compile("chair", "{}");
        int turned = 0;
        for (Map.Entry<String, JsonObject> file : seat.files.entrySet()) {
            turned += file.getKey().contains("/compiled/chair/") && file.getValue().toString().contains("rotation") ? 1 : 0;
        }
        check("a turned box past the last part is still drawn, once", turned, 1);

        this.files.put("assets/tp/blockstates/vane.json", json("{'multipart':[{'apply':{'model':'tp:block/sheet'}},"
                + "{'when':{'facing':'!north'},'apply':{'model':'tp:block/crateful'}}]}"));
        this.model("tp:block/crateful", "tin", new double[] {0, 0, 0, 16, 4, 16});
        FurnitureCompiler.Compiled vane = this.compile("vane", "{}");
        check("\"not north\" in a blockstate file", shape(vane, "facing=north").contains("[0,0,0,16,4,16]") + " " + shape(vane, "facing=east").contains("[0,0,0,16,4,16]"), "false true");

        double[][] thorns = new double[1500][];
        java.util.Random random = new java.util.Random(7);
        for (int i = 0; i < thorns.length; i++) {
            double x = random.nextInt(40) - 16;
            double y = random.nextInt(40) - 16;
            double z = random.nextInt(40) - 16;
            thorns[i] = new double[] {x, y, z, x + 1 + random.nextInt(7), y + 1 + random.nextInt(7), z + 1 + random.nextInt(7)};
        }
        this.model("tp:block/thorns", "tin", thorns);
        long start = System.nanoTime();
        FurnitureCompiler.Compiled bush = this.compile("thorns", "{'hitbox_limit':20,'facing':false}");
        long took = (System.nanoTime() - start) / 1_000_000;
        check("1,500 boxes joined into 20 at most", JsonParser.parseString(shape(bush, "part=whole")).getAsJsonArray().size() <= 20);
        check("in a moment (" + took + " ms)", took < 5000);
    }

    private void joined() {
        this.model("tp:bare", "tin", new double[] {0, 4, 6, 16, 6, 10});
        this.model("tp:l/cap", "tin", new double[] {15, 4, 6, 16, 6, 10});
        this.model("tp:r/cap", "tin", new double[] {0, 4, 6, 1, 6, 10});
        FurnitureCompiler.Compiled rail = this.compile("rail", "{'model':'tp:bare','mounts':['ceiling'],'hitbox':[[0,4,6,16,6,10]],"
                + "'joins':{'kind':'row','ends':{'left':'tp:l/cap','right':'tp:r/cap'}}}");
        check("a rail's problems", rail.problems, List.of());
        check("its files have names Minecraft takes", loads(rail));
        check("each end has a model of its own", rail.files.get("assets/tp/models/block/compiled/rail/ceiling/left.json").equals(
                rail.files.get("assets/tp/models/block/compiled/rail/ceiling/right.json")), false);
        check("its own hitbox goes to the ceiling with it", shape(rail, "facing=north,left=false,right=false"), "[[0,14,6,16,16,10]]");
        check("and turns with it", shape(rail, "facing=east,left=false,right=false"), "[[6,14,0,10,16,16]]");
    }

    private void mistakes() {
        this.model("tp:block/piece", "tin", new double[] {0, 0, 0, 16, 8, 16});
        says("a capital in joins.with", this.refused("{'joins':{'kind':'row','with':['#tp:Counters']}}"), "joins.with");
        check("a good one", this.refused("{'joins':{'kind':'row','with':['#tp:counters','oak_planks']}}"), "taken");
        says("a joined piece without its kind", this.refused("{'joins':{'with':'tp:x'}}"), "\"joins.kind\" is missing");
        says("a recipe from nothing", this.refused("{'recipe':{'count':2}}"), "\"recipe.cut_from\" is missing");
        says("a bad storage sound", this.refused("{'storage':{'open_sound':'tp:Open'}}"), "storage.open_sound");
        says("a bad step sound", this.refused("{'sound':{'step':'tp:a step'}}"), "sound.step");
        says("a bad model", this.refused("{'model':'tp:Block/x'}"), "model");
        says("an empty hitbox", this.refused("{'hitbox':[]}"), "nobody could aim at it");
        says("a material that isn't one", this.refused("{'materials':{'tin':'mettal'}}"), "no material is called");
        says("half of two materials", this.refused("{'materials':{'tin':{'bright':'glow'}}}"), "\"dark\" and \"bright\"");
        says("a material's misspelt field", this.refused("{'materials':{'tin':{'like':'iron','smothness':3}}}"), "smothness");
        check("notes are skipped everywhere", this.refused("{'_a':1,'name':{'_a':'x','en_us':'X'},'mounts':{'_a':'x','floor':{}},'materials':{'_a':'x','tin':'iron'},"
                + "'joins':{'kind':'row','_a':1,'ends':{'_a':'x'}}}"), "taken");
        says("a wall it can't turn to", String.valueOf(this.compile("piece", "{'facing':false,'mounts':['wall']}").problems), "south side");
        check("two materials on one texture", Material.of(json("{'dark':'metal','bright':'glow','at':0.4}")).mixed());
    }
}
