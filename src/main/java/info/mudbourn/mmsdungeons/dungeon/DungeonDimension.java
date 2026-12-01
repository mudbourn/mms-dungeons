package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.dungeon.rigs.RigBacking;
import info.mudbourn.mmsdungeons.dungeon.rigs.RigBuilder;
import info.mudbourn.mmsdungeons.dungeon.rigs.RigCatalog;
import info.mudbourn.mmsdungeons.dungeon.rigs.RigCommands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class DungeonDimension {

    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, MmsDungeons.id("dungeon"));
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
        LabyrinthCorridor.register();
        LabyrinthRigPiece.register();
        RigCatalog.register();
        RigBacking.register();
        CavernDisc.register();
        CavernTunnels.register();
        CavernGrid.register();
        LabyrinthSites.register();
        LabyrinthMask.register();
        LabyrinthPlacement.register();
        RigCommands.register();
        RigBuilder.register();
        NetherInfectionCore.register();
        HostOres.register();
    }

    public static boolean isDungeon(Level level) {
        return level.dimension().equals(LEVEL);
    }

    // Whether a position is in the Periculum Region, the dungeon below Y 0.
    public static boolean isPericulum(Level level, BlockPos pos) {
        return isDungeon(level) && pos.getY() <= PERICULUM_TOP;
    }

    // Whether a position is in the Sanctuary, the dungeon's safe top band.
    public static boolean isSanctuary(Level level, BlockPos pos) {
        return isDungeon(level) && pos.getY() >= SANCTUARY_BOTTOM;
    }

    // Whether a position is in the Deep, between the Sanctuary and the Periculum.
    public static boolean isDeep(Level level, BlockPos pos) {
        return isDungeon(level) && pos.getY() < SANCTUARY_BOTTOM && pos.getY() > PERICULUM_TOP;
    }
}
