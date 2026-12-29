package info.mudbourn.mmsdungeons.client.mobs.fangsnclaws;

import com.mojang.blaze3d.vertex.PoseStack;
import info.mudbourn.mmsdungeons.mobs.fangsnclaws.entity.Golem;
import info.mudbourn.mmsrendercommon.client.entity.GeoEntityLayer;
import info.mudbourn.mmsrendercommon.client.entity.GeoEntityRenderState;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.resources.Identifier;

public class GolemRenderer extends FangsGeoRenderer<Golem> {

    public GolemRenderer(
        EntityRendererProvider.Context context,
        Identifier definition,
        String skin,
        String eyes,
        String overlay
    ) {
        super(context, definition, golem -> Look.skin(skin, golem.isDormant() ? null : eyes));
        Identifier cover = Identifier.fromNamespaceAndPath("fangs_n_claws", "textures/entity/" + overlay + ".png");
        this.addLayer(new CoverLayer(this, cover));
    }

    private static final class CoverLayer extends GeoEntityLayer {

        private final Identifier texture;

        private CoverLayer(
            RenderLayerParent<GeoEntityRenderState, EntityModel<GeoEntityRenderState>> parent,
            Identifier texture
        ) {
            super(parent);
            this.texture = texture;
        }

        @Override
        protected void submitGeo(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int light,
            GeoEntityRenderState state
        ) {
            submitBody(poseStack, collector, light, state, this.texture);
        }
    }
}
