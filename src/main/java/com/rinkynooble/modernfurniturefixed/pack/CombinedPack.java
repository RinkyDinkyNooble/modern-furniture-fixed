package com.rinkynooble.modernfurniturefixed.pack;

import java.io.InputStream;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * Several packs as one, the most important first. Languages, sounds and tags of all of them are read, as Forge does with its
 * packs of mods ({@link #getChildren}). Forge's own class for that gives the first pack's file when it is asked for one, but
 * the last pack's when it lists a folder; here it is the first both times.
 */
final class CombinedPack extends GeneratedPack {
    private final List<PackResources> packs;

    CombinedPack(String id, List<PackResources> packs) {
        super(id, Map::of);
        this.packs = List.copyOf(packs);
    }

    @Override
    public Collection<PackResources> getChildren() {
        return this.packs;
    }

    @Nullable
    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        for (PackResources pack : this.packs) {
            IoSupplier<InputStream> file = pack.getResource(type, location);
            if (file != null) {
                return file;
            }
        }
        return null;
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        for (int i = this.packs.size() - 1; i >= 0; i--) {
            this.packs.get(i).listResources(type, namespace, path, output);
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        Set<String> out = new HashSet<>();
        this.packs.forEach(pack -> out.addAll(pack.getNamespaces(type)));
        return out;
    }

    @Override
    public void close() {
        this.packs.forEach(PackResources::close);
    }
}
