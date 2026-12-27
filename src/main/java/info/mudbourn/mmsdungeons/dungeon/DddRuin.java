package info.mudbourn.mmsdungeons.dungeon;

public final class DddRuin {

    public enum Level {
        SANCTUARY(true),
        DEEP(false),
        PERICULUM_UPPER(true),
        PERICULUM_LOWER(true);

        private final boolean richLoot;

        Level(boolean richLoot) {
            this.richLoot = richLoot;
        }

        public boolean richLoot() {
            return richLoot;
        }
    }

    public enum Theme {
        PLAINS,
        DESERT,
        FROZEN
    }

    private DddRuin() {
    }
}
