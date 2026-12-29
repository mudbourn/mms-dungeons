package info.mudbourn.mmsdungeons.client.mobs.fangsnclaws;

import info.mudbourn.mmsdungeons.mobs.fangsnclaws.entity.Owlbear;
import info.mudbourn.mmsrendercommon.client.entity.GeoEntityRenderState;
import info.mudbourn.mmsrendercommon.client.geo.BonePose;
import java.util.List;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;

public final class OwlbearRenderer extends FangsGeoRenderer<Owlbear> {

    private static final List<String> CLAWS = List.of("Left_Claws", "Right Claws");
    private static final float CLAW_RAISE = 3.0f;
    private static final float CLAW_FORWARD = 1.0f;

    public OwlbearRenderer(EntityRendererProvider.Context context, Identifier definition, String name) {
        super(context, definition, owlbear -> look(owlbear, name));
    }

    @Override
    public void extractRenderState(Owlbear owlbear, GeoEntityRenderState state, float partialTick) {
        super.extractRenderState(owlbear, state, partialTick);
        if (state.model == null) {
            return;
        }
        for (String claws : CLAWS) {
            BonePose animated = state.poses.getOrDefault(claws, BonePose.REST);
            float[] position = animated.position();
            state.poses.put(claws, new BonePose(
                animated.rotation(),
                new float[] {position[0], position[1] + CLAW_RAISE, position[2] - CLAW_FORWARD},
                animated.scale()
            ));
        }
    }

    private static Look look(Owlbear owlbear, String name) {
        return owlbear.isSleeping() ? Look.skin(name + "_sleep", null) : Look.skin(name, name + "_eyes");
    }
}
