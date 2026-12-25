package com.rinkynooble.modernfurniturefixed;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

/**
 * Server settings, saved per world in {@code serverconfig/mdm-server.toml}, and client settings in
 * {@code config/mdm-client.toml}.
 */
public final class MffConfig {
    private static final Map<ResourceLocation, ForgeConfigSpec.IntValue> STORAGE_ROWS = new HashMap<>();
    private static ForgeConfigSpec server;
    private static ForgeConfigSpec client;
    private static ForgeConfigSpec.BooleanValue breakWholePiece;
    private static ForgeConfigSpec.BooleanValue furnitureSounds;
    private static ForgeConfigSpec.BooleanValue shaderMaterials;

    private MffConfig() {
    }

    /** Makes the settings, one storage size for each piece of furniture that has storage. */
    static void register(Iterable<Furniture> furniture) {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        breakWholePiece = builder
                .comment(
                        "Breaking any part of furniture that fills more than one block breaks the whole piece.",
                        "When false, each part breaks on its own, and only the main part drops the item.")
                .define("breakWholePiece", true);
        builder.comment(
                "Storage size of each piece of furniture with storage, in rows of 9 slots (1 to 6).",
                "When a size is lowered, items in slots that no longer exist drop on the ground the next time the block loads.",
                "Furniture from packs is listed by its whole id.")
                .push("storageRows");
        for (Furniture piece : furniture) {
            if (piece.storage != null) {
                String name = piece.id.getNamespace().equals(ModernFurniture.ID) ? piece.id.getPath() : piece.id.toString();
                STORAGE_ROWS.put(piece.id, builder.defineInRange(List.of(name), piece.storage.rows(), 1, 6));
            }
        }
        builder.pop();
        server = builder.build();

        builder = new ForgeConfigSpec.Builder();
        furnitureSounds = builder
                .comment("Plays a sound when furniture storage opens and closes.")
                .define("furnitureSounds", true);
        shaderMaterials = builder
                .comment(
                        "Gives shader packs a material for each part of the furniture (metal legs, glass tops, lamps that glow),",
                        "as LabPBR maps. Costs video memory, and only while a shader pack that reads them is on.",
                        "Reload the resources (F3 + T) after a change.")
                .define("shaderMaterials", true);
        client = builder.build();
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, server);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, client);
    }

    public static boolean breakWholePiece() {
        return !server.isLoaded() || breakWholePiece.get();
    }

    public static int storageRows(Furniture furniture) {
        return server.isLoaded() && STORAGE_ROWS.containsKey(furniture.id) ? STORAGE_ROWS.get(furniture.id).get() : furniture.storage.rows();
    }

    public static boolean furnitureSounds() {
        return !client.isLoaded() || furnitureSounds.get();
    }

    public static boolean shaderMaterials() {
        return !client.isLoaded() || shaderMaterials.get();
    }
}
