package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.MmsDungeons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;

public final class DungeonDimension {

    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, MmsDungeons.id("dungeon"));
    private static final ResourceKey<Biome> CAVES = ResourceKey.create(
        Registries.BIOME,
        MmsDungeons.id("dungeon_caves")
    );
    public static final int TOP = 151;
    public static final int SANCTUARY_BOTTOM = 72;
    public static final int PERICULUM_TOP = -9;
    public static final int MIDDLE_TOP = -89;
    public static final int LOWEST_TOP = -169;
    public static final int BOTTOM = -248;

    private DungeonDimension() {
    }

    public static void register() {
        DungeonBlocks.register();
        PericulumRules.register();
        RegionNotices.register();
        DepthGear.register();
        DepthBuffs.register();
        DragonDepth.register();
        MutantBuffs.register();
        DungeonBosses.register();
        ForcedArrivals.register();
        DeepGate.register();
        NearSpawns.register();
        DungeonGeneration.register();
        SanctuaryStash.register();
        DeepEntities.register();
        DeepRebuild.register();
        CavernDisc.register();
        CavernTunnels.register();
        CavernGrid.register();
        RegionFloor.register();
        RegionPasses.register();
        NearOnly.register();
        NetherInfectionCore.register();
        GatekeeperSpawner.register();
        HostOres.register();
        RubyOmen.register();
        GlowVines.register();
        OreCensus.register();
        PotTaking.register();
    }

    public static boolean isDungeon(Level level) {
        return level.dimension().equals(LEVEL);
    }

    public static boolean isDungeon(BiomeSource source) {
        return source.possibleBiomes()
            .stream()
            .anyMatch(biome -> biome.is(CAVES));
    }

    // Regions, counted from 0 for the Sanctuary down to 4 for the Ifrit Region //

        public static int region(int y) {
            if (y >= SANCTUARY_BOTTOM) {
                return 0;
            }

            if (y > PERICULUM_TOP) {
                return 1;
            }

            if (y > MIDDLE_TOP) {
                return 2;
            }

            return y > LOWEST_TOP ? 3 : 4;
        }

        static int regionTop(int region) {
            return switch (region) {
                case 0 -> TOP;
                case 1 -> SANCTUARY_BOTTOM - 1;
                case 2 -> PERICULUM_TOP;
                case 3 -> MIDDLE_TOP;
                default -> LOWEST_TOP;
            };
        }

        static int regionBottom(int region) {
            return region >= 4
                ? BOTTOM
                : regionTop(region + 1) + 1;
        }

    // END //

    public static boolean isPericulum(Level level, BlockPos pos) {
        return isDungeon(level) && pos.getY() <= PERICULUM_TOP;
    }

    public static boolean isSanctuary(Level level, BlockPos pos) {
        return isDungeon(level) && pos.getY() >= SANCTUARY_BOTTOM;
    }

    public static boolean isDeep(Level level, BlockPos pos) {
        return isDungeon(level) && pos.getY() < SANCTUARY_BOTTOM && pos.getY() > PERICULUM_TOP;
    }
}
