package info.mudbourn.mmsdungeons.mixin.features;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public interface TrackedEntityAccessor {

    @Invoker("updatePlayers")
    void mmsDungeons$updatePlayers(List<ServerPlayer> players);
}
