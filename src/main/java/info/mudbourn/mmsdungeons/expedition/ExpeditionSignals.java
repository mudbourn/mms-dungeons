package info.mudbourn.mmsdungeons.expedition;

import java.util.Comparator;
import java.util.List;
import net.dungeonz.block.entity.DungeonPortalEntity;
import net.dungeonz.dungeon.Dungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

public final class ExpeditionSignals {

    private ExpeditionSignals() {
    }

    public static @Nullable BlockPos bossPos(ServerPlayer player) {
        ExpeditionData.Run run = runOf(player);
        DungeonPortalEntity entity = run == null || run.finished
            ? null
            : Expeditions.entityOf(
                player.level().getServer(),
                run
            );

        if (entity == null || !entity.isDungeonStructureGenerated()) {
            return null;
        }

        BlockPos start = entity.getBossBlockPos();
        Dungeon dungeon = entity.getDungeon();

        if (dungeon == null) {
            return start;
        }

        ServerLevel level = player.level();

        return level.getEntities(
                dungeon.getBossEntityType(),
                boss -> boss.isAlive() && ExpeditionPlots.indexCovering(boss.blockPosition()) == run.plot
            )
            .stream()
            .map(Entity::blockPosition)
            .min(Comparator.comparingDouble(pos -> pos.distSqr(start)))
            .orElse(start);
    }

    public static List<BlockPos> wayOut(ServerPlayer player) {
        ExpeditionData.Run run = runOf(player);
        DungeonPortalEntity entity = run == null || !run.finished
            ? null
            : Expeditions.entityOf(
                player.level().getServer(),
                run
            );

        return entity == null ? List.of() : List.copyOf(entity.getExitPosList());
    }

    public static boolean inPlot(
        ServerPlayer player,
        BlockPos pos
    ) {
        ExpeditionData.Run run = runOf(player);

        return run != null && ExpeditionPlots.indexCovering(pos) == run.plot;
    }

    private static ExpeditionData.@Nullable Run runOf(ServerPlayer player) {
        ExpeditionData data = Expeditions.data();

        return data == null || player.level() != ExpeditionPlots.level(player.level().getServer())
            ? null
            : data.runOf(player.getUUID());
    }
}
