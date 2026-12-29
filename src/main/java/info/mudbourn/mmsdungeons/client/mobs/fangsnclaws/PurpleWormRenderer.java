package info.mudbourn.mmsdungeons.client.mobs.fangsnclaws;

import info.mudbourn.mmsdungeons.mobs.fangsnclaws.entity.PurpleWorm;
import info.mudbourn.mmsrendercommon.client.entity.GeoEntityRenderState;
import info.mudbourn.mmsrendercommon.client.entity.GeoEntityRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

public class PurpleWormRenderer extends GeoEntityRenderer<PurpleWorm> {

    private static final double HEIGHT = 15.0;
    private static final float HEAD_LIMIT = 25.0f;
    private static final float NECK_LIMIT = 18.0f;

    public PurpleWormRenderer(EntityRendererProvider.Context context, Identifier definition) {
        super(context, definition);
    }

    @Override
    public void extractRenderState(PurpleWorm worm, GeoEntityRenderState state, float partialTick) {
        super.extractRenderState(worm, state, partialTick);
        if (state.model == null || worm.isDeadOrDying()) {
            return;
        }
        float pitch = worm.getLookPitch(partialTick);
        float yaw = worm.getLookYaw(partialTick);
        float headPitch = Mth.clamp(pitch, -HEAD_LIMIT, HEAD_LIMIT);
        float headYaw = Mth.clamp(yaw, -HEAD_LIMIT, HEAD_LIMIT);
        float upperPitch = Mth.clamp(pitch - headPitch, -NECK_LIMIT, NECK_LIMIT);
        float upperYaw = Mth.clamp(yaw - headYaw, -NECK_LIMIT, NECK_LIMIT);
        turn(state.poses, "Head", headPitch, headYaw);
        turn(state.poses, "part5", upperPitch, upperYaw);
        turn(
            state.poses,
            "part4",
            Mth.clamp(pitch - headPitch - upperPitch, -NECK_LIMIT, NECK_LIMIT),
            Mth.clamp(yaw - headYaw - upperYaw, -NECK_LIMIT, NECK_LIMIT)
        );
    }

    @Override
    public boolean shouldRender(
        PurpleWorm worm,
        Frustum frustum,
        double camX,
        double camY,
        double camZ,
        float partialTick
    ) {
        return worm.isBodyShown() && super.shouldRender(worm, frustum, camX, camY, camZ, partialTick);
    }

    @Override
    protected AABB getBoundingBoxForCulling(PurpleWorm worm, float partialTick) {
        return worm.getBoundingBox().expandTowards(0.0, HEIGHT, 0.0).inflate(2.0, 0.0, 2.0);
    }
}
