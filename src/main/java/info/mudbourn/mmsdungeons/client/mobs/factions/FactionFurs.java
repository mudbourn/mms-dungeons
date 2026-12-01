package info.mudbourn.mmsdungeons.client.mobs.factions;

import info.mudbourn.mmsdungeons.mobs.factions.FactionLooks;
import info.mudbourn.mmsdungeons.mobs.factions.FactionOrigin;
import info.mudbourn.mmsdungeons.mobs.factions.entity.FactionMember;
import info.mudbourn.mmsorigins.client.LeafFormState;
import info.mudbourn.mmsorigins.client.LeafTrail;
import info.mudbourn.mmsorigins.client.beastfolk.BeastfolkFeatureRenderer;
import info.mudbourn.mmsorigins.client.fur.FurFeatureRenderer;
import info.mudbourn.mmsorigins.client.fur.FurState;
import info.mudbourn.mmsorigins.client.wings.ButterflyFlap;
import info.mudbourn.mmsorigins.client.wings.ButterflyWingsFeatureRenderer;
import info.mudbourn.mmsorigins.client.wings.ButterflyWingsModel;
import info.mudbourn.mmsorigins.client.wings.WingState;
import info.mudbourn.mmsorigins.client.wings.WingsFeatureRenderer;
import java.util.UUID;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

// Draws MMS Origins' origin furs on faction members. Only touched when MMS Origins is loaded, so the class never resolves without it.
public final class FactionFurs {

    private FactionFurs() {
    }

    public static RenderLayer<AvatarRenderState, PlayerModel> layer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        return new FurFeatureRenderer(parent);
    }

    public static RenderLayer<AvatarRenderState, PlayerModel> beastfolk(RenderLayerParent<AvatarRenderState, PlayerModel> parent, EntityRendererProvider.Context context) {
        return new BeastfolkFeatureRenderer(parent, context::bakeLayer);
    }

    public static RenderLayer<AvatarRenderState, PlayerModel> wings(RenderLayerParent<AvatarRenderState, PlayerModel> parent, EntityRendererProvider.Context context) {
        return new WingsFeatureRenderer(parent, context.bakeLayer(ModelLayers.ELYTRA));
    }

    public static RenderLayer<AvatarRenderState, PlayerModel> butterflyWings(RenderLayerParent<AvatarRenderState, PlayerModel> parent, EntityRendererProvider.Context context) {
        return new ButterflyWingsFeatureRenderer(parent, context.bakeLayer(ButterflyWingsModel.LAYER));
    }

    // Stamps the fur, wings, tail and claws on the render state. MMS Origins' layers draw them.
    public static void stamp(AvatarRenderState state, FactionOrigin origin, UUID id, boolean fighting) {
        ((FurState) state).mmsOrigins$setFurOrigin(FactionLooks.fur(origin, id));
        ((FurState) state).mmsOrigins$setTailOption(FactionLooks.tail(origin, id));
        ((FurState) state).mmsOrigins$setClawsOut(origin == FactionOrigin.BEASTFOLK && fighting);
        ((WingState) state).mmsOrigins$setWingOption(FactionLooks.wing(origin, id));
        ((WingState) state).mmsOrigins$setWingFlapDegrees(ButterflyFlap.idleDegrees(state.ageInTicks));
    }

    // Draws a floran in leaf form as MMS Origins draws a floran player: as a bush trailing its tail, once the morph is complete.
    public static void leafForm(AvatarRenderState state, FactionMember mob, float partialTick) {
        boolean leafForm = mob.leafFormShown();
        ((LeafFormState) state).mmsOrigins$setLeafForm(leafForm);
        if (leafForm) {
            ((LeafFormState) state).mmsOrigins$setLeafTail(LeafTrail.offset(mob, partialTick));
        } else {
            LeafTrail.clear(mob);
        }
    }
}
