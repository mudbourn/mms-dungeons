package info.mudbourn.mmsdungeons.mixin.dungeon;

import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import info.mudbourn.mmsdungeons.dungeon.LooseVines;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Clears loose vines in dungeon chunks once features are placed.
@Mixin(ChunkGenerator.class)
public abstract class LooseVinesMixin {

    @Inject(method = "applyBiomeDecoration", at = @At("TAIL"))
    private void mmsDungeons$clearVines(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        if (level.getLevel().dimension().equals(DungeonDimension.LEVEL)) {
            LooseVines.clear(level, chunk);
        }
    }
}
