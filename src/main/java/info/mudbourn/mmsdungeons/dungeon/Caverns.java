package info.mudbourn.mmsdungeons.dungeon;

import com.github.alexmodguy.alexscaves.server.level.structure.AbstractCaveGenerationStructure;
import com.github.alexmodguy.alexscaves.server.level.structure.AcidPitStructure;
import com.github.alexmodguy.alexscaves.server.level.structure.DinoBowlStructure;
import com.github.alexmodguy.alexscaves.server.level.structure.FerrocaveStructure;
import com.github.alexmodguy.alexscaves.server.level.structure.ForlornCanyonStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.BiomeSource;

public final class Caverns {

    public static final int VOLCANO_RISE = 41;
    public static final int FORLORN_DROP = 38;
    public static final int CANDY_DROP = 30;
    public static final int ACID_RISE = 20;

    private static final int DEEP_RISE = 32;
    private static final int ACID_PIT_RISE = 30;
    private static final int NOWHERE = -1;

    private static final ThreadLocal<Boolean> PLACING = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Integer> HOME = ThreadLocal.withInitial(() -> NOWHERE);

    private Caverns() {
    }

    // Centers //

        public static int center(
            AbstractCaveGenerationStructure structure,
            BiomeSource biomes,
            int y
        ) {
            if (!DungeonDimension.isDungeon(biomes)) {
                return y;
            }

            return switch (structure) {
                case DinoBowlStructure bowl -> y + DEEP_RISE;
                case FerrocaveStructure cave -> y + DEEP_RISE;
                case AcidPitStructure pit -> y + ACID_PIT_RISE;
                case ForlornCanyonStructure canyon -> y - FORLORN_DROP;
                default -> y;
            };
        }

    // END //

    // Placement //

        public static void placing(boolean dungeon) {
            PLACING.set(dungeon);
        }

        public static boolean placing() {
            return PLACING.get();
        }

        public static void enter(int centerY) {
            HOME.set(PLACING.get() ? DungeonDimension.region(centerY) : NOWHERE);
        }

        public static void leave() {
            HOME.set(NOWHERE);
        }

        public static boolean blocks(BlockPos pos) {
            int home = HOME.get();

            return home != NOWHERE && (DungeonDimension.region(pos.getY()) != home || RegionFloor.blocksCarving(
                pos.getX(),
                pos.getY(),
                pos.getZ()
            ));
        }

    // END //
}
