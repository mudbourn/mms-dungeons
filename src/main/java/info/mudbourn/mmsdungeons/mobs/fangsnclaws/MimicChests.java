package info.mudbourn.mmsdungeons.mobs.fangsnclaws;

import info.mudbourn.mmsdungeons.mobs.fangsnclaws.entity.Mimic;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;

public final class MimicChests {

    private MimicChests() {
    }

    public static Mimic replace(
        ServerLevel level,
        BlockPos pos
    ) {
        Mimic mimic = FangsNClawsMobs.MIMIC.create(
            level,
            EntitySpawnReason.STRUCTURE
        );

        if (mimic == null) {
            return null;
        }

        mimic.snapTo(
            pos.getX() + 0.5,
            pos.getY(),
            pos.getZ() + 0.5,
            0.0f,
            0.0f
        );

        mimic.consumeChest(pos);

        level.addFreshEntity(mimic);

        return mimic;
    }
}
