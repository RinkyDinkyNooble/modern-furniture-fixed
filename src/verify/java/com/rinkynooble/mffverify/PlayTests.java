package com.rinkynooble.mffverify;

import static com.rinkynooble.mffverify.Verify.check;
import static com.rinkynooble.mffverify.Verify.step;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.rinkynooble.modernfurniturefixed.SplitPart;
import com.rinkynooble.modernfurniturefixed.block.FurnitureBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.fml.ModLoader;
import net.minecraftforge.registries.ForgeRegistries;

/** The furniture as a player, a blast, water, a structure and a restart meet it. */
final class PlayTests {
    private static final BlockPos ROOM = new BlockPos(0, 100, 0);
    private static final BlockPos KEPT = new BlockPos(-40, 100, -40);
    private final ServerLevel level;
    private final FakePlayer player;

    PlayTests(ServerLevel level) {
        this.level = level;
        this.player = FakePlayerFactory.getMinecraft(level);
        level.setChunkForced(-3, -3, true);
        for (int x = -2; x < 3; x++) {
            for (int z = -2; z < 3; z++) {
                level.setChunkForced(x, z, true);
            }
        }
    }

    // ------------------------------------------------------------------ tools

    private static Block block(String id) {
        return ForgeRegistries.BLOCKS.getValue(new ResourceLocation(id));
    }

    private BlockState at(BlockPos pos) {
        return this.level.getBlockState(pos);
    }

    /** An empty room, 13 wide, with a stone floor, and a stone ceiling {@code height} blocks above it (0: none). */
    private void room(int height) {
        for (BlockPos pos : BlockPos.betweenClosed(ROOM.offset(-8, -2, -8), ROOM.offset(8, 12, 8))) {
            this.level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        for (BlockPos pos : BlockPos.betweenClosed(ROOM.offset(-6, -1, -6), ROOM.offset(6, -1, 6))) {
            this.level.setBlockAndUpdate(pos, Blocks.OBSIDIAN.defaultBlockState());
            if (height > 0) {
                this.level.setBlockAndUpdate(pos.above(height + 1), Blocks.OBSIDIAN.defaultBlockState());
            }
        }
        this.level.getEntitiesOfClass(ItemEntity.class, new AABB(ROOM).inflate(30)).forEach(ItemEntity::discard);
        this.player.setPos(ROOM.getX() + 0.5, ROOM.getY() + 8, ROOM.getZ() + 0.5);
        this.player.setGameMode(GameType.SURVIVAL);
    }

    /** Uses the item on a side of a block while looking {@code looking}; true if it was placed. */
    private boolean place(String id, BlockPos on, Direction side, Direction looking) {
        this.player.setYRot(looking.toYRot());
        this.player.setXRot(0);
        this.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(block(id)));
        Vec3 hit = Vec3.atCenterOf(on).add(Vec3.atLowerCornerOf(side.getNormal()).scale(0.5));
        InteractionResult result = this.player.getMainHandItem().useOn(new UseOnContext(this.player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, side, on, false)));
        return result.consumesAction();
    }

    private boolean onFloor(String id, BlockPos pos, Direction looking) {
        return this.place(id, pos.below(), Direction.UP, looking);
    }

    private List<BlockPos> all(String id) {
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(ROOM.offset(-8, -2, -8), ROOM.offset(8, 12, 8))) {
            if (this.at(pos).is(block(id))) {
                out.add(pos.immutable());
            }
        }
        return out;
    }

    private String dropped() {
        return this.level.getEntitiesOfClass(ItemEntity.class, new AABB(ROOM).inflate(30)).stream()
                .map(e -> ForgeRegistries.ITEMS.getKey(e.getItem().getItem()) + " x" + e.getItem().getCount()).sorted().collect(Collectors.joining(", "));
    }

    private static String value(BlockState state, String property) {
        for (Property<?> p : state.getProperties()) {
            if (p.getName().equals(property)) {
                return String.valueOf(state.getValue(p)).toLowerCase(java.util.Locale.ROOT);
            }
        }
        return "none";
    }

    private static String sides(BlockState state) {
        return List.of("north", "east", "south", "west", "up", "down", "left", "right").stream().filter(p -> value(state, p).equals("true")).collect(Collectors.joining(" "));
    }

    private static int parts(String id) {
        return ((FurnitureBlock) block(id)).furniture().part.getPossibleValues().size() - 1;
    }

    // ------------------------------------------------------------------ the tests

    void all() {
        step("registries", 5, this::registries);
        step("surfaces", 0, this::surfaces);
        step("larger than a block", 0, this::split);
        step("blasts", 0, this::blasts);
        step("structures", 0, this::structures);
        step("storage", 0, this::storage);
        step("storage opened from afar", 0, this::openFromAfar);
        step("storage still open", 20, this::stillOpen);
        step("joins", 0, this::joins);
        step("compiler", 0, CompileTests::all);
        step("packs", 0, this::packs);
        step("several packs", 0, () -> new PackTests(this.level).all());
        step("client files", 0, this::clientFiles);
        step("mobs", 0, this::mobs);
        step("water", 0, this::water);
        step("water after a while", 80, this::afterWater);
        step("kept", 0, this::keep);
    }

    private void registries() {
        long blocks = ForgeRegistries.BLOCKS.getKeys().stream().filter(id -> id.getNamespace().equals("mdm")).count();
        check("mdm blocks", blocks, 253);
        check("mdm items", ForgeRegistries.ITEMS.getKeys().stream().filter(id -> id.getNamespace().equals("mdm")).count(), 254);
        // The pack with mistakes takes the foyer bench's storage, recipe, drops and one of its tools.
        check("mdm storage types", ForgeRegistries.BLOCK_ENTITY_TYPES.getKeys().stream().filter(id -> id.getNamespace().equals("mdm")).count(), 107);
        for (String namespace : List.of("mdm", "abza_umbra", "example")) {
            long furniture = ForgeRegistries.BLOCKS.getKeys().stream().filter(id -> id.getNamespace().equals(namespace)).count();
            long recipes = this.level.getRecipeManager().getRecipes().stream().filter(r -> r.getId().getNamespace().equals(namespace)
                    && r.getId().getPath().startsWith("cutting/")).count();
            check(namespace + " has a cutting recipe a piece", recipes, namespace.equals("example") ? furniture : furniture - 1);
        }
        List<String> silent = new ArrayList<>();
        List<String> slow = new ArrayList<>();
        for (Block block : ForgeRegistries.BLOCKS) {
            if (block instanceof FurnitureBlock) {
                BlockState state = block.defaultBlockState();
                String id = ForgeRegistries.BLOCKS.getKey(block).toString();
                List<ItemStack> drops = Block.getDrops(state, this.level, ROOM, null);
                if (drops.size() != 1 || !drops.get(0).is(block.asItem())) {
                    silent.add(id);
                }
                if (!state.is(TagKey.create(Registries.BLOCK, new ResourceLocation("minecraft:mineable/pickaxe")))
                        || !state.is(TagKey.create(Registries.BLOCK, new ResourceLocation("mdm:furniture")))) {
                    slow.add(id);
                }
            }
        }
        check("pieces that don't drop themselves", silent, List.of("mdm:foyer_bench"));
        check("pieces without their tags", slow, List.of("mdm:foyer_bench"));
        check("the storage tag", block("mdm:boxes").defaultBlockState().is(TagKey.create(Registries.BLOCK, new ResourceLocation("mdm:storage"))));
    }

    private void surfaces() {
        this.room(3);
        BlockPos under = ROOM.above(3);
        check("a ceiling lamp on the floor of a room", this.onFloor("mdm:ring_lamp", ROOM, Direction.NORTH), false);
        check("a ceiling lamp under the ceiling", this.place("mdm:ring_lamp", under, Direction.DOWN, Direction.NORTH));
        check("it is there", this.at(under.below()).is(block("mdm:ring_lamp")));
        this.level.setBlockAndUpdate(ROOM.above(5), Blocks.STONE.defaultBlockState());
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos pillar = ROOM.above(5);
            for (String id : List.of("mdm:wall_lamp", "mdm:blue_curtain", "abza_umbra:orb", "abza_umbra:perch")) {
                Direction askew = side.getClockWise();
                check(id + " on the " + side + " side of a block", this.place(id, pillar, side, askew));
                check("it faces away from the wall", value(this.at(pillar.relative(side)), "facing"), side.getName());
                this.all(id).forEach(pos -> this.level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
            }
        }
        this.room(3);
        check("an orb on the floor", this.onFloor("abza_umbra:orb", ROOM, Direction.EAST));
        check("knows it", value(this.at(ROOM), "face") + " " + value(this.at(ROOM), "facing"), "floor west");
        check("an orb under the ceiling", this.place("abza_umbra:orb", under, Direction.DOWN, Direction.EAST));
        check("knows it too", value(this.at(under.below()), "face"), "ceiling");
        check("a perch under the ceiling, with no floor or wall by it", this.place("abza_umbra:perch", under.east(3), Direction.DOWN, Direction.EAST), false);
        for (String id : List.of("abza_umbra:orb", "abza_umbra:perch", "abza_umbra:console", "abza_umbra:halo", "example:lamp")) {
            for (BlockState state : block(id).getStateDefinition().getPossibleStates()) {
                AABB box = state.getShape(this.level, ROOM).bounds();
                String face = value(state, "face");
                boolean touches = switch (face) {
                    case "floor" -> box.minY == 0;
                    case "ceiling" -> box.maxY == 1;
                    default -> switch (value(state, "facing")) {
                        case "north" -> box.maxZ == 1;
                        case "south" -> box.minZ == 0;
                        case "west" -> box.maxX == 1;
                        default -> box.minX == 0;
                    };
                };
                if (!touches) {
                    check(state + " touches what it is on", false);
                }
            }
        }
        check("every state of the mounted pieces was looked at", true);
    }

    private void split() {
        for (String id : List.of("mdm:bedroom_set_1grey_double_bed", "mdm:black_office_desk", "mdm:potted_tree", "abza_umbra:cradle", "example:cupboard")) {
            for (Direction looking : Direction.Plane.HORIZONTAL) {
                this.room(0);
                check(id + " placed looking " + looking, this.onFloor(id, ROOM, looking));
                List<BlockPos> all = this.all(id);
                check("all its parts", all.size(), parts(id));
                this.player.gameMode.destroyBlock(all.get(all.size() - 1));
                check("one broken, none left", this.all(id).size(), 0);
                check("one item", this.dropped(), id + " x1");
            }
        }
        this.room(0);
        this.onFloor("mdm:bedroom_set_1grey_double_bed", ROOM, Direction.NORTH);
        this.player.setGameMode(GameType.CREATIVE);
        this.player.gameMode.destroyBlock(this.all("mdm:bedroom_set_1grey_double_bed").get(0));
        check("broken in creative", this.all("mdm:bedroom_set_1grey_double_bed").size() + " left, drops " + this.dropped(), "0 left, drops ");

        for (String id : List.of("mdm:tall_mirror", "mdm:red_curtain")) {
            this.room(3);
            for (int y = 0; y < 3; y++) {
                this.level.setBlockAndUpdate(ROOM.above(y), Blocks.STONE.defaultBlockState());
            }
            for (int y = 0; y < 3; y++) {
                check(id + " on a wall, block " + y + " of 3", this.place(id, ROOM.above(y), Direction.SOUTH, Direction.NORTH));
                check("all its parts", this.all(id).size(), parts(id));
                this.all(id).forEach(pos -> this.level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
            }
        }
        this.room(0);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (side != Direction.SOUTH) {
                this.level.setBlockAndUpdate(ROOM.relative(side), Blocks.STONE.defaultBlockState());
            }
        }
        check("a bed that only fits towards the player", this.onFloor("mdm:set_1_bed", ROOM, Direction.NORTH));
        check("all its parts", this.all("mdm:set_1_bed").size(), parts("mdm:set_1_bed"));
        this.level.setBlockAndUpdate(ROOM.east(4).north(), Blocks.STONE.defaultBlockState());
        for (BlockPos pos : BlockPos.betweenClosed(ROOM.offset(3, 0, -1), ROOM.offset(5, 1, 1))) {
            if (!pos.equals(ROOM.east(4))) {
                this.level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            }
        }
        check("a bed with no room", this.onFloor("mdm:set_1_bed", ROOM.east(4), Direction.NORTH), false);
        this.room(0);
        net.minecraft.world.entity.Entity stand = net.minecraft.world.entity.EntityType.ARMOR_STAND.spawn(this.level, ROOM.north(), net.minecraft.world.entity.MobSpawnType.COMMAND);
        this.onFloor("mdm:bedroom_set_1grey_double_bed", ROOM, Direction.SOUTH);
        check("a bed isn't placed into someone", this.all("mdm:bedroom_set_1grey_double_bed").stream().noneMatch(pos -> new AABB(pos).intersects(stand.getBoundingBox())));
        stand.discard();
    }

    private void blasts() {
        for (String id : List.of("mdm:bedroom_set_1grey_double_bed", "mdm:black_office_desk", "abza_umbra:cradle")) {
            for (int from = 0; from < parts(id); from++) {
                this.room(0);
                this.onFloor(id, ROOM, Direction.NORTH);
                List<BlockPos> all = this.all(id);
                BlockPos hit = all.get(from);
                BlockState state = this.at(hit);
                state.onBlockExploded(this.level, hit, new net.minecraft.world.level.Explosion(this.level, null, hit.getX(), hit.getY(), hit.getZ(), 1, List.of()));
                check(id + " with part " + value(state, "part") + " blown up", this.all(id).size(), 0);
            }
        }
        this.room(0);
        this.onFloor("mdm:bedroom_set_1grey_double_bed", ROOM, Direction.NORTH);
        this.level.explode(null, ROOM.getX() + 0.5, ROOM.getY() + 1.5, ROOM.getZ() + 0.5, 9, Level.ExplosionInteraction.TNT);
        check("a bed under a large blast leaves no part", this.all("mdm:bedroom_set_1grey_double_bed").size(), 0);
        check("and at most one item", List.of("", "mdm:bedroom_set_1grey_double_bed x1").contains(this.dropped()));
        this.room(0);
        for (int x = 0; x < 3; x++) {
            this.onFloor("abza_umbra:table", ROOM.east(x), Direction.NORTH);
        }
        this.level.destroyBlock(ROOM.east(1), false);
        check("a table whose middle goes closes its edges", sides(this.at(ROOM)) + "/" + sides(this.at(ROOM.east(2))), "/");
    }

    private void structures() {
        for (String id : List.of("mdm:bedroom_set_1grey_double_bed", "mdm:black_office_desk", "mdm:hanging_shelf", "abza_umbra:cradle")) {
            for (Mirror mirror : Mirror.values()) {
                for (Rotation rotation : Rotation.values()) {
                    this.room(0);
                    this.onFloor(id, ROOM, Direction.NORTH);
                    List<BlockPos> before = this.all(id);
                    BoundingBox box = BoundingBox.encapsulatingPositions(before).orElseThrow();
                    BlockPos corner = new BlockPos(box.minX(), box.minY(), box.minZ());
                    before.forEach(pos -> {
                        if (this.level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity storage) {
                            storage.setLootTable(new ResourceLocation("minecraft:chests/simple_dungeon"), 5);
                        }
                    });
                    StructureTemplate template = new StructureTemplate();
                    template.fillFromWorld(this.level, corner, box.getLength().offset(1, 1, 1), false, Blocks.AIR);
                    this.room(0);
                    StructurePlaceSettings settings = new StructurePlaceSettings().setMirror(mirror).setRotation(rotation);
                    template.placeInWorld(this.level, ROOM.above(3), ROOM.above(3), settings, RandomSource.create(1), 2);
                    String how = id + " " + mirror + " " + rotation;
                    List<BlockPos> after = this.all(id);
                    check(how + ": every part", after.size(), before.size());
                    boolean kept = after.stream().anyMatch(pos -> this.level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity storage && storage.saveWithoutMetadata().contains("LootTable"));
                    if (mirror == Mirror.NONE && !id.startsWith("abza")) {
                        check(how + ": keeps its loot table", kept);
                    }
                    this.level.getEntitiesOfClass(ItemEntity.class, new AABB(ROOM).inflate(30)).forEach(ItemEntity::discard);
                    this.player.gameMode.destroyBlock(after.get(0));
                    check(how + ": is one piece", this.all(id).size(), 0);
                }
            }
        }
        this.room(0);
        BlockState corner = block("abza_umbra:table").defaultBlockState().setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.SOUTH, true);
        check("a table's corner turned", sides(corner.rotate(Rotation.CLOCKWISE_90)), "south west");
        check("a table's corner mirrored", sides(corner.mirror(Mirror.FRONT_BACK)), "south west");
        check("not mirrored", corner.mirror(Mirror.NONE) == corner);
    }

    private void storage() {
        this.room(0);
        check("a vessel", this.onFloor("abza_umbra:vessel", ROOM, Direction.NORTH));
        RandomizableContainerBlockEntity vessel = (RandomizableContainerBlockEntity) this.level.getBlockEntity(ROOM);
        check("its slots", vessel.getContainerSize(), 27);
        check("its title", vessel.getDisplayName().getString(), "Umbral Vessel");
        vessel.startOpen(this.player);
        check("shown open", value(this.at(ROOM), "open"), "true");
        vessel.stopOpen(this.player);
        check("shown closed", value(this.at(ROOM), "open"), "false");
        check("the same storage after both", this.level.getBlockEntity(ROOM) == vessel);
        ItemStack left = HopperBlockEntity.addItem(null, vessel, new ItemStack(Items.DIAMOND, 5), Direction.UP);
        check("a hopper fills it", left.getCount() + " left, " + vessel.getItem(0).getCount() + " in", "0 left, 5 in");
        for (Direction side : Direction.values()) {
            check("item capability " + side, vessel.getCapability(ForgeCapabilities.ITEM_HANDLER, side).map(h -> h.getSlots()).orElse(0), 27);
        }
        check("a comparator", this.at(ROOM).getAnalogOutputSignal(this.level, ROOM), 1);
        this.player.gameMode.destroyBlock(ROOM);
        check("broken, it drops what it held", this.dropped(), "abza_umbra:vessel x1, minecraft:diamond x5");

        this.room(0);
        this.onFloor("mdm:black_office_desk", ROOM, Direction.NORTH);
        for (BlockPos pos : this.all("mdm:black_office_desk")) {
            boolean holds = value(this.at(pos), "part").equals("left");
            check("the desk's " + value(this.at(pos), "part") + " part keeps items", this.level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity, holds);
            check("and gives a comparator signal", this.at(pos).hasAnalogOutputSignal(), holds);
            if (holds) {
                CompoundTag tag = new CompoundTag();
                tag.putString("LootTable", "minecraft:chests/simple_dungeon");
                this.level.getBlockEntity(pos).load(tag);
                RandomizableContainerBlockEntity storage = (RandomizableContainerBlockEntity) this.level.getBlockEntity(pos);
                storage.unpackLootTable(null);
                check("a loot table fills it", !storage.isEmpty());
            }
        }
        this.room(0);
        this.onFloor("example:cupboard", ROOM, Direction.NORTH);
        List<BlockPos> cupboard = this.all("example:cupboard");
        RandomizableContainerBlockEntity storage = cupboard.stream().map(pos -> this.level.getBlockEntity(pos)).filter(RandomizableContainerBlockEntity.class::isInstance).map(RandomizableContainerBlockEntity.class::cast).findFirst().orElseThrow();
        check("a cupboard's slots", storage.getContainerSize(), 36);
        storage.startOpen(this.player);
        check("both its halves open", cupboard.stream().map(pos -> value(this.at(pos), "open")).distinct().toList(), "[true]");
        storage.stopOpen(this.player);
        check("both its halves close", cupboard.stream().map(pos -> value(this.at(pos), "open")).distinct().toList(), "[false]");
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(cupboard.get(0)), side, cupboard.get(0), false);
            InteractionResult result = this.at(cupboard.get(0)).use(this.level, this.player, InteractionHand.MAIN_HAND, hit);
            check("a cupboard used from the " + side, result.consumesAction(), side == Direction.SOUTH);
            this.player.closeContainer();
        }
    }

    /** Opens a cupboard whose items are further from the player than the 5 blocks in which Minecraft looks for them. */
    private void openFromAfar() {
        this.room(0);
        this.onFloor("example:cupboard", ROOM, Direction.NORTH);
        this.player.setPos(ROOM.getX() + 0.5, ROOM.getY(), ROOM.getZ() + 6.9);
        BlockState cupboard = this.at(ROOM);
        cupboard.use(this.level, this.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(ROOM), Direction.SOUTH, ROOM, false));
        check("opened from afar", value(this.at(ROOM), "open"), "true");
    }

    private void stillOpen() {
        check("a second later it is still open", value(this.at(ROOM), "open"), "true");
        this.player.closeContainer();
        check("closed", value(this.at(ROOM), "open"), "false");
        RandomizableContainerBlockEntity storage = this.all("example:cupboard").stream().map(pos -> this.level.getBlockEntity(pos))
                .filter(RandomizableContainerBlockEntity.class::isInstance).map(RandomizableContainerBlockEntity.class::cast).findFirst().orElseThrow();
        storage.startOpen(this.player);
        check("it opens again", value(this.at(ROOM), "open"), "true");
        storage.stopOpen(this.player);
    }

    private void joins() {
        this.room(0);
        for (BlockPos pos : List.of(ROOM, ROOM.east(), ROOM.south(), ROOM.east().south())) {
            this.onFloor("abza_umbra:table", pos, Direction.NORTH);
        }
        check("four tables", sides(this.at(ROOM)) + ", " + sides(this.at(ROOM.east())) + ", " + sides(this.at(ROOM.south())) + ", " + sides(this.at(ROOM.east().south())),
                "east south, south west, north east, north west");
        this.player.gameMode.destroyBlock(ROOM.east().south());
        check("one broken", sides(this.at(ROOM.east())) + ", " + sides(this.at(ROOM.south())), "west, north");
        for (Direction looking : Direction.Plane.HORIZONTAL) {
            this.room(0);
            Direction facing = looking.getOpposite();
            for (int i = -1; i < 2; i++) {
                this.onFloor("example:counter", ROOM.relative(facing.getClockWise(), i), looking);
            }
            check("a counter facing " + facing + ", from its left end", sides(this.at(ROOM.relative(facing.getClockWise()))) + ", " + sides(this.at(ROOM)) + ", "
                    + sides(this.at(ROOM.relative(facing.getCounterClockWise()))), "right, left right, left");
        }
        this.room(0);
        this.onFloor("example:counter", ROOM, Direction.NORTH);
        this.onFloor("example:counter", ROOM.east(), Direction.SOUTH);
        check("counters facing apart don't join", sides(this.at(ROOM)) + "/" + sides(this.at(ROOM.east())), "/");
        for (int y = 0; y < 3; y++) {
            this.place("abza_umbra:column", ROOM.south(3).above(y - 1), Direction.UP, Direction.NORTH);
        }
        check("a column", sides(this.at(ROOM.south(3))) + ", " + sides(this.at(ROOM.south(3).above())) + ", " + sides(this.at(ROOM.south(3).above(2))), "up, up down, down");
        this.level.getServer().getCommands().performPrefixedCommand(this.level.getServer().createCommandSourceStack().withSuppressedOutput(),
                "setblock " + (ROOM.getX() + 3) + " 100 -3 abza_umbra:halo[face=floor]");
        this.level.getServer().getCommands().performPrefixedCommand(this.level.getServer().createCommandSourceStack().withSuppressedOutput(),
                "setblock " + (ROOM.getX() + 4) + " 100 -3 abza_umbra:halo[face=floor]");
        check("halos set by command join", sides(this.at(ROOM.offset(3, 0, -3))) + "/" + sides(this.at(ROOM.offset(4, 0, -3))), "east/west");
    }

    private void packs() {
        check("a broken file is left out", block("broken:unknown_field"), "Block{minecraft:air}");
        check("one with no such sound too", block("broken:no_such_sound"), "Block{minecraft:air}");
        check("its neighbour isn't", ForgeRegistries.BLOCKS.containsKey(new ResourceLocation("broken:good")));
        BlockState boxes = block("mdm:boxes").defaultBlockState();
        check("a pack changes a piece of the mod's: its light", boxes.getLightEmission(), 4);
        check("its storage", ((FurnitureBlock) boxes.getBlock()).furniture().storage.rows(), 6);
        check("and leaves the rest", boxes.getSoundType() == net.minecraft.world.level.block.SoundType.WOOD);
        check("the mod's own look isn't changed", ((FurnitureBlock) boxes.getBlock()).look(boxes).shape().toAabbs().size() > 3);
        ResourceManager data = this.level.getServer().getResourceManager();
        check("a pack's own loot table file wins", data.getResource(new ResourceLocation("broken:loot_tables/blocks/good.json")).isPresent());
        check("a piece in a zip", ForgeRegistries.BLOCKS.containsKey(new ResourceLocation("example:stool")));
        check("its hitbox", block("example:stool").defaultBlockState().getShape(this.level, ROOM).bounds().maxY, 0.625);
        check("the whole-block plate is solid", block("abza_umbra:umbral_plate").defaultBlockState().isSolidRender(this.level, ROOM));
        check("a screen is passed", block("abza_umbra:screen").defaultBlockState().getCollisionShape(this.level, ROOM).isEmpty());
        check("the cradle's parts", ((FurnitureBlock) block("abza_umbra:cradle")).furniture().part.getPossibleValues(), List.of(SplitPart.WHOLE, SplitPart.MAIN, SplitPart.TOP));
    }

    /** The resource packs a client gets: every blockstate's models, every model's textures, names and material maps. */
    private void clientFiles() {
        List<RepositorySource> sources = new ArrayList<>();
        ModLoader.get().postEvent(new AddPackFindersEvent(PackType.CLIENT_RESOURCES, sources::add));
        List<PackResources> packs = new ArrayList<>();
        sources.forEach(source -> source.loadPacks(pack -> packs.add(pack.open())));
        check("the furniture packs as one, and the material maps", packs.size(), 2);
        List<String> missing = new ArrayList<>();
        int states = 0;
        for (Block block : ForgeRegistries.BLOCKS) {
            ResourceLocation id = ForgeRegistries.BLOCKS.getKey(block);
            if (!List.of("abza_umbra", "example").contains(id.getNamespace())) {
                continue;
            }
            for (String path : List.of("blockstates/" + id.getPath() + ".json", "models/item/" + id.getPath() + ".json")) {
                JsonElement json = read(packs, new ResourceLocation(id.getNamespace(), path));
                if (json == null) {
                    missing.add(id + " " + path);
                    continue;
                }
                states++;
                for (String model : strings(json, "model", "parent")) {
                    this.model(packs, new ResourceLocation(model), missing);
                }
            }
        }
        check("blockstates and items looked at", states, 28);
        check("client files that aren't there", missing, List.of());
        JsonElement names = read(packs, new ResourceLocation("abza_umbra", "lang/en_us.json"));
        check("a piece's name", names.getAsJsonObject().get("block.abza_umbra.perch").getAsString(), "Umbral Perch");
        check("a storage's title", names.getAsJsonObject().get("container.abza_umbra.vessel").getAsString(), "Vessel");
        for (String texture : List.of("abza_umbra:block/light", "example:block/brass", "mdm:block/cutlery", "mdm:block/couch")) {
            ResourceLocation id = new ResourceLocation(texture);
            check("a material map for " + texture, bytes(packs, new ResourceLocation(id.getNamespace(), "textures/" + id.getPath() + "_s.png")) != null);
        }
        check("none for a texture without a material", bytes(packs, new ResourceLocation("mdm", "textures/block/seasoning1_s.png")) == null);
    }

    private void model(List<PackResources> packs, ResourceLocation id, List<String> missing) {
        if (id.getNamespace().equals("minecraft")) {
            return;
        }
        JsonElement json = read(packs, new ResourceLocation(id.getNamespace(), "models/" + id.getPath() + ".json"));
        if (json == null) {
            missing.add("model " + id);
            return;
        }
        if (json.getAsJsonObject().has("textures")) {
            json.getAsJsonObject().getAsJsonObject("textures").entrySet().forEach(entry -> {
                ResourceLocation texture = ResourceLocation.tryParse(entry.getValue().getAsString());
                if (texture != null && !texture.getNamespace().equals("minecraft")
                        && bytes(packs, new ResourceLocation(texture.getNamespace(), "textures/" + texture.getPath() + ".png")) == null) {
                    missing.add("texture " + texture);
                }
            });
        }
    }

    private static List<String> strings(JsonElement json, String... keys) {
        List<String> out = new ArrayList<>();
        if (json.isJsonArray()) {
            json.getAsJsonArray().forEach(e -> out.addAll(strings(e, keys)));
        } else if (json.isJsonObject()) {
            json.getAsJsonObject().entrySet().forEach(e -> {
                if (List.of(keys).contains(e.getKey()) && e.getValue().isJsonPrimitive()) {
                    out.add(e.getValue().getAsString());
                } else {
                    out.addAll(strings(e.getValue(), keys));
                }
            });
        }
        return out;
    }

    private static JsonElement read(List<PackResources> packs, ResourceLocation id) {
        byte[] bytes = bytes(packs, id);
        return bytes == null ? null : JsonParser.parseString(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
    }

    private static byte[] bytes(List<PackResources> packs, ResourceLocation id) {
        for (int i = packs.size() - 1; i >= 0; i--) {
            var file = packs.get(i).getResource(PackType.CLIENT_RESOURCES, id);
            if (file != null) {
                try (var in = file.get()) {
                    return in.readAllBytes();
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }
        }
        return null;
    }

    private void mobs() {
        for (String id : List.of("mdm:set_1_fridge", "mdm:boxes", "mdm:sofa", "mdm:outdoor_table")) {
            check("mobs walk round " + id, block(id).defaultBlockState().isPathfindable(this.level, ROOM, PathComputationType.LAND), false);
        }
        for (String id : List.of("mdm:door_mat", "mdm:entryway_carpet", "mdm:ring_lamp", "mdm:wall_lamp", "abza_umbra:screen")) {
            check("mobs walk through " + id, block(id).defaultBlockState().isPathfindable(this.level, ROOM, PathComputationType.LAND));
        }
    }

    private void water() {
        this.room(0);
        for (BlockPos pos : BlockPos.betweenClosed(ROOM.offset(-6, 0, -6), ROOM.offset(6, 0, 6))) {
            if (Math.abs(pos.getX()) == 6 || Math.abs(pos.getZ()) == 6) {
                this.level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            }
        }
        this.onFloor("mdm:fork", ROOM.east(2), Direction.NORTH);
        this.onFloor("mdm:seasoning_rack", ROOM.west(2), Direction.NORTH);
        this.onFloor("mdm:bedroom_set_1grey_double_bed", ROOM.south(3), Direction.NORTH);
        this.level.setBlockAndUpdate(ROOM, Blocks.WATER.defaultBlockState());
    }

    private void afterWater() {
        check("water runs", !this.at(ROOM.east()).getFluidState().isEmpty());
        check("and washes nothing away", this.at(ROOM.east(2)).is(block("mdm:fork")) + " " + this.at(ROOM.west(2)).is(block("mdm:seasoning_rack")) + " "
                + (this.all("mdm:bedroom_set_1grey_double_bed").size() == parts("mdm:bedroom_set_1grey_double_bed")), "true true true");
        this.room(0);
        this.level.setBlockAndUpdate(ROOM, Blocks.WATER.defaultBlockState());
        check("a shelf with its foot in water", this.onFloor("mdm:steel_shelf", ROOM, Direction.NORTH));
        check("only its foot is under water", value(this.at(ROOM), "waterlogged") + " " + value(this.at(ROOM.above()), "waterlogged"), "true false");
        this.player.gameMode.destroyBlock(ROOM.above());
        check("broken, the water stays below", this.at(ROOM).is(Blocks.WATER) + " " + this.at(ROOM.above()).isAir(), "true true");
    }

    private void keep() {
        this.level.setBlockAndUpdate(KEPT.below(), Blocks.STONE.defaultBlockState());
        this.level.setBlockAndUpdate(KEPT, block("mdm:boxes").defaultBlockState());
        ((RandomizableContainerBlockEntity) this.level.getBlockEntity(KEPT)).setItem(50, new ItemStack(Items.EMERALD, 7));
        this.level.setBlockAndUpdate(KEPT.east(), block("abza_umbra:vessel").defaultBlockState());
        ((RandomizableContainerBlockEntity) this.level.getBlockEntity(KEPT.east())).setLootTable(new ResourceLocation("minecraft:chests/simple_dungeon"), 9);
        this.level.setBlockAndUpdate(KEPT.east(3), block("boxes:crate").defaultBlockState());
        check("a crate's slots", ((RandomizableContainerBlockEntity) this.level.getBlockEntity(KEPT.east(3))).getContainerSize(), 27);
        this.level.setBlockAndUpdate(KEPT.east(2), block("abza_umbra:table").defaultBlockState().setValue(BlockStateProperties.WEST, true));
        check("kept for the next run", this.at(KEPT).is(block("mdm:boxes")));
    }

    void afterRestart() {
        step("after a restart", 20, () -> {
            check("items after a restart", ((RandomizableContainerBlockEntity) this.level.getBlockEntity(KEPT)).getItem(50).getCount(), 7);
            check("a loot table after a restart", this.level.getBlockEntity(KEPT.east()).saveWithoutMetadata().getString("LootTable"), "minecraft:chests/simple_dungeon");
            check("a joined side after a restart", sides(this.at(KEPT.east(2))), "west");
            check("a crate's slots as the server's settings say", ((RandomizableContainerBlockEntity) this.level.getBlockEntity(KEPT.east(3))).getContainerSize(), 45);
        });
    }
}
