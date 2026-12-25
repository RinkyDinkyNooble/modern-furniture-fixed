package com.rinkynooble.modernfurniturefixed.compile;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;
import javax.annotation.Nullable;

/**
 * What a texture is made of, for shader packs that read LabPBR maps. The first names and their values are Shaders
 * Companion's material classes; the rest are what furniture is made of besides, and {@code glow} gives light off.
 */
public final class Material {
    /** Smoothness, reflectance (0 to 229, or 230 to 255 for metals), porosity or light shining through, and glow (0 to 254). */
    private static final Map<String, int[]> NAMED = new LinkedHashMap<>();
    private static final Set<String> FIELDS = Set.of("like", "smoothness", "reflectance", "porosity", "glow");

    static {
        add("glass", 255, 10, 0, 0);
        add("ice", 235, 5, 0, 0);
        add("gel", 190, 5, 0, 0);
        add("polished", 120, 10, 0, 0);
        add("glazed", 200, 10, 0, 0);
        add("concrete", 90, 10, 0, 0);
        add("obsidian", 215, 10, 0, 0);
        add("gem", 220, 43, 0, 0);
        add("iron", 180, 230, 0, 0);
        add("gold", 200, 231, 0, 0);
        add("aluminum", 170, 232, 0, 0);
        add("chrome", 210, 233, 0, 0);
        add("copper", 165, 234, 0, 0);
        add("exposed_copper", 120, 234, 0, 0);
        add("silver", 190, 237, 0, 0);
        add("metal", 140, 255, 0, 0);
        add("dark_metal", 150, 255, 0, 0);
        add("paint", 170, 10, 0, 0);
        add("wood", 70, 9, 16, 0);
        add("varnish", 125, 10, 0, 0);
        add("plastic", 120, 10, 0, 0);
        add("leather", 105, 10, 8, 0);
        add("cloth", 20, 8, 48, 0);
        add("paper", 30, 9, 40, 0);
        add("plant", 60, 9, 140, 0);
        add("mirror", 250, 237, 0, 0);
        add("screen", 200, 10, 0, 90);
        add("glow", 100, 10, 0, 254);
    }

    private final int[] dark;
    @Nullable
    private final int[] bright;
    private final double at;

    private Material(int[] dark, @Nullable int[] bright, double at) {
        this.dark = dark;
        this.bright = bright;
        this.at = at;
    }

    /** How bright a texture's pixel is, from 0 to 1. */
    public interface Brightness {
        double at(int x, int y);
    }

    private static void add(String name, int... values) {
        NAMED.put(name, values);
    }

    /**
     * A material's name; or an object, {@code like} a name with its own smoothness, reflectance, porosity or glow; or two
     * materials on one texture, {@code dark} and {@code bright}, for the pixels under and over a brightness, {@code at}.
     */
    public static Material of(JsonElement json) {
        if (json.isJsonObject() && (json.getAsJsonObject().has("bright") || json.getAsJsonObject().has("dark"))) {
            JsonObject both = json.getAsJsonObject();
            return new Material(values(both.get("dark")), values(both.get("bright")), both.has("at") ? both.get("at").getAsDouble() : 0.5);
        }
        return new Material(values(json), null, 0);
    }

    private static int[] values(@Nullable JsonElement json) {
        if (json == null || json.isJsonArray() || json.isJsonNull()) {
            throw new IllegalArgumentException("a material is a name, or an object with \"like\", \"smoothness\", \"reflectance\", \"porosity\" or \"glow\";"
                    + " two on one texture are \"dark\" and \"bright\"");
        }
        if (!json.isJsonObject()) {
            int[] values = NAMED.get(json.getAsString());
            if (values == null) {
                throw new IllegalArgumentException("no material is called \"" + json.getAsString() + "\", only " + String.join(", ", NAMED.keySet()));
            }
            return values;
        }
        JsonObject own = json.getAsJsonObject();
        for (String field : own.keySet()) {
            if (!FIELDS.contains(field) && !field.startsWith("_")) {
                throw new IllegalArgumentException("a material has no \"" + field + "\"");
            }
        }
        int[] values = own.has("like") ? values(own.get("like")).clone() : new int[4];
        String[] names = {"smoothness", "reflectance", "porosity", "glow"};
        for (int i = 0; i < 4; i++) {
            if (own.has(names[i])) {
                values[i] = Math.max(0, Math.min(i == 3 ? 254 : 255, own.get(names[i]).getAsInt()));
            }
        }
        return values;
    }

    /** True if the map depends on the texture's pixels. */
    public boolean mixed() {
        return this.bright != null;
    }

    /** The map of one material: the same everywhere, so a small one does for a texture of any size. */
    public byte[] map() {
        return this.map(16, 16, (x, y) -> 0);
    }

    /** The material as a LabPBR specular map, a PNG. {@code brightness} gives the texture's pixels, from 0 to 1. */
    public byte[] map(int width, int height, Brightness brightness) {
        try {
            ByteArrayOutputStream rows = new ByteArrayOutputStream();
            try (DeflaterOutputStream packed = new DeflaterOutputStream(rows)) {
                for (int y = 0; y < height; y++) {
                    packed.write(0);
                    for (int x = 0; x < width; x++) {
                        int[] v = this.bright != null && brightness.at(x, y) >= this.at ? this.bright : this.dark;
                        packed.write(new byte[] {(byte) v[0], (byte) v[1], (byte) v[2], (byte) (v[3] == 0 ? 255 : v[3])});
                    }
                }
            }
            ByteArrayOutputStream header = new ByteArrayOutputStream();
            DataOutputStream fields = new DataOutputStream(header);
            fields.writeInt(width);
            fields.writeInt(height);
            fields.write(new byte[] {8, 6, 0, 0, 0});
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(png);
            out.write(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
            chunk(out, "IHDR", header.toByteArray());
            chunk(out, "IDAT", rows.toByteArray());
            chunk(out, "IEND", new byte[0]);
            return png.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void chunk(DataOutputStream out, String name, byte[] data) throws IOException {
        byte[] type = name.getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(type);
        crc.update(data);
        out.writeInt(data.length);
        out.write(type);
        out.write(data);
        out.writeInt((int) crc.getValue());
    }
}
