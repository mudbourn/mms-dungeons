package info.mudbourn.mmsdungeons.client.mobs.fangsnclaws;

import info.mudbourn.mmsdungeons.mobs.fangsnclaws.entity.EvilBat;
import info.mudbourn.mmsrendercommon.client.entity.GeoEntityRenderState;
import info.mudbourn.mmsrendercommon.client.entity.GeoEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;

public final class EvilBatRenderer extends GeoEntityRenderer<EvilBat> {

    public EvilBatRenderer(EntityRendererProvider.Context context, Identifier definition) {
        super(context, definition);
    }

    @Override
    public void extractRenderState(EvilBat bat, GeoEntityRenderState state, float partialTick) {
        super.extractRenderState(bat, state, partialTick);
        if (state.model == null || bat.isResting() || bat.isDeadOrDying()) {
            return;
        }
        turn(state.poses, "body", state.xRot, 0.0f);
        turn(state.poses, "Head", state.xRot, state.yRot);
    }
}
