package com.rinkynooble.modernfurniturefixed;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.rinkynooble.modernfurniturefixed.compile.FurnitureDefinition;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

/**
 * The sounds furniture makes. A definition names a block of Minecraft's to sound like, or sounds of its own; those need no
 * registration, only a sounds.json in the pack. Storage plays Minecraft's barrel sounds unless a definition names others.
 */
public final class FurnitureSound {
    private static final SoundEvent OPEN = own("block.furniture.open");
    private static final SoundEvent CLOSE = own("block.furniture.close");
    /** The sounds storage plays, for the client setting that turns them off. */
    private static final Set<ResourceLocation> STORAGE = ConcurrentHashMap.newKeySet();

    static {
        STORAGE.add(OPEN.getLocation());
        STORAGE.add(CLOSE.getLocation());
    }

    private FurnitureSound() {
    }

    private static SoundEvent own(String name) {
        return SoundEvent.createVariableRangeEvent(new ResourceLocation(ModernFurniture.ID, name));
    }

    /** "oak_planks", or an object: {@code like} a block, with its own break, step, place, hit and fall, volume and pitch. */
    public static SoundType of(JsonElement json) {
        if (!json.isJsonObject()) {
            return like(json.getAsString());
        }
        JsonObject sounds = json.getAsJsonObject();
        SoundType like = like(sounds.has("like") ? sounds.get("like").getAsString() : "oak_planks");
        return new SoundType(sounds.has("volume") ? sounds.get("volume").getAsFloat() : like.getVolume(),
                sounds.has("pitch") ? sounds.get("pitch").getAsFloat() : like.getPitch(),
                event(sounds, "break", like, SoundType::getBreakSound), event(sounds, "step", like, SoundType::getStepSound),
                event(sounds, "place", like, SoundType::getPlaceSound), event(sounds, "hit", like, SoundType::getHitSound),
                event(sounds, "fall", like, SoundType::getFallSound));
    }

    private static SoundEvent event(JsonObject sounds, String name, SoundType like, Function<SoundType, SoundEvent> fallback) {
        return sounds.has(name) ? SoundEvent.createVariableRangeEvent(new ResourceLocation(sounds.get(name).getAsString())) : fallback.apply(like);
    }

    private static SoundType like(String name) {
        ResourceLocation id = new ResourceLocation(name);
        Block block = BuiltInRegistries.BLOCK.get(id);
        if (block == Blocks.AIR) {
            throw new IllegalArgumentException("sound: no block of Minecraft's is called " + id);
        }
        return block.defaultBlockState().getSoundType();
    }

    public static SoundEvent storage(FurnitureDefinition.Storage storage, boolean open) {
        String name = open ? storage.openSound() : storage.closeSound();
        return name == null ? open ? OPEN : CLOSE : SoundEvent.createVariableRangeEvent(new ResourceLocation(name));
    }

    static void register(RegisterEvent.RegisterHelper<SoundEvent> registry) {
        registry.register(OPEN.getLocation(), OPEN);
        registry.register(CLOSE.getLocation(), CLOSE);
    }

    /** Only a pack's own sounds can be turned off: one of Minecraft's would be silent for everything else that makes it. */
    static void addStorageSounds(FurnitureDefinition definition) {
        for (boolean open : new boolean[] {true, false}) {
            if (definition.storage != null) {
                ResourceLocation sound = storage(definition.storage, open).getLocation();
                if (sound.getNamespace().equals(definition.namespace)) {
                    STORAGE.add(sound);
                }
            }
        }
    }

    /** Mutes the storage sounds for players who turned them off in the client config. */
    @Mod.EventBusSubscriber(modid = ModernFurniture.ID, value = Dist.CLIENT)
    public static final class ClientEvents {
        private ClientEvents() {
        }

        @SubscribeEvent
        public static void onPlaySound(PlaySoundEvent event) {
            SoundInstance sound = event.getSound();
            if (sound != null && STORAGE.contains(sound.getLocation()) && !MffConfig.furnitureSounds()) {
                event.setSound(null);
            }
        }
    }
}
