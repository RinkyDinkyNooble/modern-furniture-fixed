package com.rinkynooble.modernfurniturefixed.block;

import com.rinkynooble.modernfurniturefixed.MffConfig;
import com.rinkynooble.modernfurniturefixed.SplitPart;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Where furniture goes when it is placed: on the floor, wall or ceiling that was clicked, and, for furniture larger than
 * one block, into every space it fills. Each part works out its model and hitbox from its own block state, so a part whose
 * neighbours are missing (a building that lost a block, a part broken on its own) stays as it is.
 */
public final class FurniturePlacement {
    private static final int PARTICLES_DESTROY_BLOCK = 2001;

    private FurniturePlacement() {
    }

    public static SplitPart part(FurnitureBlock block, BlockState state) {
        EnumProperty<SplitPart> property = block.furniture().part;
        return property != null ? state.getValue(property) : SplitPart.WHOLE;
    }

    /**
     * The state to place in the clicked space, or null if the furniture can't go there. Clicked on a surface it isn't made
     * for, it takes one beside it that it is; what hangs from a ceiling always needs one.
     */
    @Nullable
    static BlockState stateFor(FurnitureBlock block, BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = block.defaultBlockState();
        Set<String> mounts = block.furniture().definition.mounts.keySet();
        Direction clicked = context.getClickedFace();
        String mount = clicked == Direction.UP ? "floor" : clicked == Direction.DOWN ? "ceiling" : "wall";
        if (!mounts.isEmpty() && !mounts.contains(mount)) {
            mount = mounts.size() == 1 ? mounts.iterator().next() : mounts.stream()
                    .filter(name -> !level.getBlockState(pos.relative(towards(name, context.getHorizontalDirection()))).canBeReplaced())
                    .findFirst().orElse(null);
        }
        if (mount == null || mounts.contains(mount) && mount.equals("ceiling") && level.getBlockState(pos.above()).canBeReplaced()) {
            return null;
        }
        if (block.furniture().face != null) {
            state = state.setValue(block.furniture().face, AttachFace.valueOf(mount.toUpperCase(Locale.ROOT)));
        }
        if (state.hasProperty(FurnitureBlock.FACING)) {
            boolean onWall = mounts.contains("wall") && mount.equals("wall") && clicked.getAxis().isHorizontal();
            state = state.setValue(FurnitureBlock.FACING, onWall ? clicked : context.getHorizontalDirection().getOpposite());
        }
        if (state.hasProperty(FurnitureBlock.WATERLOGGED)) {
            state = state.setValue(FurnitureBlock.WATERLOGGED, level.getFluidState(pos).getType() == Fluids.WATER);
        }
        EnumProperty<SplitPart> property = block.furniture().part;
        if (property == null) {
            return state;
        }
        // The clicked space takes the main part, or, if the piece doesn't fit that way, another one: first those that raise
        // or lower it, then those that move it sideways.
        List<BlockState> parts = parts(block, state);
        parts.sort(Comparator.comparingInt(part -> distance(block.look(part).offset())));
        for (BlockState part : parts) {
            if (fits(block, part, level, pos)) {
                return part;
            }
        }
        return null;
    }

    /** Which way a surface is from the furniture on it; a wall is the one the player looks at. */
    private static Direction towards(String mount, Direction looking) {
        return mount.equals("floor") ? Direction.DOWN : mount.equals("ceiling") ? Direction.UP : looking;
    }

    private static int distance(Vec3i offset) {
        return Math.abs(offset.getY()) + 4 * (Math.abs(offset.getX()) + Math.abs(offset.getZ()));
    }

    /** The states of every part of the piece that {@code state} is a part of. */
    static List<BlockState> parts(FurnitureBlock block, BlockState state) {
        List<BlockState> parts = new ArrayList<>();
        EnumProperty<SplitPart> property = block.furniture().part;
        if (property != null) {
            for (SplitPart part : property.getPossibleValues()) {
                BlockState candidate = state.setValue(property, part);
                if (block.look(candidate).offset() != null) {
                    parts.add(candidate);
                }
            }
        }
        return parts;
    }

    /** Where another part of the piece belongs, for a part at {@code pos}. */
    private static BlockPos at(FurnitureBlock block, BlockPos pos, BlockState state, BlockState other) {
        return pos.subtract(block.look(state).offset()).offset(block.look(other).offset());
    }

    /** True if the spaces the other parts need are free, for a part about to be placed at {@code pos}. */
    private static boolean fits(FurnitureBlock block, BlockState state, Level level, BlockPos pos) {
        for (BlockState other : parts(block, state)) {
            BlockPos at = at(block, pos, state, other);
            if (other != state && (level.isOutsideBuildHeight(at) || !level.getWorldBorder().isWithinBounds(at)
                    || !level.getBlockState(at).canBeReplaced() || !level.isUnobstructed(other, at, CollisionContext.empty()))) {
                return false;
            }
        }
        return true;
    }

    /** Places the other parts around a part that was just placed. */
    static void placeParts(FurnitureBlock block, Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide || block.look(state).offset() == null) {
            return;
        }
        for (BlockState other : parts(block, state)) {
            if (other != state) {
                BlockPos at = at(block, pos, state, other);
                if (other.hasProperty(FurnitureBlock.WATERLOGGED)) {
                    other = other.setValue(FurnitureBlock.WATERLOGGED, level.getFluidState(at).getType() == Fluids.WATER);
                }
                level.setBlock(at, other, Block.UPDATE_ALL);
            }
        }
        level.blockUpdated(pos, Blocks.AIR);
        state.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
    }

    /**
     * When a player or a blast breaks a part and the server config says to, breaks the rest of the piece too. The main
     * part is broken normally, so it drops the item once; the others are removed, and the part that holds the storage
     * drops its contents as it goes.
     */
    static void breakPiece(FurnitureBlock block, Level level, BlockPos pos, BlockState state, @Nullable Player player) {
        if (level.isClientSide || block.look(state).offset() == null || !MffConfig.breakWholePiece()) {
            return;
        }
        for (BlockState expected : parts(block, state)) {
            BlockPos at = at(block, pos, state, expected);
            BlockState there = level.getBlockState(at);
            if (at.equals(pos) || !samePiece(there, expected, block)) {
                continue;
            }
            if (part(block, there) == SplitPart.MAIN) {
                level.destroyBlock(at, player == null || !player.isCreative(), player);
            } else {
                level.setBlock(at, there.getFluidState().createLegacyBlock(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                level.levelEvent(null, PARTICLES_DESTROY_BLOCK, at, Block.getId(there));
            }
        }
    }

    /** Where another part of the same piece is, or null if it isn't there. */
    @Nullable
    static BlockPos find(FurnitureBlock block, BlockGetter level, BlockPos pos, BlockState state, SplitPart part) {
        if (part(block, state) == part) {
            return pos;
        }
        BlockState expected = state.setValue(block.furniture().part, part);
        if (block.look(state).offset() == null || block.look(expected).offset() == null) {
            return null;
        }
        BlockPos at = at(block, pos, state, expected);
        return samePiece(level.getBlockState(at), expected, block) ? at : null;
    }

    /**
     * The part that a mirrored part becomes. The furniture itself isn't mirrored, so its parts change places within the
     * spaces it fills: left and right swap, and on a bed whose second half is to the right, the two halves do.
     */
    static BlockState mirrorPart(FurnitureBlock block, BlockState state) {
        EnumProperty<SplitPart> property = block.furniture().part;
        SplitPart part = part(block, state);
        if (property == null || part == SplitPart.WHOLE) {
            return state;
        }
        int sides = 0;
        for (SplitPart x : List.of(SplitPart.LEFT, SplitPart.RIGHT)) {
            sides += property.getPossibleValues().stream().anyMatch(other -> other != SplitPart.WHOLE && other.x == x.x) ? x.x : 0;
        }
        SplitPart mirrored = SplitPart.at(sides - part.x, part.y, part.z);
        return mirrored != null && property.getPossibleValues().contains(mirrored) ? state.setValue(property, mirrored) : state;
    }

    /** True if a block state is the expected part of the same piece, whether or not it is open or under water. */
    private static boolean samePiece(BlockState candidate, BlockState expected, FurnitureBlock block) {
        if (!candidate.is(block)) {
            return false;
        }
        for (Property<?> property : candidate.getProperties()) {
            if (property != FurnitureBlock.WATERLOGGED && property != FurnitureBlock.OPEN
                    && !candidate.getValue(property).equals(expected.getValue(property))) {
                return false;
            }
        }
        return true;
    }
}
