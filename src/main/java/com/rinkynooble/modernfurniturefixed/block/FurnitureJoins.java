package com.rinkynooble.modernfurniturefixed.block;

import com.rinkynooble.modernfurniturefixed.compile.FurnitureDefinition.Joins;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraftforge.registries.ForgeRegistries;

/** Furniture whose blocks become one drawing side by side: which sides are joined, kept in the block's state. */
final class FurnitureJoins {
    private static final List<BooleanProperty> ROW = List.of(BooleanProperty.create("left"), BooleanProperty.create("right"));
    private static final List<BooleanProperty> COLUMN = List.of(BlockStateProperties.UP, BlockStateProperties.DOWN);
    private static final List<BooleanProperty> FLAT = List.of(BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH,
            BlockStateProperties.WEST);

    private final FurnitureBlock block;
    private final Joins joins;
    /** The other blocks it joins to, by id and by tag. */
    private final Set<ResourceLocation> with;
    private final List<TagKey<Block>> withTags;

    FurnitureJoins(FurnitureBlock block, Joins joins) {
        this.block = block;
        this.joins = joins;
        this.with = joins.with().stream().filter(name -> !name.startsWith("#")).map(ResourceLocation::new).collect(Collectors.toUnmodifiableSet());
        this.withTags = joins.with().stream().filter(name -> name.startsWith("#"))
                .map(name -> TagKey.create(Registries.BLOCK, new ResourceLocation(name.substring(1)))).toList();
    }

    static List<BooleanProperty> properties(Joins.Kind kind) {
        return switch (kind) {
            case ROW -> ROW;
            case COLUMN -> COLUMN;
            case FLAT -> FLAT;
        };
    }

    BlockState alone(BlockState state) {
        for (BooleanProperty side : properties(this.joins.kind())) {
            state = state.setValue(side, false);
        }
        return state;
    }

    /** The way a joined side faces in the world. */
    private Direction direction(BlockState state, int side) {
        return switch (this.joins.kind()) {
            case ROW -> {
                Direction facing = state.hasProperty(FurnitureBlock.FACING) ? state.getValue(FurnitureBlock.FACING) : Direction.NORTH;
                yield side == 0 ? facing.getClockWise() : facing.getCounterClockWise();
            }
            case COLUMN -> side == 0 ? Direction.UP : Direction.DOWN;
            case FLAT -> Direction.from2DDataValue(side + 2);
        };
    }

    BlockState joined(BlockState state, LevelReader level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            state = this.joined(state, side, level.getBlockState(pos.relative(side)));
        }
        return state;
    }

    BlockState joined(BlockState state, Direction side, BlockState beside) {
        List<BooleanProperty> sides = properties(this.joins.kind());
        for (int i = 0; i < sides.size(); i++) {
            if (this.direction(state, i) == side) {
                return state.setValue(sides.get(i), this.joins(state, beside));
            }
        }
        return state;
    }

    private boolean joins(BlockState state, BlockState beside) {
        if (!beside.is(this.block) && !this.joinsOther(beside)) {
            return false;
        }
        boolean sameWay = this.joins.kind() == Joins.Kind.FLAT || !state.hasProperty(FurnitureBlock.FACING)
                || !beside.hasProperty(FurnitureBlock.FACING) || beside.getValue(FurnitureBlock.FACING) == state.getValue(FurnitureBlock.FACING);
        EnumProperty<AttachFace> face = this.block.furniture().face;
        return sameWay && (face == null || !beside.is(this.block) || beside.getValue(face) == state.getValue(face));
    }

    private boolean joinsOther(BlockState beside) {
        return !this.with.isEmpty() && this.with.contains(ForgeRegistries.BLOCKS.getKey(beside.getBlock())) || this.withTags.stream().anyMatch(beside::is);
    }

    /** A row's left and right turn with the way it faces; a flat piece's sides turn themselves. */
    BlockState rotate(BlockState state, Rotation rotation) {
        BlockState out = state;
        for (int i = 0; i < 4 && this.joins.kind() == Joins.Kind.FLAT; i++) {
            Direction to = rotation.rotate(this.direction(state, i));
            out = out.setValue(FLAT.get((to.get2DDataValue() + 2) % 4), state.getValue(FLAT.get(i)));
        }
        return out;
    }

    BlockState mirror(BlockState state, Mirror mirror) {
        if (this.joins.kind() == Joins.Kind.ROW) {
            return state.setValue(ROW.get(0), state.getValue(ROW.get(1))).setValue(ROW.get(1), state.getValue(ROW.get(0)));
        }
        BlockState out = state;
        for (int i = 0; i < 4 && this.joins.kind() == Joins.Kind.FLAT; i++) {
            Direction to = mirror.mirror(this.direction(state, i));
            out = out.setValue(FLAT.get((to.get2DDataValue() + 2) % 4), state.getValue(FLAT.get(i)));
        }
        return out;
    }
}
