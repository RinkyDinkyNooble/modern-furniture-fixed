package com.rinkynooble.modernfurniturefixed;

import com.rinkynooble.modernfurniturefixed.pack.FurniturePacks;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.NetworkRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Modern Furniture Forked. The mod id is MDM's, so worlds and buildings made with MDM load with it. */
@Mod(ModernFurniture.ID)
public final class ModernFurniture {
    public static final String ID = "mdm";
    public static final Logger LOGGER = LoggerFactory.getLogger("Modern Furniture");

    public ModernFurniture(FMLJavaModLoadingContext context) {
        FurniturePacks packs = FurniturePacks.load();
        MffConfig.register(packs.furniture());
        requireSamePacks(packs.version());
        IEventBus bus = context.getModEventBus();
        bus.addListener(new FurnitureRegistry(packs)::register);
        bus.addListener(packs::addPackFinders);
    }

    /**
     * Refuses a player whose furniture packs give other blocks, states or hitboxes than the server's: every block registered
     * after them would be drawn as another one. The channel sends nothing; its version is compared when somebody joins.
     */
    private static void requireSamePacks(String version) {
        Predicate<String> accepted = version.equals(FurniturePacks.NONE) ? NetworkRegistry.acceptMissingOr(version) : version::equals;
        NetworkRegistry.newSimpleChannel(new ResourceLocation(ID, FurniturePacks.FOLDER), () -> version, accepted, accepted);
    }
}
