package info.mudbourn.mmsdungeons.mixin.features;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChunkMap.class)
public interface ChunkMapAccessor {

    @Invoker("getVisibleChunkIfPresent")
    ChunkHolder mmsDungeons$visibleChunk(long pos);

    @Accessor("pendingUnloads")
    Long2ObjectLinkedOpenHashMap<ChunkHolder> mmsDungeons$pendingUnloads();

    @Accessor("entityMap")
    Int2ObjectMap<Object> mmsDungeons$entityMap();
}
