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
    public static final int SANCTUARY_BOTTOM = 81;
    public static final int PERICULUM_TOP = -1;

    private DungeonDimension() {
    }

    public static void register() {
        DungeonBlocks.register();
        PericulumRules.register();
        RegionNotices.register();
        DepthGear.register();
        DragonDepth.register();
        MutantBuffs.register();
        DungeonBosses.register();
        ForcedArrivals.register();
        DeepGate.register();
        NearSpawns.register();
        DungeonGeneration.register();
        SanctuaryStash.register();
        SanctuaryRestock.register();
        DeepEntities.register();
        DeepRebuild.register();
        DddEntranceTunnel.register();
        PericulumLabyrinth.register();
        LabyrinthStairs.register();
        CavernDisc.register();
        CavernTunnels.register();
        CavernGrid.register();
        LabyrinthSites.register();
        LabyrinthMask.register();
        LabyrinthPlacement.register();
        NetherInfectionCore.register();
        HostOres.register();
        GlowVines.register();
        OreCensus.register();
    }

    public static boolean isDungeon(Level level) {
        return level.dimension().equals(LEVEL);
    }

    public static boolean isDungeon(BiomeSource source) {
        return source.possibleBiomes()
            .stream()
            .anyMatch(biome -> biome.is(CAVES));
    }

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
