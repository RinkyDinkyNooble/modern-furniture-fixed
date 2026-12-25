package com.rinkynooble.modernfurniturefixed;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.rinkynooble.modernfurniturefixed.compile.FurnitureDefinition;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import javax.annotation.Nullable;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One piece of furniture as the game uses it: its definition, and what the compiler worked out from its models, a hitbox
 * for every block state and, for furniture split into parts, where each part sits.
 */
public final class Furniture {
    /** The way through a block for a mob: its middle, above a carpet, below a ceiling lamp and clear of what is on a wall. */
    private static final VoxelShape WAY = Shapes.box(5.5 / 16, 3.0 / 16, 5.5 / 16, 10.5 / 16, 15.0 / 16, 10.5 / 16);

    public final ResourceLocation id;
    public final FurnitureDefinition definition;
    /** The part property, or null if the furniture isn't split. Its first value, WHOLE, is the default. */
    @Nullable
    public final EnumProperty<SplitPart> part;
    /** The surface the furniture is on, or null if it is drawn the same on each. */
    @Nullable
    public final EnumProperty<AttachFace> face;
    @Nullable
    public final Storage storage;
    private final Map<String, Look> looks = new HashMap<>();

    /** The hitbox of a block state, where its part sits relative to the main one, and whether mobs may walk through it. */
    public record Look(VoxelShape shape, @Nullable Vec3i offset, boolean walkable) {
    }

    /**
     * The parts that open the storage (the first one holds the items), and the sides it opens from, or every side if none
     * are listed.
     */
    public record Storage(int rows, List<SplitPart> parts, List<String> faces) {
    }

    /** {@code looks} holds the shapes made so far, by their boxes, so furniture with the same hitbox shares one. */
    public Furniture(FurnitureDefinition definition, JsonObject data, Map<JsonArray, Look> looks) {
        this.id = new ResourceLocation(definition.namespace, definition.id);
        this.definition = definition;
        for (Map.Entry<String, JsonElement> entry : data.getAsJsonObject("variants").entrySet()) {
            JsonObject variant = entry.getValue().getAsJsonObject();
            Look look = looks.computeIfAbsent(variant.getAsJsonArray("shape"), boxes -> {
                VoxelShape shape = BoxShape.of(boxes);
                return new Look(shape, null, !Shapes.joinIsNotEmpty(shape, WAY, BooleanOp.AND));
            });
            JsonArray o = variant.getAsJsonArray("offset");
            if (o != null || definition.passable && !look.walkable()) {
                look = new Look(look.shape(), o != null ? new Vec3i(o.get(0).getAsInt(), o.get(1).getAsInt(), o.get(2).getAsInt()) : null,
                        definition.passable || look.walkable());
            }
            this.looks.put(sorted(entry.getKey()), look);
        }
        this.part = data.has("parts") ? EnumProperty.create("part", SplitPart.class, parts(data, true)) : null;
        this.face = definition.mounts.size() > 1 ? EnumProperty.create("face", AttachFace.class,
                definition.mounts.keySet().stream().map(name -> AttachFace.valueOf(name.toUpperCase(Locale.ROOT))).toList()) : null;
        if (data.has("storage")) {
            JsonObject json = data.getAsJsonObject("storage");
            List<String> faces = new ArrayList<>();
            if (json.has("faces")) {
                json.getAsJsonArray("faces").forEach(face -> faces.add(face.getAsString()));
            }
            this.storage = new Storage(json.get("rows").getAsInt(), json.has("parts") ? parts(json, false) : List.of(), List.copyOf(faces));
        } else {
            this.storage = null;
        }
    }

    private static List<SplitPart> parts(JsonObject json, boolean whole) {
        List<SplitPart> parts = new ArrayList<>();
        if (whole) {
            parts.add(SplitPart.WHOLE);
        }
        json.getAsJsonArray("parts").forEach(part -> parts.add(SplitPart.byName(part.getAsString())));
        return parts;
    }

    /** The look of a block state; a state the furniture doesn't have (waterlogging aside) is a full cube. */
    public Look look(BlockState state) {
        TreeMap<String, String> pairs = new TreeMap<>();
        for (Property<?> property : state.getProperties()) {
            if (property != BlockStateProperties.WATERLOGGED) {
                pairs.put(property.getName(), value(state, property));
            }
        }
        StringBuilder key = new StringBuilder();
        pairs.forEach((name, value) -> key.append(key.isEmpty() ? "" : ",").append(name).append('=').append(value));
        Look look = this.looks.get(key.toString());
        return look != null ? look : new Look(Shapes.block(), null, false);
    }

    private static String sorted(String state) {
        String[] pairs = state.split(",");
        Arrays.sort(pairs);
        return String.join(",", pairs);
    }

    private static <T extends Comparable<T>> String value(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }
}
