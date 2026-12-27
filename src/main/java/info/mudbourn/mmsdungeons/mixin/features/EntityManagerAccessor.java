package info.mudbourn.mmsdungeons.mixin.features;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.world.level.entity.EntityPersistentStorage;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PersistentEntitySectionManager.class)
public interface EntityManagerAccessor {

    @Accessor("permanentStorage")
    EntityPersistentStorage<?> mmsDungeons$permanentStorage();

    @Accessor("chunkLoadStatuses")
    Long2ObjectMap<?> mmsDungeons$chunkLoadStatuses();
}
