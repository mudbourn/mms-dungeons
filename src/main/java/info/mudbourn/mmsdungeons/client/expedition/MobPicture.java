package info.mudbourn.mmsdungeons.client.expedition;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Map;

public final class MobPicture {

    public static final int SILHOUETTE_COLOR = 0xFF000000;

    private static final RenderStateDataKey<Boolean> SILHOUETTE = RenderStateDataKey.create(() -> "mms_dungeons silhouette");
    private static final int BACKGROUND = 0x40FFFFFF;
    private static final int DISPLAY_ID = Integer.MAX_VALUE;
    private static final float FILL = 0.72F;
    private static final Map<String, Float> WIDER_THAN_HITBOX = Map.of(
        "ravager", 0.75F,
        "golem", 0.7F,
        "ice_golem", 0.7F,
        "ghost", 0.75F,
        "fire_ghost", 0.75F,
        "scorpion", 0.5F,
        "desert_scorpion", 0.5F,
        "frost_scorpion", 0.5F,
        "nether_scorpion", 0.5F
    );
    private static final float LARGEST_SCALE = 36.0F;
    private static final float TURN = 205.0F;
    private static final float TILT = 0.15F;

    private final Identifier mob;
    private final boolean silhouette;
    private Entity entity;

    MobPicture(
        Identifier mob,
        boolean silhouette
    ) {
        this.mob = mob;
        this.silhouette = silhouette;
    }

    public static boolean isSilhouette(PictureInPictureRenderState state) {
        return state instanceof GuiEntityRenderState shown
            && shown.renderState().getDataOrDefault(
                SILHOUETTE,
                false
            );
    }

    void paint(
        GuiGraphicsExtractor graphics,
        int x,
        int y,
        int width,
        int height
    ) {
        graphics.fill(
            x,
            y,
            x + width,
            y + height,
            BACKGROUND
        );

        Entity shown = entity();

        if (shown == null) {
            return;
        }

        float fitted = Math.min(
            LARGEST_SCALE,
            FILL * Math.min(
                width / shown.getBbWidth(),
                height / shown.getBbHeight()
            )
        );

        float scale = fitted * WIDER_THAN_HITBOX.getOrDefault(
            mob.getPath(),
            1.0F
        );

        graphics.entity(
            state(shown),
            scale,
            new Vector3f(
                0.0F,
                shown.getBbHeight() / 2.0F,
                0.0F
            ),
            new Quaternionf()
                .rotateZ((float) Math.PI)
                .rotateX(TILT),
            null,
            x,
            y,
            x + width,
            y + height
        );
    }

    private Entity entity() {
        Minecraft client = Minecraft.getInstance();

        if (entity == null && client.level != null) {
            entity = BuiltInRegistries.ENTITY_TYPE.getValue(mob).create(
                client.level,
                EntitySpawnReason.LOAD
            );

            if (entity != null) {
                entity.setId(DISPLAY_ID);
            }
        }

        return entity;
    }

    private EntityRenderState state(Entity shown) {
        Minecraft client = Minecraft.getInstance();

        shown.tickCount = (int) client.level.getGameTime();

        EntityRenderState state = client.getEntityRenderDispatcher()
            .getRenderer(shown)
            .createRenderState(
                shown,
                1.0F
            );

        state.shadowPieces.clear();
        state.outlineColor = 0;
        state.nameTag = null;

        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = TURN;
            living.yRot = 0.0F;
            living.xRot = 0.0F;
        }

        state.setData(
            SILHOUETTE,
            silhouette
        );

        return state;
    }
}
