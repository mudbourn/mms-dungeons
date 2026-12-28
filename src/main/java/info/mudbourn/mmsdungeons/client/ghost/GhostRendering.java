package info.mudbourn.mmsdungeons.client.ghost;

import com.mojang.datafixers.util.Pair;
import info.mudbourn.mmsdungeons.ghost.GhostView;
import net.fabricmc.fabric.api.client.rendering.v1.FabricRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

public final class GhostRendering {

    private static final RenderStateDataKey<Float> ALPHA = RenderStateDataKey.create();
    private static final float SEEN_BY_GHOST = 0.45F;
    private static final float SEEN_IN_GLIMPSE = 0.6F;
    private static final float GLIMPSE_TICKS = 20.0F;
    private static final float FADE_TICKS = 5.0F;

    private GhostRendering() {
    }

    public static void mark(
        Entity entity,
        Object state,
        float age
    ) {
        ((FabricRenderState) state).setData(
            ALPHA,
            GhostView.isGhost(entity.getUUID()) ? alpha(age) : null
        );
    }

    public static boolean isGhost(Object state) {
        return ghostAlpha(state) != null;
    }

    public static int fade(
        Object state,
        int color
    ) {
        Float alpha = ghostAlpha(state);

        return alpha == null || color == 0
            ? color
            : ARGB.multiplyAlpha(
                color,
                alpha
            );
    }

    private static Float ghostAlpha(Object state) {
        Object wearer = state instanceof Pair<?, ?> pair ? pair.getFirst() : state;

        return wearer instanceof FabricRenderState rendered ? rendered.getData(ALPHA) : null;
    }

    private static float alpha(float age) {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player != null && GhostView.isGhost(minecraft.player.getUUID())) {
            return SEEN_BY_GHOST;
        }

        float edge = Math.min(
            age,
            GLIMPSE_TICKS - age
        );

        return SEEN_IN_GLIMPSE * Mth.clamp(
            edge / FADE_TICKS,
            0.0F,
            1.0F
        );
    }
}
