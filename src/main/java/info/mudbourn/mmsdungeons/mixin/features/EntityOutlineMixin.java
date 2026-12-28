package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.client.PartyOutlines;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityOutlineMixin {

    @Shadow
    private int id;

    @Unique
    private boolean mmsDungeons$outlined(Entity self) {
        return id != Entity.INVALID_ENTITY_ID && self.level().isClientSide() && PartyOutlines.outlined(self);
    }

    @Inject(
        method = "isCurrentlyGlowing",
        at = @At("RETURN"),
        cancellable = true
    )
    private void mmsDungeons$partyGlow(CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;

        if (!cir.getReturnValue() && mmsDungeons$outlined(self)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(
        method = "getTeamColor",
        at = @At("RETURN"),
        cancellable = true
    )
    private void mmsDungeons$partyColor(CallbackInfoReturnable<Integer> cir) {
        Entity self = (Entity) (Object) this;

        if (cir.getReturnValue() == 0xFFFFFF && mmsDungeons$outlined(self)) {
            cir.setReturnValue(PartyOutlines.color(self));
        }
    }
}
