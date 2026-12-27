package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.client.ghost.GhostRendering;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class GhostRenderMixin {

    @Inject(
        method = "finalizeRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)V",
        at = @At("TAIL")
    )
    private void mmsDungeons$bareGhost(
        Entity entity,
        EntityRenderState state,
        CallbackInfo ci
    ) {
        if (!(entity instanceof Player)) {
            return;
        }

        GhostRendering.mark(
            entity,
            state,
            state.ageInTicks
        );

        if (!GhostRendering.isGhost(state)) {
            return;
        }

        state.nameTag = null;
        state.scoreText = null;
        state.shadowRadius = 0.0F;
        state.shadowPieces.clear();
        state.displayFireAnimation = false;
        state.outlineColor = EntityRenderState.NO_OUTLINE;

        if (state instanceof HumanoidRenderState humanoid) {
            humanoid.headEquipment = mmsDungeons$plain(humanoid.headEquipment);
            humanoid.chestEquipment = mmsDungeons$plain(humanoid.chestEquipment);
            humanoid.legsEquipment = mmsDungeons$plain(humanoid.legsEquipment);
            humanoid.feetEquipment = mmsDungeons$plain(humanoid.feetEquipment);
        }
    }

    private static ItemStack mmsDungeons$plain(ItemStack worn) {
        ItemStack plain = worn.copy();

        plain.remove(DataComponents.TRIM);

        plain.set(
            DataComponents.ENCHANTMENT_GLINT_OVERRIDE,
            false
        );

        return plain;
    }
}
