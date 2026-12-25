package com.rinkynooble.modernfurniturefixed;

import com.rinkynooble.modernfurniturefixed.block.FurnitureBlock;
import com.rinkynooble.modernfurniturefixed.block.FurnitureStorage;
import com.rinkynooble.modernfurniturefixed.pack.FurniturePacks;
import com.rinkynooble.modernfurniturefixed.pack.FurnitureTab;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

/**
 * Registers every piece of furniture under its id: the block, its item, its storage, and the creative tabs. Each piece with
 * storage has a block entity type of its own id, so items saved by MDM load.
 */
public final class FurnitureRegistry {
    private static final Map<Block, BlockEntityType<FurnitureStorage>> STORAGE = new IdentityHashMap<>();

    private final FurniturePacks packs;
    private final Map<ResourceLocation, FurnitureBlock> blocks = new LinkedHashMap<>();

    FurnitureRegistry(FurniturePacks packs) {
        this.packs = packs;
    }

    public static BlockEntityType<FurnitureStorage> storageType(Block block) {
        return STORAGE.get(block);
    }

    void register(RegisterEvent event) {
        event.register(Registries.BLOCK, registry -> {
            for (Furniture furniture : this.packs.furniture()) {
                FurnitureBlock block = this.block(furniture);
                if (block != null) {
                    registry.register(furniture.id, block);
                    this.blocks.put(furniture.id, block);
                    FurnitureSound.addStorageSounds(furniture.definition);
                }
            }
        });
        event.register(Registries.ITEM, registry -> {
            this.blocks.forEach((id, block) -> registry.register(id, new BlockItem(block, new Item.Properties())));
            registry.register(new ResourceLocation(ModernFurniture.ID, "furniture_parts"), new Item(new Item.Properties()));
        });
        event.register(Registries.BLOCK_ENTITY_TYPE, registry -> this.blocks.forEach((id, block) -> {
            if (block.furniture().storage != null) {
                BlockEntityType<FurnitureStorage> type = BlockEntityType.Builder.of(FurnitureStorage::new, block).build(null);
                registry.register(id, type);
                STORAGE.put(block, type);
            }
        }));
        event.register(Registries.SOUND_EVENT, FurnitureSound::register);
        event.register(Registries.CREATIVE_MODE_TAB, registry -> this.packs.tabs().forEach((id, tab) -> registry.register(id, this.tab(id, tab))));
    }

    /** A piece's block, or null if it can't be made. A pack's mistake in one of the mod's own pieces leaves that as it was. */
    @Nullable
    private FurnitureBlock block(Furniture furniture) {
        try {
            if (ForgeRegistries.BLOCKS.containsKey(furniture.id) || ForgeRegistries.ITEMS.containsKey(furniture.id)) {
                throw new IllegalArgumentException("there is a block or an item of that name already");
            }
            return FurnitureBlock.create(furniture);
        } catch (RuntimeException e) {
            Furniture own = this.packs.leaveOut(furniture.id);
            ModernFurniture.LOGGER.error("Furniture {} is {}: {}", furniture.id, own != null ? "left as it was" : "left out", e.getMessage());
            return own != null ? FurnitureBlock.create(own) : null;
        }
    }

    private CreativeModeTab tab(ResourceLocation id, FurnitureTab tab) {
        return CreativeModeTab.builder()
                .title(Component.translatableWithFallback("item_group." + id.toLanguageKey(), tab.name()))
                .icon(() -> new ItemStack(ForgeRegistries.ITEMS.containsKey(tab.icon()) ? ForgeRegistries.ITEMS.getValue(tab.icon()) : Items.PAINTING))
                .displayItems((parameters, items) -> {
                    for (ResourceLocation item : tab.items()) {
                        if (ForgeRegistries.ITEMS.containsKey(item)) {
                            items.accept(ForgeRegistries.ITEMS.getValue(item));
                        }
                    }
                })
                .withSearchBar()
                .build();
    }
}
