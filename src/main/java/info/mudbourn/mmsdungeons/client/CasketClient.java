package info.mudbourn.mmsdungeons.client;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsrendercommon.client.pack.SourcePacks;
import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.client.resources.model.cuboid.CuboidModelElement;
import net.minecraft.client.resources.model.cuboid.CuboidRotation;
import net.minecraft.client.resources.model.cuboid.UnbakedCuboidGeometry;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CasketClient {

    private static final Logger LOG = LoggerFactory.getLogger(MmsDungeons.MOD_ID);
    private static final String SOURCE_NAMESPACE = "simplecoffins";
    private static final float CENTERING = 3.0F;
    private static final Map<String, String> MODELS = Map.of(
        "block/casket_closed",
        "models/block/coffin_closed.json",
        "block/casket_open",
        "models/block/coffin_open.json"
    );

    private CasketClient() {
    }

    public static void register() {
        SourcePacks.accept(SOURCE_NAMESPACE);
        PreparableModelLoadingPlugin.register(
            (state, executor) -> CompletableFuture.supplyAsync(
                () -> read(state.resourceManager()),
                executor
            ),
            (coffins, context) -> context.modifyModelOnLoad().register((model, loading) -> {
                CuboidModel coffin = coffins.get(loading.id());

                return coffin != null && model instanceof CuboidModel fallback ? dress(
                    fallback,
                    coffin
                ) : model;
            })
        );
    }

    private static Map<Identifier, CuboidModel> read(ResourceManager resources) {
        Map<Identifier, CuboidModel> coffins = new HashMap<>();

        for (Map.Entry<String, String> model : MODELS.entrySet()) {
            Identifier source = Identifier.fromNamespaceAndPath(
                SOURCE_NAMESPACE,
                model.getValue()
            );

            try (Reader reader = resources.openAsReader(source)) {
                coffins.put(
                    MmsDungeons.id(model.getKey()),
                    CuboidModel.fromStream(reader)
                );
            } catch (IOException | RuntimeException e) {
                LOG.warn(
                    "No casket model, {} cannot be read: {}",
                    source,
                    e.toString()
                );
            }
        }

        return coffins;
    }

    private static UnbakedModel dress(
        CuboidModel fallback,
        CuboidModel coffin
    ) {
        if (!(coffin.geometry() instanceof UnbakedCuboidGeometry geometry)) {
            return fallback;
        }

        return new CuboidModel(
            new UnbakedCuboidGeometry(geometry.elements().stream().map(CasketClient::centre).toList()),
            fallback.guiLight(),
            false,
            fallback.transforms(),
            coffin.textureSlots(),
            null
        );
    }

    private static CuboidModelElement centre(CuboidModelElement element) {
        CuboidRotation rotation = element.rotation();

        return new CuboidModelElement(
            shift(
                element.from(),
                CENTERING
            ),
            shift(
                element.to(),
                CENTERING
            ),
            element.faces(),
            rotation == null ? null : new CuboidRotation(
                shift(
                    rotation.origin(),
                    CENTERING / 16.0F
                ),
                rotation.value(),
                rotation.rescale()
            ),
            element.shadeDirectionOverride(),
            element.lightEmission()
        );
    }

    private static Vector3fc shift(
        Vector3fc point,
        float along
    ) {
        return new Vector3f(point).add(
            0.0F,
            0.0F,
            along
        );
    }
}
