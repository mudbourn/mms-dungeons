package info.mudbourn.mmsdungeons.client.mobs.fangsnclaws;

import info.mudbourn.mmsrendercommon.client.entity.GeoEntityRenderState;
import info.mudbourn.mmsrendercommon.client.geo.BonePose;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

public final class HorseGeoRenderer<T extends LivingEntity> extends FangsGeoRenderer<T> {

    private static final float STRIDE_RATE = 0.6662f;

    private static final float FRONT_SWING = 0.8f;

    private static final float HIND_SWING = 0.5f;

    private static final float TAIL_LIFT = 0.75f;

    private static final float NOD_RATE = 0.8f;

    private static final float NOD_SWING = 0.15f;

    private static final float MIN_NOD_SPEED = 0.2f;

    private static final float MAX_NECK_YAW = 20.0f;

    public HorseGeoRenderer(EntityRendererProvider.Context context, Identifier definition, Function<T, Look> looks) {
        super(context, definition, looks);
    }

    @Override
    public void extractRenderState(T entity, GeoEntityRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);

        if (state.model == null) {
            return;
        }

        float speed = state.walkAnimationSpeed;
        float stride = Mth.cos(state.walkAnimationPos * STRIDE_RATE + Mth.PI) * speed * Mth.RAD_TO_DEG;
        float nod = speed > MIN_NOD_SPEED
            ? Mth.cos(state.walkAnimationPos * NOD_RATE) * NOD_SWING * speed * Mth.RAD_TO_DEG
            : 0.0f;

        turn(state.poses, "Leg1A", -stride * HIND_SWING, 0.0f);
        turn(state.poses, "Leg2A", stride * HIND_SWING, 0.0f);
        turn(state.poses, "Leg3A", stride * FRONT_SWING, 0.0f);
        turn(state.poses, "Leg4A", -stride * FRONT_SWING, 0.0f);
        turn(state.poses, "TailA", speed * TAIL_LIFT * Mth.RAD_TO_DEG, 0.0f);
        turn(
            state.poses,
            "Neck",
            state.xRot + nod,
            Mth.clamp(state.yRot, -MAX_NECK_YAW, MAX_NECK_YAW)
        );
    }

    private static void turn(
        Map<String, BonePose> poses,
        String bone,
        float pitch,
        float yaw
    ) {
        BonePose pose = poses.getOrDefault(bone, BonePose.REST);
        float[] rotation = pose.rotation();

        poses.put(bone, new BonePose(
            new float[] {
                rotation[0] + pitch,
                rotation[1] + yaw,
                rotation[2]
            },
            pose.position(),
            pose.scale()
        ));
    }
}
