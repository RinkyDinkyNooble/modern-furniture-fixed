package com.rinkynooble.mffverify;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.registries.ForgeRegistries;

/** Everything a block state of the mod's does that the game can tell, through Minecraft's own methods, so any version can be dumped. */
final class Dump {
    private Dump() {
    }

    @SuppressWarnings("deprecation")
    static void write(ServerLevel level) {
        BlockPos pos = new BlockPos(0, 100, 0);
        JsonObject out = new JsonObject();
        for (Block block : ForgeRegistries.BLOCKS) {
            if (!ForgeRegistries.BLOCKS.getKey(block).getNamespace().equals("mdm")) {
                continue;
            }
            JsonObject json = new JsonObject();
            SoundType sound = block.defaultBlockState().getSoundType();
            json.addProperty("sound", sound.getBreakSound().getLocation() + " " + sound.getStepSound().getLocation());
            json.addProperty("default", block.defaultBlockState().toString());
            json.addProperty("item", String.valueOf(ForgeRegistries.ITEMS.getKey(block.asItem())));
            json.addProperty("resistance", block.getExplosionResistance());
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                LootParams.Builder loot = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                        .withParameter(LootContextParams.TOOL, net.minecraft.world.item.ItemStack.EMPTY);
                json.addProperty(state.toString(), String.join(" | ", "light " + state.getLightEmission(), "hard " + state.getDestroySpeed(level, pos),
                        "occludes " + state.canOcclude(), "sky " + state.propagatesSkylightDown(level, pos), "blocks light " + state.getLightBlock(level, pos),
                        "glows " + state.emissiveRendering(level, pos), "burns " + state.ignitedByLava(), "conducts " + state.isRedstoneConductor(level, pos),
                        "suffocates " + state.isSuffocating(level, pos), "push " + state.getPistonPushReaction(), "entity " + state.hasBlockEntity(),
                        "walk " + state.isPathfindable(level, pos, PathComputationType.LAND), "tool " + state.requiresCorrectToolForDrops(),
                        "drops " + state.getDrops(loot), "shape " + boxes(state.getShape(level, pos)), "collides " + boxes(state.getCollisionShape(level, pos)),
                        "tags " + state.getTags().map(tag -> tag.location().toString()).sorted().toList()));
            }
            out.add(ForgeRegistries.BLOCKS.getKey(block).toString(), json);
        }
        try {
            Files.writeString(Path.of("dump.json"), new GsonBuilder().setPrettyPrinting().create().toJson(out));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Verify.check("dumped", out.size(), 253);
    }

    /** The shape's volume as pixels would show it: which of the block's 4096 are inside, as a hash, and its bounds. */
    private static String boxes(VoxelShape shape) {
        if (shape.isEmpty()) {
            return "none";
        }
        List<net.minecraft.world.phys.AABB> boxes = shape.toAabbs();
        long hash = 17;
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    double px = (x + 0.5) / 16;
                    double py = (y + 0.5) / 16;
                    double pz = (z + 0.5) / 16;
                    hash = hash * 31 + (boxes.stream().anyMatch(b -> b.contains(px, py, pz)) ? 1 : 0);
                }
            }
        }
        return Long.toHexString(hash) + " " + shape.bounds();
    }
}
