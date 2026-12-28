package info.mudbourn.mmsdungeons.mixin.features;

import net.dungeonz.dungeon.DungeonPlacementHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(DungeonPlacementHandler.class)
public interface DungeonPlacementHandlerInvoker {

    @Invoker("createMob")
    static Mob mmsDungeons$createMob(
        ServerLevel level,
        EntityType<?> type,
        CompoundTag tag
    ) {
        throw new AssertionError();
    }
}
