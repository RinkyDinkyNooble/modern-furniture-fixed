package com.rinkynooble.modernfurniturefixed.pack;

import com.google.common.base.Suppliers;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * The files the compiler makes for furniture from packs, kept in memory: blockstates, models, names, loot tables, recipes and
 * tags. They are made when the first one is asked for: Minecraft also opens a pack only to look for its icon.
 */
class GeneratedPack extends AbstractPackResources {
    static final int RESOURCE_FORMAT = SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES);
    static final int DATA_FORMAT = SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private final Supplier<Map<String, JsonObject>> files;

    GeneratedPack(String id, Supplier<Map<String, JsonObject>> files) {
        super(id, true);
        this.files = Suppliers.memoize(files::get);
    }

    private static IoSupplier<InputStream> supplier(JsonObject json) {
        return () -> new ByteArrayInputStream(GSON.toJson(json).getBytes(StandardCharsets.UTF_8));
    }

    @Nullable
    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        return null;
    }

    @Nullable
    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        JsonObject json = this.files.get().get(type.getDirectory() + "/" + location.getNamespace() + "/" + location.getPath());
        return json != null ? supplier(json) : null;
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        String root = type.getDirectory() + "/" + namespace + "/";
        this.files.get().forEach((file, json) -> {
            ResourceLocation at = file.startsWith(root + path + "/") ? ResourceLocation.tryBuild(namespace, file.substring(root.length())) : null;
            if (at != null) {
                output.accept(at, supplier(json));
            }
        });
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        Set<String> out = new HashSet<>();
        for (String path : this.files.get().keySet()) {
            String[] parts = path.split("/", 3);
            if (parts[0].equals(type.getDirectory())) {
                out.add(parts[1]);
            }
        }
        return out;
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T> T getMetadataSection(MetadataSectionSerializer<T> section) {
        return section.getMetadataSectionName().equals("pack") ? (T) new PackMetadataSection(Component.literal("Modern Furniture"), RESOURCE_FORMAT) : null;
    }

    @Override
    public void close() {
    }
}
