package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.expedition.Expeditions;
import net.dungeonz.block.entity.DungeonPortalEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DungeonPortalEntity.class)
public abstract class DungeonzPortalEntityMixin {

    @Inject(method = "finishDungeon", at = @At("TAIL"))
    private void mms$finishExpedition(
        ServerLevel level,
        BlockPos bossPos,
        CallbackInfo ci
    ) {
        Expeditions.finish(
            level,
            ((DungeonPortalEntity) (Object) this).getBlockPos()
        );
    }
}
