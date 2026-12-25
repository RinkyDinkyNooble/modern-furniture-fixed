package com.rinkynooble.modernfurniturefixed.pack;

import com.google.gson.JsonElement;
import com.rinkynooble.modernfurniturefixed.MffConfig;
import com.rinkynooble.modernfurniturefixed.compile.Material;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * Each texture's material as a LabPBR map ({@code <texture>_s.png}), made when a shader pack asks for it. The maps aren't
 * listed: Minecraft would take them for textures of blocks.
 */
final class MaterialPack extends GeneratedPack {
    private static final String TEXTURES = "textures/";
    private static final String MAP = "_s.png";

    private final FurniturePacks packs;

    MaterialPack(String id, FurniturePacks packs) {
        super(id, Map::of);
        this.packs = packs;
    }

    @Nullable
    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        String path = location.getPath();
        if (type != PackType.CLIENT_RESOURCES || !path.startsWith(TEXTURES) || !path.endsWith(MAP) || !MffConfig.shaderMaterials()) {
            return null;
        }
        ResourceLocation texture = new ResourceLocation(location.getNamespace(), path.substring(TEXTURES.length(), path.length() - MAP.length()));
        JsonElement material = this.packs.materials().get(texture.toString());
        return material != null ? () -> new ByteArrayInputStream(this.map(texture, Material.of(material))) : null;
    }

    private byte[] map(ResourceLocation texture, Material material) throws IOException {
        Path file = material.mixed() ? this.packs.texture(texture) : null;
        return file != null ? TextureReader.map(file, material) : material.map();
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        Set<String> out = new HashSet<>();
        if (type == PackType.CLIENT_RESOURCES) {
            this.packs.materials().keySet().forEach(texture -> out.add(texture.substring(0, texture.indexOf(':'))));
        }
        return out;
    }
}
