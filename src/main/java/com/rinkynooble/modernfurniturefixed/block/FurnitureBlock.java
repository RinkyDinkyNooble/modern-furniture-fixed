package com.rinkynooble.modernfurniturefixed.block;

import com.rinkynooble.modernfurniturefixed.Furniture;
import com.rinkynooble.modernfurniturefixed.FurnitureSound;
import com.rinkynooble.modernfurniturefixed.SplitPart;
import com.rinkynooble.modernfurniturefixed.compile.FurnitureDefinition;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Every piece of furniture. What it looks like and does comes from its {@link Furniture}. */
public class FurnitureBlock extends Block implements SimpleWaterloggedBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    /** Set while a block is made: Minecraft asks for its states before the constructor has run. */
    private static final ThreadLocal<Furniture> MAKING = new ThreadLocal<>();

    private final Furniture furniture;
    private final Map<BlockState, Furniture.Look> looks = new Reference2ObjectOpenHashMap<>();
    @Nullable
    private final FurnitureJoins joins;

    protected FurnitureBlock(Furniture furniture) {
        super(properties(furniture.definition));
        this.furniture = furniture;
        this.joins = furniture.definition.joins != null ? new FurnitureJoins(this, furniture.definition.joins) : null;
        this.stateDefinition.getPossibleStates().forEach(state -> this.looks.put(state, furniture.look(state)));
        BlockState state = this.stateDefinition.any();
        for (BooleanProperty off : List.of(OPEN, WATERLOGGED)) {
            state = state.hasProperty(off) ? state.setValue(off, false) : state;
        }
        if (this.joins != null) {
            state = this.joins.alone(state);
        }
        this.registerDefaultState(state.hasProperty(FACING) ? state.setValue(FACING, Direction.NORTH) : state);
    }

    public static FurnitureBlock create(Furniture furniture) {
        MAKING.set(furniture);
        try {
            return furniture.storage != null ? new StorageFurnitureBlock(furniture) : new FurnitureBlock(furniture);
        } finally {
            MAKING.remove();
        }
    }

    private static Properties properties(FurnitureDefinition definition) {
        Properties properties = Properties.of().sound(FurnitureSound.of(definition.sound)).strength(definition.hardness, definition.resistance)
                .instrument(NoteBlockInstrument.BASEDRUM).pushReaction(PushReaction.BLOCK);
        if (!definition.solid) {
            properties.noOcclusion().isRedstoneConductor((state, level, pos) -> false);
        }
        if (definition.passable) {
            properties.noCollission();
        }
        if (definition.light > 0) {
            properties.lightLevel(state -> definition.light);
        }
        if (definition.glowing) {
            properties.hasPostProcess((state, level, pos) -> true).emissiveRendering((state, level, pos) -> true);
        }
        if (definition.burns) {
            properties.ignitedByLava();
        }
        return properties;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        Furniture furniture = MAKING.get();
        FurnitureDefinition definition = furniture.definition;
        if (definition.facing) {
            builder.add(FACING);
        }
        if (furniture.face != null) {
            builder.add(furniture.face);
        }
        if (furniture.part != null) {
            builder.add(furniture.part);
        }
        if (definition.storage != null && definition.storage.openModel() != null) {
            builder.add(OPEN);
        }
        if (definition.waterloggable) {
            builder.add(WATERLOGGED);
        }
        if (definition.joins != null) {
            FurnitureJoins.properties(definition.joins.kind()).forEach(builder::add);
        }
    }

    public Furniture furniture() {
        return this.furniture;
    }

    public Furniture.Look look(BlockState state) {
        return this.looks.get(state);
    }

    // ------------------------------------------------------------------ shape

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.looks.get(state).shape();
    }

    @Override
    public VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.furniture.definition.solid ? super.getVisualShape(state, level, pos, context) : Shapes.empty();
    }

    @Override
    public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
        return type == PathComputationType.WATER ? super.isPathfindable(state, level, pos, type) : this.looks.get(state).walkable();
    }

    // ------------------------------------------------------------------ placing and breaking

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = FurniturePlacement.stateFor(this, context);
        return state != null && this.joins != null ? this.joins.joined(state, context.getLevel(), context.getClickedPos()) : state;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        FurniturePlacement.placeParts(this, level, pos, state);
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        FurniturePlacement.breakPiece(this, level, pos, state, player);
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public void onBlockExploded(BlockState state, Level level, BlockPos pos, Explosion explosion) {
        FurniturePlacement.breakPiece(this, level, pos, state, null);
        super.onBlockExploded(state, level, pos, explosion);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        SplitPart part = FurniturePlacement.part(this, state);
        return part == SplitPart.MAIN || part == SplitPart.WHOLE ? super.getDrops(state, params) : List.of();
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState beside, LevelAccessor level, BlockPos pos, BlockPos besidePos) {
        if (this.getFluidState(state).is(Fluids.WATER)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return this.joins != null ? this.joins.joined(state, side, beside) : state;
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        BlockState turned = state.hasProperty(FACING) ? state.setValue(FACING, rotation.rotate(state.getValue(FACING))) : state;
        return this.joins != null ? this.joins.rotate(turned, rotation) : turned;
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) {
            return state;
        }
        BlockState turned = state.hasProperty(FACING) ? state.setValue(FACING, mirror.mirror(state.getValue(FACING))) : state;
        turned = FurniturePlacement.mirrorPart(this, turned);
        return this.joins != null ? this.joins.mirror(turned, mirror) : turned;
    }

    // ------------------------------------------------------------------ water

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.hasProperty(WATERLOGGED) && state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public boolean canPlaceLiquid(BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return state.hasProperty(WATERLOGGED) && SimpleWaterloggedBlock.super.canPlaceLiquid(level, pos, state, fluid);
    }

    /** Structures ask this of every block that can hold water, without asking {@link #canPlaceLiquid} first. */
    @Override
    public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
        return state.hasProperty(WATERLOGGED) && SimpleWaterloggedBlock.super.placeLiquid(level, pos, state, fluid);
    }

    @Override
    public ItemStack pickupBlock(LevelAccessor level, BlockPos pos, BlockState state) {
        return state.hasProperty(WATERLOGGED) ? SimpleWaterloggedBlock.super.pickupBlock(level, pos, state) : ItemStack.EMPTY;
    }

    @Override
    public boolean canBeReplaced(BlockState state, Fluid fluid) {
        return false;
    }
}
