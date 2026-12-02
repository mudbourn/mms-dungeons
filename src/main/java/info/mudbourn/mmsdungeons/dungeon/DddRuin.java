package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.Codec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;
import org.jspecify.annotations.Nullable;

// The kinds of single-layer labyrinth dungeon: a template theme for the Deep and Sanctuary layers of a site. The Periculum pair is the PericulumLabyrinth structure.
public enum DddRuin {
    LABYRINTH("ddd_labyrinth", Theme.PLAINS, Level.DEEP),
    LABYRINTH_DESERT("ddd_labyrinth_desert", Theme.DESERT, Level.DEEP),
    LABYRINTH_FROZEN("ddd_labyrinth_frozen", Theme.FROZEN, Level.DEEP),
    LABYRINTH_SANCTUARY("ddd_labyrinth_sanctuary", Theme.PLAINS, Level.SANCTUARY),
    LABYRINTH_DESERT_SANCTUARY("ddd_labyrinth_desert_sanctuary", Theme.DESERT, Level.SANCTUARY),
    LABYRINTH_FROZEN_SANCTUARY("ddd_labyrinth_frozen_sanctuary", Theme.FROZEN, Level.SANCTUARY);

    // The four layers stacked in a site, top to bottom, each with its build band, the solid rock it owns, tunnel count, loot and the heights its biomes are read at.
    public enum Level implements StringRepresentable {
        SANCTUARY("sanctuary", 89, 142, 89, 142, 4, true, 115, new int[] {95, 115, 135}),
        DEEP("deep", 8, 73, 8, 73, 4, false, 40, new int[] {15, 40, 65}),
        // The upper Periculum layer owns the 6 rows of divider rock under its band.
        PERICULUM_UPPER("periculum_upper", -57, -8, -63, -8, 6, true, -35, new int[] {-50, -20}),
        PERICULUM_LOWER("periculum_lower", -113, -64, -113, -58, 6, true, -90, new int[] {-100, -75});

        public static final Codec<Level> CODEC = StringRepresentable.fromEnum(Level::values);

        private static final Level[] ALL = values();

        private final String name;
        private final int minY;
        private final int maxY;
        private final int solidMinY;
        private final int solidMaxY;
        private final int maxTunnels;
        private final boolean richLoot;
        private final int sampleY;
        private final int[] checkHeights;

        Level(String name, int minY, int maxY, int solidMinY, int solidMaxY, int maxTunnels, boolean richLoot, int sampleY, int[] checkHeights) {
            this.name = name;
            this.minY = minY;
            this.maxY = maxY;
            this.solidMinY = solidMinY;
            this.solidMaxY = solidMaxY;
            this.maxTunnels = maxTunnels;
            this.richLoot = richLoot;
            this.sampleY = sampleY;
            this.checkHeights = checkHeights;
        }

        // Whether a height is in this layer's solid rock, which for the two Periculum layers both reach into the divider between them.
        public boolean holds(int y) {
            return y >= solidMinY && y <= solidMaxY;
        }

        public int minY() {
            return minY;
        }

        public int maxY() {
            return maxY;
        }

        // The lowest and highest rows of the layer's solid rock, its band plus any divider it owns.
        public int solidMinY() {
            return solidMinY;
        }

        public int solidMaxY() {
            return solidMaxY;
        }

        public int maxTunnels() {
            return maxTunnels;
        }

        public boolean richLoot() {
            return richLoot;
        }

        // The height a layer's preferred palette biome is read at.
        public int sampleY() {
            return sampleY;
        }

        // The heights a layer is checked for Alex's Caves biomes at.
        public int[] checkHeights() {
            return checkHeights;
        }

        // The layer directly over this one, or null for the Sanctuary.
        public @Nullable Level above() {
            return ordinal() == 0 ? null : ALL[ordinal() - 1];
        }

        // The layer built together with this one in a single structure, or null.
        public @Nullable Level pairedBelow() {
            return this == PERICULUM_UPPER ? PERICULUM_LOWER : null;
        }

        public boolean periculum() {
            return this == PERICULUM_UPPER || this == PERICULUM_LOWER;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    // Which family of Deadly Deadly Dungeon templates a labyrinth is built from.
    public enum Theme {
        PLAINS,
        DESERT,
        FROZEN
    }

    private final Identifier structure;
    private final Theme theme;
    private final Level level;

    DddRuin(String structure, Theme theme, Level level) {
        this.structure = MmsDungeons.id(structure);
        this.theme = theme;
        this.level = level;
    }

    public Theme theme() {
        return theme;
    }

    public Level level() {
        return level;
    }

    public static @Nullable DddRuin of(Identifier structure) {
        for (DddRuin ruin : values()) {
            if (ruin.structure.equals(structure)) {
                return ruin;
            }
        }
        return null;
    }
}
