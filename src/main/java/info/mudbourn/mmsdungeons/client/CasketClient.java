package info.mudbourn.mmsdungeons.client;

import info.mudbourn.mmsdungeons.MmsDungeons;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.resources.Identifier;

public final class CasketClient {

    private static final String FURNISH = "furnish";
    private static final Set<Identifier> MODELS = Set.of(
        MmsDungeons.id("block/casket_closed"),
        MmsDungeons.id("block/casket_open")
    );
    private static final Map<String, String> TEXTURES = Map.of(
        "panel",
        "block/dark_oak_cabinet_door",
        "drawer",
        "block/dark_oak_bedside_drawer_bottom",
        "cloth",
        "block/curtain/red_curtain_closed"
    );

    private CasketClient() {
    }

    public static void register() {
        if (!FabricLoader.getInstance().isModLoaded(FURNISH)) {
            return;
        }

        ModelLoadingPlugin.register(context -> context.modifyModelOnLoad().register((model, loading) ->
            MODELS.contains(loading.id()) && model instanceof CuboidModel casket ? dress(casket) : model
        ));
    }

    private static UnbakedModel dress(CuboidModel casket) {
        Map<String, TextureSlots.SlotContents> slots = new HashMap<>(casket.textureSlots().values());
        TextureSlots.Data.Builder furnish = new TextureSlots.Data.Builder();

        TEXTURES.forEach((slot, texture) -> furnish.addTexture(
            slot,
            new Material(Identifier.fromNamespaceAndPath(
                FURNISH,
                texture
            ))
        ));
        slots.putAll(furnish.build().values());

        return new CuboidModel(
            casket.geometry(),
            casket.guiLight(),
            casket.ambientOcclusion(),
            casket.transforms(),
            new TextureSlots.Data(slots),
            casket.parent()
        );
    }
}
