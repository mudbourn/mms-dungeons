package info.mudbourn.mmsdungeons.client.mobs.luminous;

import info.mudbourn.mmsrendercommon.client.geo.JavaModelReader;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

final class LuminousModels {

    private static final String SOURCE_NAMESPACE = "luminous_monsters";
    private static final String MODELS = "net/mcreator/luminousmonsters/client/renderer/";
    private static final CubeDeformation INNER_ARMOR = new CubeDeformation(0.5f);
    private static final CubeDeformation OUTER_ARMOR = new CubeDeformation(1.0f);

    private LuminousModels() {
    }

    static LayerDefinition body(String model) {
        return JavaModelReader.humanoid(Identifier.fromNamespaceAndPath(SOURCE_NAMESPACE, MODELS + model + ".class"))
            .orElseGet(() -> LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0.0f), 64, 64));
    }

    static ArmorModelSet<LayerDefinition> armor() {
        return HumanoidModel.createArmorMeshSet(INNER_ARMOR, OUTER_ARMOR)
            .map(mesh -> LayerDefinition.create(mesh, 64, 32));
    }

    static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(SOURCE_NAMESPACE, "textures/entities/" + name + ".png");
    }

    static boolean wearsOnHead(HumanoidRenderState state) {
        return !state.headEquipment.isEmpty() || !state.headItem.isEmpty() || state.wornHeadType != null;
    }
}
