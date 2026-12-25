package com.rinkynooble.modernfurniturefixed;

import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.util.StringRepresentable;

/**
 * Which block space of a piece of furniture a block is, as seen by someone looking at the furniture's front: left is x + 1
 * and back z + 1 on a piece that faces north. WHOLE is a piece that isn't split: it draws the full model from one block.
 */
public enum SplitPart implements StringRepresentable {
    WHOLE(0, 0, 0),
    MAIN(0, 0, 0),
    LEFT(1, 0, 0),
    RIGHT(-1, 0, 0),
    FRONT(0, 0, -1),
    FRONT_LEFT(1, 0, -1),
    FRONT_RIGHT(-1, 0, -1),
    BACK(0, 0, 1),
    BACK_LEFT(1, 0, 1),
    BACK_RIGHT(-1, 0, 1),
    FRONT2(0, 0, -2),
    FRONT2_LEFT(1, 0, -2),
    FRONT2_RIGHT(-1, 0, -2),
    BACK2(0, 0, 2),
    BACK2_LEFT(1, 0, 2),
    BACK2_RIGHT(-1, 0, 2),
    TOP(0, 1, 0),
    TOP_LEFT(1, 1, 0),
    TOP_RIGHT(-1, 1, 0),
    TOP_FRONT(0, 1, -1),
    TOP_FRONT_LEFT(1, 1, -1),
    TOP_FRONT_RIGHT(-1, 1, -1),
    TOP_BACK(0, 1, 1),
    TOP_BACK_LEFT(1, 1, 1),
    TOP_BACK_RIGHT(-1, 1, 1),
    TOP_FRONT2(0, 1, -2),
    TOP_FRONT2_LEFT(1, 1, -2),
    TOP_FRONT2_RIGHT(-1, 1, -2),
    TOP_BACK2(0, 1, 2),
    TOP_BACK2_LEFT(1, 1, 2),
    TOP_BACK2_RIGHT(-1, 1, 2),
    BOTTOM(0, -1, 0),
    BOTTOM_LEFT(1, -1, 0),
    BOTTOM_RIGHT(-1, -1, 0),
    BOTTOM_FRONT(0, -1, -1),
    BOTTOM_FRONT_LEFT(1, -1, -1),
    BOTTOM_FRONT_RIGHT(-1, -1, -1),
    BOTTOM_BACK(0, -1, 1),
    BOTTOM_BACK_LEFT(1, -1, 1),
    BOTTOM_BACK_RIGHT(-1, -1, 1),
    BOTTOM_FRONT2(0, -1, -2),
    BOTTOM_FRONT2_LEFT(1, -1, -2),
    BOTTOM_FRONT2_RIGHT(-1, -1, -2),
    BOTTOM_BACK2(0, -1, 2),
    BOTTOM_BACK2_LEFT(1, -1, 2),
    BOTTOM_BACK2_RIGHT(-1, -1, 2),
    TOP2(0, 2, 0),
    TOP2_LEFT(1, 2, 0),
    TOP2_RIGHT(-1, 2, 0),
    TOP2_FRONT(0, 2, -1),
    TOP2_FRONT_LEFT(1, 2, -1),
    TOP2_FRONT_RIGHT(-1, 2, -1),
    TOP2_BACK(0, 2, 1),
    TOP2_BACK_LEFT(1, 2, 1),
    TOP2_BACK_RIGHT(-1, 2, 1),
    TOP2_FRONT2(0, 2, -2),
    TOP2_FRONT2_LEFT(1, 2, -2),
    TOP2_FRONT2_RIGHT(-1, 2, -2),
    TOP2_BACK2(0, 2, 2),
    TOP2_BACK2_LEFT(1, 2, 2),
    TOP2_BACK2_RIGHT(-1, 2, 2),
    BOTTOM2(0, -2, 0),
    BOTTOM2_LEFT(1, -2, 0),
    BOTTOM2_RIGHT(-1, -2, 0),
    BOTTOM2_FRONT(0, -2, -1),
    BOTTOM2_FRONT_LEFT(1, -2, -1),
    BOTTOM2_FRONT_RIGHT(-1, -2, -1),
    BOTTOM2_BACK(0, -2, 1),
    BOTTOM2_BACK_LEFT(1, -2, 1),
    BOTTOM2_BACK_RIGHT(-1, -2, 1),
    BOTTOM2_FRONT2(0, -2, -2),
    BOTTOM2_FRONT2_LEFT(1, -2, -2),
    BOTTOM2_FRONT2_RIGHT(-1, -2, -2),
    BOTTOM2_BACK2(0, -2, 2),
    BOTTOM2_BACK2_LEFT(1, -2, 2),
    BOTTOM2_BACK2_RIGHT(-1, -2, 2);

    public final int x;
    public final int y;
    public final int z;
    private final String name = this.name().toLowerCase(Locale.ROOT);

    SplitPart(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }

    @Nullable
    public static SplitPart at(int x, int y, int z) {
        for (SplitPart part : values()) {
            if (part != WHOLE && part.x == x && part.y == y && part.z == z) {
                return part;
            }
        }
        return null;
    }

    public static SplitPart byName(String name) {
        for (SplitPart part : values()) {
            if (part.name.equals(name)) {
                return part;
            }
        }
        throw new IllegalArgumentException("Unknown furniture part: " + name);
    }
}
