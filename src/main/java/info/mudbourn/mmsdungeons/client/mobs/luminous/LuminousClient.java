package info.mudbourn.mmsdungeons.client.mobs.luminous;

import info.mudbourn.mmsdungeons.mobs.luminous.LuminousMobs;
import info.mudbourn.mmsdungeons.mobs.luminous.entity.SunkenSkeleton;
import info.mudbourn.mmsrendercommon.client.pack.SourcePacks;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;

public final class LuminousClient {

    private static final String SOURCE_NAMESPACE = "luminous_monsters";

    private LuminousClient() {
    }

    public static void register() {
        SourcePacks.accept(SOURCE_NAMESPACE);
        registerZombies();
        registerSkeletons();
    }

    private static void registerZombies() {
        zombie(
            LuminousMobs.MINER_ZOMBIE,
            "modelminerzombie",
            "minerzombie",
            state -> !state.isBaby && !LuminousModels.wearsOnHead(state)
        );
        zombie(
            LuminousMobs.SAVANNA_ZOMBIE,
            "modelsavannazombie",
            "savannazombie",
            state -> !LuminousModels.wearsOnHead(state)
        );
        zombie(LuminousMobs.ICY_ZOMBIE, "modelicyzombie", "icy_zombie", state -> true);
        zombie(LuminousMobs.SWAMP_ZOMBIE, "modelswampzombie", "swampzombie", state -> true);
        zombie(LuminousMobs.DARK_OAK_ZOMBIE, "modeldarkoakzombie", "darkoakzombie", state -> true);
        zombie(LuminousMobs.CHERRY_ZOMBIE, "modelcherryzombie", "cherryzombie", state -> true);
        zombie(LuminousMobs.CRIMSON_WALKER, "modelcrimsonwalker", "crimsonwalker", state -> true);
    }

    private static void registerSkeletons() {
        skeleton(LuminousMobs.MINER_SKELETON, "modelminerskeleton", "miner_skeleton");
        skeleton(LuminousMobs.ICY_SKELETON, "modelicyskeleton", "icy_skeleton");
        skeleton(LuminousMobs.SWAMP_SKELETON, "modelswampskeleton", "swamp_skeleton");
        skeleton(LuminousMobs.DARK_OAK_SKELETON, "modeldarkoakskeleton", "dark_oak_skeleton");
        skeleton(LuminousMobs.HOLLOW_SKELETON, "modelhollowskeleton", "hollow");
        skeleton(LuminousMobs.CHERRY_SKELETON, "modelcherryskeleton", "cherryskeleton");
        skeleton(LuminousMobs.SAVANNA_SKELETON, "modelsavannaskeleton", "savanna_skeleton");
        EntityRendererRegistry.register(
            LuminousMobs.SUNKEN_SKELETON,
            context -> new LuminousSkeletonRenderer<SunkenSkeleton>(
                context,
                "modelsunkenskeleton",
                skeleton -> LuminousModels.texture(switch (skeleton.getVariant()) {
                    case SunkenSkeleton.VARIANT_RED -> "sunken_red";
                    case SunkenSkeleton.VARIANT_YELLOW -> "sunken_yellow";
                    default -> "sunken_blue";
                })
            )
        );
        Identifier revenant = LuminousModels.texture("revenant");
        EntityRendererRegistry.register(
            LuminousMobs.REVENANT_SKELETON,
            context -> new LuminousSkeletonRenderer<>(context, "modelrevenant", skeleton -> revenant)
                .withGlow(LuminousModels.texture("revenant_glow"))
        );
    }

    private static <T extends Zombie> void zombie(
        EntityType<T> type,
        String model,
        String texture,
        Predicate<ZombieRenderState> showsHat
    ) {
        EntityRendererRegistry.register(
            type,
            context -> new LuminousZombieRenderer<>(context, model, texture, showsHat)
        );
    }

    private static <T extends Skeleton> void skeleton(EntityType<T> type, String model, String texture) {
        Identifier location = LuminousModels.texture(texture);
        EntityRendererRegistry.register(
            type,
            context -> new LuminousSkeletonRenderer<>(context, model, skeleton -> location)
        );
    }
}
