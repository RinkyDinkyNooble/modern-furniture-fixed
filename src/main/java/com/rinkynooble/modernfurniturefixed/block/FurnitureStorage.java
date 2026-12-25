package com.rinkynooble.modernfurniturefixed.block;

import com.rinkynooble.modernfurniturefixed.Furniture;
import com.rinkynooble.modernfurniturefixed.FurnitureRegistry;
import com.rinkynooble.modernfurniturefixed.FurnitureSound;
import com.rinkynooble.modernfurniturefixed.MffConfig;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * The inventory of a piece of furniture. It opens as a vanilla chest of 1 to 6 rows (the server config sets the rows per
 * piece), works with hoppers, loot tables and the item capability, and plays a sound when it opens and closes. Its title is
 * {@code container.<namespace>.<id>}. Items saved in slots past the configured size are dropped when the block loads.
 */
public final class FurnitureStorage extends RandomizableContainerBlockEntity {
    private static final MenuType<?>[] MENUS = {
        MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3,
        MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6
    };
    private static final int RECHECK_TICKS = 5;

    private final Furniture furniture;
    private NonNullList<ItemStack> items;
    /**
     * Who has it open. Minecraft's own counter looks for them within 5 blocks of the storage, and somebody who opened it by
     * another part of the furniture can stand further away.
     */
    private final Set<Player> openers = new HashSet<>();

    public FurnitureStorage(BlockPos pos, BlockState state) {
        super(FurnitureRegistry.storageType(state.getBlock()), pos, state);
        this.furniture = ((FurnitureBlock) state.getBlock()).furniture();
        this.items = NonNullList.withSize(MffConfig.storageRows(this.furniture) * 9, ItemStack.EMPTY);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        int size = this.items.size();
        if (tag.contains("Items", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Items", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                size = Math.max(size, (list.getCompound(i).getByte("Slot") & 255) + 1);
            }
        }
        this.items = NonNullList.withSize(size, ItemStack.EMPTY);
        if (!this.tryLoadLootTable(tag)) {
            ContainerHelper.loadAllItems(tag, this.items);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        int size = MffConfig.storageRows(this.furniture) * 9;
        if (this.level != null && !this.level.isClientSide && this.items.size() != size) {
            NonNullList<ItemStack> resized = NonNullList.withSize(size, ItemStack.EMPTY);
            for (int i = 0; i < this.items.size(); i++) {
                if (i < size) {
                    resized.set(i, this.items.get(i));
                } else if (!this.items.get(i).isEmpty()) {
                    Containers.dropItemStack(this.level, this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.5,
                            this.worldPosition.getZ() + 0.5, this.items.get(i));
                }
            }
            this.items = resized;
            this.setChanged();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (!this.trySaveLootTable(tag)) {
            ContainerHelper.saveAllItems(tag, this.items);
        }
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return this.items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    public int getContainerSize() {
        return this.items.size();
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatableWithFallback(Util.makeDescriptionId("container", this.furniture.id), this.furniture.definition.englishName());
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        int rows = Math.max(1, Math.min(6, this.items.size() / 9));
        return new ChestMenu(MENUS[rows - 1], id, inventory, this, rows);
    }

    @Override
    public void startOpen(Player player) {
        if (!this.remove && !player.isSpectator() && this.openers.add(player) && this.openers.size() == 1) {
            this.opened(player, true);
            this.recheckSoon();
        }
    }

    @Override
    public void stopOpen(Player player) {
        if (!this.remove && this.openers.remove(player) && this.openers.isEmpty()) {
            this.opened(player, false);
        }
    }

    /** Called from the block's scheduled tick, so the furniture closes even if a player leaves without closing it. */
    void recheckOpen() {
        if (this.remove || this.openers.isEmpty()) {
            return;
        }
        this.openers.removeIf(player -> player.isRemoved() || !(player.containerMenu instanceof ChestMenu menu && menu.getContainer() == this));
        if (this.openers.isEmpty()) {
            this.opened(null, false);
        } else {
            this.recheckSoon();
        }
    }

    private void recheckSoon() {
        if (this.level != null) {
            this.level.scheduleTick(this.worldPosition, this.getBlockState().getBlock(), RECHECK_TICKS);
        }
    }

    private void opened(@Nullable Player player, boolean open) {
        if (this.level == null) {
            return;
        }
        BlockState state = this.getBlockState();
        this.level.gameEvent(player, open ? GameEvent.CONTAINER_OPEN : GameEvent.CONTAINER_CLOSE, this.worldPosition);
        this.level.playSound(null, this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.5, this.worldPosition.getZ() + 0.5,
                FurnitureSound.storage(this.furniture.definition.storage, open), SoundSource.BLOCKS, 0.5F, this.level.random.nextFloat() * 0.1F + 0.9F);
        ((StorageFurnitureBlock) state.getBlock()).setOpen(this.level, this.worldPosition, state, open);
    }
}
