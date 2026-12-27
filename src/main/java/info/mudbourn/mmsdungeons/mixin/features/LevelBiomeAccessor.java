package info.mudbourn.mmsdungeons.mixin.features;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Level.class)
public interface LevelBiomeAccessor {

    @Mutable
    @Accessor("biomeManager")
    void mmsDungeons$setBiomeManager(BiomeManager biomeManager);
}
