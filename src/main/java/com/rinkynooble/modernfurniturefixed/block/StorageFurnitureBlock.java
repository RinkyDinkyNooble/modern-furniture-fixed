package com.rinkynooble.modernfurniturefixed.block;

import com.rinkynooble.modernfurniturefixed.Furniture;
import com.rinkynooble.modernfurniturefixed.SplitPart;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Furniture with storage. Each piece has one inventory, kept by one block: an unsplit piece itself, or the first part
 * listed as opening it. Using any part that opens it opens that inventory.
 */
public final class StorageFurnitureBlock extends FurnitureBlock implements EntityBlock {
    StorageFurnitureBlock(Furniture furniture) {
        super(furniture);
    }

    /** True for the block that keeps the piece's items. */
    public boolean holdsItems(BlockState state) {
        List<SplitPart> parts = this.furniture().storage.parts();
        SplitPart part = FurniturePlacement.part(this, state);
        return part == SplitPart.WHOLE || parts.isEmpty() || parts.get(0) == part;
    }

    /** Where the piece's items are, for a block that opens them, or null if this one doesn't or the part is missing. */
    @Nullable
    private BlockPos holder(BlockGetter level, BlockPos pos, BlockState state) {
        if (this.holdsItems(state)) {
            return pos;
        }
        List<SplitPart> parts = this.furniture().storage.parts();
        return parts.contains(FurniturePlacement.part(this, state)) ? FurniturePlacement.find(this, level, pos, state, parts.get(0)) : null;
    }

    /** True if the storage opens from the clicked side: any side, or only the sides its file lists. */
    private boolean opensFrom(BlockState state, Direction side) {
        List<String> faces = this.furniture().storage.faces();
        if (faces.isEmpty()) {
            return true;
        }
        Direction front = state.hasProperty(FACING) ? state.getValue(FACING) : Direction.NORTH;
        String name = side == Direction.UP ? "top" : side == Direction.DOWN ? "bottom" : side == front ? "front" : side == front.getOpposite() ? "back"
                : side == front.getClockWise() ? "left" : "right";
        return faces.contains(name);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos holder = this.holder(level, pos, state);
        if (holder == null || !this.opensFrom(state, hit.getDirection())) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && level.getBlockEntity(holder) instanceof FurnitureStorage storage) {
            player.openMenu(storage);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Shows the piece's open or closed model, on every part of it. */
    void setOpen(Level level, BlockPos pos, BlockState state, boolean open) {
        if (!state.hasProperty(OPEN)) {
            return;
        }
        level.setBlock(pos, state.setValue(OPEN, open), 3);
        for (BlockState part : FurniturePlacement.parts(this, state)) {
            BlockPos at = FurniturePlacement.find(this, level, pos, state, FurniturePlacement.part(this, part));
            if (at != null) {
                level.setBlock(at, level.getBlockState(at).setValue(OPEN, open), 3);
            }
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return this.holdsItems(state) ? new FurnitureStorage(pos, state) : null;
    }

    /** Drops the contents when the block that keeps them is replaced by another block. */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof FurnitureStorage storage) {
            Containers.dropContents(level, pos, storage);
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Nullable
    @Override
    public MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        BlockPos holder = this.holder(level, pos, state);
        return holder != null && level.getBlockEntity(holder) instanceof MenuProvider provider ? provider : null;
    }

    @Override
    public boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        super.triggerEvent(state, level, pos, id, param);
        BlockEntity blockEntity = level.getBlockEntity(pos);
        return blockEntity != null && blockEntity.triggerEvent(id, param);
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return this.holdsItems(state);
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof FurnitureStorage storage) {
            storage.recheckOpen();
        }
    }
}
