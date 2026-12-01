package info.mudbourn.mmsdungeons.client;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

// Carries a corpse marker's synced facing onto its render state, NaN for anything that is not a corpse, and holds the sprawl corpses and downed humans share.
public final class CorpsePose {

    public static final RenderStateDataKey<Float> FACING = RenderStateDataKey.create(() -> "mms_dungeons corpse facing");

    private CorpsePose() {
    }

    public static boolean isCorpse(LivingEntityRenderState state) {
        return !Float.isNaN(facing(state));
    }

    public static float facing(LivingEntityRenderState state) {
        return state.getDataOrDefault(FACING, Float.NaN);
    }

    // Lays the limbs out still, the way Absolute Revive poses a downed player, so worn kits follow the same rig.
    public static void sprawl(PlayerModel model) {
        model.resetPose();
        model.rightArm.zRot = (float) Math.toRadians(20.0);
        model.leftArm.zRot = (float) Math.toRadians(-40.0);
        model.rightLeg.zRot = (float) Math.toRadians(10.0);
        model.leftLeg.zRot = (float) Math.toRadians(-15.0);
    }
}
