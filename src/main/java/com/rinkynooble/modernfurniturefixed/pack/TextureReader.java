package com.rinkynooble.modernfurniturefixed.pack;

import com.mojang.blaze3d.platform.NativeImage;
import com.rinkynooble.modernfurniturefixed.compile.Material;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Reads a texture's pixels to tell its materials apart. Client only. */
final class TextureReader {
    private TextureReader() {
    }

    static byte[] map(Path texture, Material material) throws IOException {
        try (InputStream in = Files.newInputStream(texture); NativeImage image = NativeImage.read(in)) {
            return material.map(image.getWidth(), image.getHeight(), (x, y) -> {
                int abgr = image.getPixelRGBA(x, y);
                return (0.2126 * (abgr & 255) + 0.7152 * (abgr >> 8 & 255) + 0.0722 * (abgr >> 16 & 255)) / 255;
            });
        }
    }
}
