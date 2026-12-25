package com.rinkynooble.mffverify;

import static com.rinkynooble.mffverify.Verify.check;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.rinkynooble.modernfurniturefixed.block.FurnitureBlock;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.fml.ModLoader;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.resource.ResourcePackLoader;

/** Several packs at once, with mistakes in them (tools/servertest.py writes them), and what a client gets of them. */
final class PackTests {
    private static final BlockPos AT = new BlockPos(0, 100, 0);
    private final ServerLevel level;

    PackTests(ServerLevel level) {
        this.level = level;
    }

    void all() {
        this.found();
        this.ownPieces();
        this.tabs();
        this.client();
        this.login();
    }

    private static boolean exists(String id) {
        return ForgeRegistries.BLOCKS.containsKey(new ResourceLocation(id));
    }

    private static Block block(String id) {
        return ForgeRegistries.BLOCKS.getValue(new ResourceLocation(id));
    }

    private double height(String id) {
        return block(id).defaultBlockState().getShape(this.level, AT).bounds().maxY * 16;
    }

    private static boolean tagged(String id, String tag) {
        return block(id).defaultBlockState().is(TagKey.create(Registries.BLOCK, new ResourceLocation(tag)));
    }

    private void found() {
        check("a pack after a zip that isn't one", exists("order:thing"));
        check("a zip made on a Mac, .ZIP in capitals", exists("mac:block"));
        check("a namespace after one with a bad tab", exists("later:thing"));
        check("a piece in a folder", exists("order:kitchen/shelf"));
        check("storage in a namespace called like a piece of the mod's", exists("boxes:crate"));
        check("Minecraft's stone isn't replaced", block("minecraft:stone") instanceof FurnitureBlock, false);
        check("nor its clock", exists("minecraft:clock"), false);
        check("a namespace with a capital is left out", ForgeRegistries.BLOCKS.getKeys().stream().noneMatch(id -> id.getPath().equals("capital")));
        check("of two packs with one model, the last one's hitbox", this.height("order:thing"), 12.0);
        BlockState ghost = block("order:ghost").defaultBlockState();
        check("mobs walk through a passable piece", ghost.isPathfindable(this.level, AT, PathComputationType.LAND));
        check("but not through a solid one with the same boxes", block("order:thing").defaultBlockState().isPathfindable(this.level, AT, PathComputationType.LAND), false);
    }

    private void ownPieces() {
        String bench = "mdm:foyer_bench";
        ResourceManager data = this.level.getServer().getResourceManager();
        check("a bench without a recipe", this.level.getRecipeManager().byKey(new ResourceLocation("mdm:cutting/foyer_bench")).isPresent(), false);
        check("the others keep theirs", this.level.getRecipeManager().byKey(new ResourceLocation("mdm:cutting/foyer_bench_dark")).isPresent());
        check("it drops nothing", Block.getDrops(block(bench).defaultBlockState(), this.level, AT, null).size(), 0);
        check("it is mined with an axe alone", tagged(bench, "minecraft:mineable/axe") + " " + tagged(bench, "minecraft:mineable/pickaxe"), "true false");
        check("it is furniture without storage", tagged(bench, "mdm:furniture") + " " + tagged(bench, "mdm:storage"), "true false");
        check("the tag holds the rest", tagged("mdm:foyer_bench_dark", "minecraft:mineable/pickaxe") && tagged("mdm:foyer_bench_dark", "mdm:storage"));
        check("a mistake in one of the mod's pieces leaves it as it was", exists("mdm:foyer_bench_dark") ? block("mdm:foyer_bench_dark").defaultBlockState().getLightEmission() : -1, 0);
        check("its files too", data.getResourceStack(new ResourceLocation("mdm:loot_tables/blocks/foyer_bench_dark.json")).size(), 1);
    }

    private static String items(String id) {
        CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(new ResourceLocation(id));
        if (tab == null) {
            return "no tab";
        }
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(FeatureFlags.DEFAULT_FLAGS, false, net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.of())));
        return tab.getDisplayItems().stream().map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()).sorted().collect(Collectors.joining(" "));
    }

    private void tabs() {
        check("a pack that changes a piece of another leaves its tab", items("example:furniture"), "example:counter example:cupboard example:lamp example:stool");
        check("two packs, one tab", items("order:furniture"), "order:ghost order:kitchen/shelf order:thing");
        check("a tab without items is left out, the next one isn't", items("broken:empty") + ", " + items("broken:right"), "no tab, broken:good");
    }

    private static Resource resource(ResourceManager files, String id) {
        return files.getResource(new ResourceLocation(id)).orElseThrow(() -> new IllegalStateException("no " + id));
    }

    private static JsonObject json(Resource resource) {
        try (Reader reader = resource.openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** Names as a client reads them: every pack's file, the later ones over the earlier. */
    private static Map<String, String> names(ResourceManager files, String namespace) {
        Map<String, String> names = new HashMap<>();
        files.getResourceStack(new ResourceLocation(namespace, "lang/en_us.json")).forEach(resource -> json(resource).entrySet().forEach(e -> names.put(e.getKey(), e.getValue().getAsString())));
        return names;
    }

    /** The files of a client whose saved resource packs are only the mods' own, as in a game that ran before. */
    private void client() {
        List<RepositorySource> sources = new ArrayList<>();
        ModLoader.get().postEvent(new AddPackFindersEvent(PackType.CLIENT_RESOURCES, sources::add));
        sources.add((Consumer<Pack> packs) -> packs.accept(Pack.create("mod_resources", Component.literal("mods"), true, id -> ResourcePackLoader.getPackFor("mdm").orElseThrow(),
                new Pack.Info(Component.literal("mods"), 15, FeatureFlagSet.of()), PackType.CLIENT_RESOURCES, Pack.Position.BOTTOM, false, PackSource.DEFAULT)));
        PackRepository repository = new PackRepository(sources.toArray(RepositorySource[]::new));
        repository.reload();
        for (List<String> saved : List.of(List.<String>of(), List.of("mod_resources"))) {
            repository.setSelected(saved);
            check("the order of packs, saved " + saved, repository.getSelectedIds().stream().filter(id -> !id.equals("modern_furniture_materials")).toList(),
                    "[mod_resources, modern_furniture_packs]");
        }
        try (MultiPackResourceManager files = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, repository.openAllSelected())) {
            check("one of the mod's pieces with other states is drawn with them", json(resource(files, "mdm:blockstates/foyer_bench.json")).toString().contains("face=wall"));
            check("the icon of one with another model fits its slot", json(resource(files, "mdm:models/item/pouf.json")).getAsJsonObject("display").getAsJsonObject("gui")
                    .getAsJsonArray("scale").get(0).getAsDouble() < 0.3);
            check("a hand-made icon stays", json(resource(files, "mdm:models/item/toilet_paper_roll.json")).toString().contains("compiled"), false);
            check("the others aren't touched", json(resource(files, "mdm:blockstates/foyer_bench_white.json")).toString().contains("face="), false);
            double asked = json(resource(files, "order:models/block/thing.json")).getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonArray("to").get(1).getAsDouble();
            Resource listed = files.listResources("models", id -> id.toString().equals("order:models/block/thing.json")).values().iterator().next();
            double found = json(listed).getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonArray("to").get(1).getAsDouble();
            check("of two packs with one model, the last one's is drawn", asked + " " + found, "12.0 12.0");
            Map<String, String> names = names(files, "order");
            check("a name from the file's name", names.get("block.order.thing"), "Thing");
            check("one from a pack's language file", names.get("block.order.ghost"), "Phantom");
            check("both packs' language files are read", names.get("order.first") + " " + names.get("order.second") + " " + names.get("order.both"), "1 2 second");
            check("the title of a piece in a folder", names.get("container.order.kitchen.shelf"), "Pantry");
            check("the example's stool", names(files, "example").get("block.example.stool"), "Stool");
            check("a changed piece of the mod's keeps its name", names(files, "mdm").get("block.mdm.boxes").equals(json(ResourcePackLoader.getPackFor("mdm").map(pack ->
                    new Resource(pack, pack.getResource(PackType.CLIENT_RESOURCES, new ResourceLocation("mdm:lang/en_us.json")))).orElseThrow()).get("block.mdm.boxes").getAsString()));
            check("a bad material is left out, the next one isn't", files.getResource(new ResourceLocation("broken:textures/block/bad_s.png")).isPresent() + " "
                    + files.getResource(new ResourceLocation("broken:textures/block/right_s.png")).isPresent(), "false true");
            check("Minecraft's textures get none", files.getResource(new ResourceLocation("minecraft:textures/block/stone_s.png")).isPresent(), false);
            check("the maps aren't listed as textures", files.listResources("textures", id -> id.getPath().endsWith("_s.png") && !id.getNamespace().equals("minecraft")).size(), 0);
        }
    }

    /** Whether somebody with this version of the furniture packs may join, by Forge's own check at login. */
    @SuppressWarnings("unchecked")
    private static boolean accepted(String version) throws ReflectiveOperationException {
        ResourceLocation channel = new ResourceLocation("mdm:furniture_packs");
        var versions = NetworkRegistry.class.getDeclaredMethod("buildChannelVersions");
        var validate = NetworkRegistry.class.getDeclaredMethod("validateServerChannels", Map.class);
        versions.setAccessible(true);
        validate.setAccessible(true);
        Map<ResourceLocation, String> theirs = new HashMap<>((Map<ResourceLocation, String>) versions.invoke(null));
        if (version == null) {
            theirs.remove(channel);
        } else if (!version.equals("same")) {
            theirs.put(channel, version);
        }
        return ((Map<ResourceLocation, String>) validate.invoke(null, theirs)).isEmpty();
    }

    private void login() {
        try {
            check("joining with the same packs, others, none, and an old version", accepted("same") + " " + accepted("0123456789ab") + " " + accepted("none") + " " + accepted(null),
                    "true false false false");
        } catch (ReflectiveOperationException e) {
            check("the login check threw " + e, false);
        }
    }
}
