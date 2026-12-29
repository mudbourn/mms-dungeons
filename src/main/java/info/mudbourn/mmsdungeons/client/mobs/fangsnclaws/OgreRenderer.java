package info.mudbourn.mmsdungeons.client.mobs.fangsnclaws;

import info.mudbourn.mmsdungeons.mobs.fangsnclaws.entity.Ogre;
import info.mudbourn.mmsrendercommon.client.entity.GeoEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

public final class OgreRenderer<T extends Ogre> extends FangsGeoRenderer<T> {

    private static final String SECOND_HEAD = "Head2";
    private static final float PHASE_PER_ID = 1.9f;
    private static final float SWAY_RATE = 0.035f;
    private static final float SWAY_YAW = 22.0f;
    private static final float SWAY_PITCH = 8.0f;
    private static final float PITCH_RATE = 0.7f;

    public OgreRenderer(EntityRendererProvider.Context context, Identifier definition, String single, String siamese) {
        super(context, definition, ogre -> ogre.isSiamese() ? eyed(siamese) : eyed(single));
    }

    @Override
    public void extractRenderState(T ogre, GeoEntityRenderState state, float partialTick) {
        super.extractRenderState(ogre, state, partialTick);
        if (state.model == null || !ogre.isSiamese() || ogre.isDeadOrDying()) {
            return;
        }
        float sway = state.ageInTicks * SWAY_RATE + ogre.getId() * PHASE_PER_ID;
        level(state.poses, SECOND_HEAD);
        turn(
            state.poses,
            SECOND_HEAD,
            state.xRot + Mth.sin(sway * PITCH_RATE + 1.0f) * SWAY_PITCH,
            state.yRot + Mth.sin(sway) * SWAY_YAW
        );
    }

    private static Look eyed(String name) {
        return Look.of(name, name, name + "_eyes");
    }
}
