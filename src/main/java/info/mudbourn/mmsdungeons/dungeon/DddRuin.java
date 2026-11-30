package info.mudbourn.mmsdungeons.dungeon;

import com.mojang.serialization.Codec;
import info.mudbourn.mmsdungeons.MmsDungeons;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;
import org.jspecify.annotations.Nullable;

// The kinds of labyrinth dungeon: a template theme for each of the four stacked layers of a site, with the Y band, tunnels and loot each uses.
public enum DddRuin {
    LABYRINTH("ddd_labyrinth", Theme.PLAINS, Level.DEEP),
    LABYRINTH_DESERT("ddd_labyrinth_desert", Theme.DESERT, Level.DEEP),
    LABYRINTH_FROZEN("ddd_labyrinth_frozen", Theme.FROZEN, Level.DEEP),
    LABYRINTH_PERICULUM("ddd_labyrinth_periculum", Theme.PLAINS, Level.UPPER_PERICULUM),
    LABYRINTH_DESERT_PERICULUM("ddd_labyrinth_desert_periculum", Theme.DESERT, Level.UPPER_PERICULUM),
    LABYRINTH_FROZEN_PERICULUM("ddd_labyrinth_frozen_periculum", Theme.FROZEN, Level.UPPER_PERICULUM),
    LABYRINTH_DEEP("ddd_labyrinth_deep", Theme.PLAINS, Level.LOWER_PERICULUM),
    LABYRINTH_DESERT_DEEP("ddd_labyrinth_desert_deep", Theme.DESERT, Level.LOWER_PERICULUM),
    LABYRINTH_FROZEN_DEEP("ddd_labyrinth_frozen_deep", Theme.FROZEN, Level.LOWER_PERICULUM),
    LABYRINTH_SANCTUARY("ddd_labyrinth_sanctuary", Theme.PLAINS, Level.SANCTUARY),
    LABYRINTH_DESERT_SANCTUARY("ddd_labyrinth_desert_sanctuary", Theme.DESERT, Level.SANCTUARY),
    LABYRINTH_FROZEN_SANCTUARY("ddd_labyrinth_frozen_sanctuary", Theme.FROZEN, Level.SANCTUARY);

    // The four layers stacked in a site, top to bottom, each with its Y band, tunnel count, loot and the heights its biomes are read at.
    public enum Level implements StringRepresentable {
        SANCTUARY("sanctuary", DungeonDimension.SANCTUARY_BOTTOM, 156, 4, true, 110, new int[] {90, 120, 150}),
        DEEP("deep", 0, DungeonDimension.SANCTUARY_BOTTOM - 1, 4, false, 30, new int[] {10, 30, 50, 70}),
        UPPER_PERICULUM("upper_periculum", -64, DungeonDimension.PERICULUM_TOP, 6, true, -40, new int[] {-60, -40, -20, -5}),
        LOWER_PERICULUM("lower_periculum", -128, -65, 6, true, -100, new int[] {-120, -100, -85, -70});

        public static final Codec<Level> CODEC = StringRepresentable.fromEnum(Level::values);

        private static final Level[] ALL = values();

        private final String name;
        private final int minY;
        private final int maxY;
        private final int maxTunnels;
        private final boolean richLoot;
        private final int sampleY;
        private final int[] checkHeights;

        Level(String name, int minY, int maxY, int maxTunnels, boolean richLoot, int sampleY, int[] checkHeights) {
            this.name = name;
            this.minY = minY;
            this.maxY = maxY;
            this.maxTunnels = maxTunnels;
            this.richLoot = richLoot;
            this.sampleY = sampleY;
            this.checkHeights = checkHeights;
        }

        // The layer whose band holds a height, or null above the Sanctuary's roof or below the floor.
        public static @Nullable Level at(int y) {
            for (Level level : ALL) {
                if (y >= level.minY && y <= level.maxY) {
                    return level;
                }
            }
            return null;
        }

        public int minY() {
            return minY;
        }

        public int maxY() {
            return maxY;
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

        // The layer directly under this one, or null for the lowest.
        public @Nullable Level below() {
            return ordinal() == ALL.length - 1 ? null : ALL[ordinal() + 1];
        }

        public boolean periculum() {
            return this == UPPER_PERICULUM || this == LOWER_PERICULUM;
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

    private static final int TUNNEL_LENGTH = 160;
    private static final ThreadLocal<DddRuin> PLACING = new ThreadLocal<>();
    private static final ThreadLocal<DddMaterial> PLACING_MATERIAL = new ThreadLocal<>();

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

    public int minY() {
        return level.minY();
    }

    public int maxY() {
        return level.maxY();
    }

    public int maxTunnels() {
        return level.maxTunnels();
    }

    public int maxTunnelLength() {
        return TUNNEL_LENGTH;
    }

    public boolean richLoot() {
        return level.richLoot();
    }

    public boolean periculum() {
        return level.periculum();
    }

    public boolean sanctuary() {
        return level == Level.SANCTUARY;
    }

    public static @Nullable DddRuin of(Identifier structure) {
        for (DddRuin ruin : values()) {
            if (ruin.structure.equals(structure)) {
                return ruin;
            }
        }
        return null;
    }

    // The ruin whose start is being placed on this thread, or null.
    public static @Nullable DddRuin placing() {
        return PLACING.get();
    }

    // The block set for the start being placed on this thread, or null.
    public static @Nullable DddMaterial placingMaterial() {
        return PLACING_MATERIAL.get();
    }

    public static void setPlacing(@Nullable DddRuin ruin, @Nullable DddMaterial material) {
        if (ruin == null) {
            PLACING.remove();
            PLACING_MATERIAL.remove();
        } else {
            PLACING.set(ruin);
            PLACING_MATERIAL.set(material);
        }
    }
}
