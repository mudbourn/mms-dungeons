package info.mudbourn.mmsdungeons.client.mobs.luminous;

import java.util.function.Function;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.monster.skeleton.SkeletonModel;
import net.minecraft.client.renderer.entity.AbstractSkeletonRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.monster.skeleton.Skeleton;

public class LuminousSkeletonRenderer<T extends Skeleton>
    extends AbstractSkeletonRenderer<T, LuminousSkeletonRenderer.State> {

    private final Function<T, Identifier> texture;

    public LuminousSkeletonRenderer(
        EntityRendererProvider.Context context,
        String model,
        Function<T, Identifier> texture
    ) {
        super(context, ModelLayers.SKELETON_ARMOR, new Model(LuminousModels.body(model).bakeRoot()));
        this.texture = texture;
    }

    public LuminousSkeletonRenderer<T> withGlow(Identifier glow) {
        this.addLayer(new GlowLayer(this, glow));
        return this;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(T skeleton, State state, float partialTick) {
        super.extractRenderState(skeleton, state, partialTick);
        state.texture = this.texture.apply(skeleton);
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return state.texture;
    }

    public static final class State extends SkeletonRenderState {

        private Identifier texture;
    }

    private static final class Model extends SkeletonModel<State> {

        private static final String CHEST_HEADS = "chest_heads";

        private final ModelPart root;

        private Model(ModelPart root) {
            super(root);
            this.root = root;
        }

        @Override
        public void setupAnim(State state) {
            super.setupAnim(state);
            if (this.root.hasChild(CHEST_HEADS)) {
                this.root.getChild(CHEST_HEADS).visible = state.chestEquipment.isEmpty();
            }
        }
    }

    private static final class GlowLayer extends EyesLayer<State, SkeletonModel<State>> {

        private final RenderType renderType;

        private GlowLayer(RenderLayerParent<State, SkeletonModel<State>> parent, Identifier glow) {
            super(parent);
            this.renderType = RenderTypes.eyes(glow);
        }

        @Override
        public RenderType renderType() {
            return this.renderType;
        }
    }
}
