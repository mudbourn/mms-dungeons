package info.mudbourn.mmsdungeons.mixin.features;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import info.mudbourn.mmsdungeons.client.expedition.MobPicture;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PictureInPictureRenderer.class)
public abstract class SilhouetteMixin {

    @ModifyExpressionValue(
        method = "blitTexture",
        at = @At(
            value = "CONSTANT",
            args = "intValue=-1"
        )
    )
    private int mmsDungeons$darken(
        int color,
        @Local(argsOnly = true) PictureInPictureRenderState state
    ) {
        return MobPicture.isSilhouette(state) ? MobPicture.SILHOUETTE_COLOR : color;
    }
}
