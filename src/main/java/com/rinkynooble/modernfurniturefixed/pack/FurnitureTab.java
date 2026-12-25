package com.rinkynooble.modernfurniturefixed.pack;

import com.google.gson.JsonObject;
import com.rinkynooble.modernfurniturefixed.compile.FurnitureFiles;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;

/** A creative tab of furniture, from a namespace's {@code _tabs.json}, or one holding all of it if there is none. */
public record FurnitureTab(String name, ResourceLocation icon, List<ResourceLocation> items) {
    /** This tab with another one's items too. */
    FurnitureTab with(FurnitureTab other) {
        Set<ResourceLocation> all = new LinkedHashSet<>(this.items);
        all.addAll(other.items);
        return new FurnitureTab(this.name, this.icon, List.copyOf(all));
    }

    /** {@code {"<id>": {"name": ..., "icon": ..., "items": [...]}}}; ids without a namespace are the file's own. */
    static Map<ResourceLocation, FurnitureTab> read(String namespace, JsonObject json, Consumer<String> problems) {
        Map<ResourceLocation, FurnitureTab> tabs = new LinkedHashMap<>();
        FurnitureFiles.fields(json).forEach((id, value) -> {
            try {
                JsonObject tab = value.getAsJsonObject();
                List<ResourceLocation> items = FurnitureFiles.items(tab).stream().map(item -> id(namespace, item)).toList();
                tabs.put(new ResourceLocation(namespace, id), new FurnitureTab(tab.has("name") ? tab.get("name").getAsString() : id,
                        tab.has("icon") ? id(namespace, tab.get("icon").getAsString()) : items.get(0), items));
            } catch (RuntimeException e) {
                problems.accept("the tab " + id + " is left out: " + e.getMessage());
            }
        });
        return tabs;
    }

    private static ResourceLocation id(String namespace, String name) {
        return name.contains(":") ? new ResourceLocation(name) : new ResourceLocation(namespace, name);
    }
}
