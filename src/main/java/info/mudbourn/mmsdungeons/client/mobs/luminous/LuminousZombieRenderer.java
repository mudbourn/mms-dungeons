package info.mudbourn.mmsdungeons.client.mobs.luminous;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.Predicate;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;

public class LuminousZombieRenderer<T extends Zombie>
    extends HumanoidMobRenderer<T, ZombieRenderState, ZombieModel<ZombieRenderState>> {

    private final Identifier texture;

    public LuminousZombieRenderer(
        EntityRendererProvider.Context context,
        String model,
        String texture,
        Predicate<ZombieRenderState> showsHat
    ) {
        this(context, LuminousModels.body(model), LuminousModels.armor(), texture, showsHat);
    }

    private LuminousZombieRenderer(
        EntityRendererProvider.Context context,
        LayerDefinition body,
        ArmorModelSet<LayerDefinition> armor,
        String texture,
        Predicate<ZombieRenderState> showsHat
    ) {
        super(
            context,
            new Model(body.bakeRoot(), showsHat),
            new Model(body.apply(HumanoidModel.BABY_TRANSFORMER).bakeRoot(), showsHat),
            0.5f
        );
        this.texture = LuminousModels.texture(texture);
        this.addLayer(new HumanoidArmorLayer<>(
            this,
            armor.map(layer -> new ZombieModel<>(layer.bakeRoot())),
            armor.map(layer -> new ZombieModel<>(layer.apply(HumanoidModel.BABY_TRANSFORMER).bakeRoot())),
            context.getEquipmentRenderer()
        ));
    }

    @Override
    public ZombieRenderState createRenderState() {
        return new ZombieRenderState();
    }

    @Override
    public void extractRenderState(T zombie, ZombieRenderState state, float partialTick) {
        super.extractRenderState(zombie, state, partialTick);
        state.isAggressive = zombie.isAggressive();
        state.isConverting = zombie.isUnderWaterConverting();
    }

    @Override
    public void submit(
        ZombieRenderState state,
        PoseStack poseStack,
        SubmitNodeCollector collector,
        CameraRenderState camera
    ) {
        EntityType<?> type = state.entityType;
        state.entityType = EntityTypes.ARMOR_STAND;
        super.submit(state, poseStack, collector, camera);
        state.entityType = type;
    }

    @Override
    public Identifier getTextureLocation(ZombieRenderState state) {
        return this.texture;
    }

    @Override
    protected boolean isShaking(ZombieRenderState state) {
        return super.isShaking(state) || state.isConverting;
    }

    private static final class Model extends ZombieModel<ZombieRenderState> {

        private final Predicate<ZombieRenderState> showsHat;

        private Model(ModelPart root, Predicate<ZombieRenderState> showsHat) {
            super(root);
            this.showsHat = showsHat;
        }

        @Override
        public void setupAnim(ZombieRenderState state) {
            super.setupAnim(state);
            this.hat.visible = this.showsHat.test(state);
        }
    }
}
