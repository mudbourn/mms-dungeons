package info.mudbourn.mmsdungeons.mixin.features;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Holder.Reference.class)
public interface HolderReferenceAccessor {

    @Accessor("owner")
    HolderOwner<?> mmsDungeons$owner();
}
