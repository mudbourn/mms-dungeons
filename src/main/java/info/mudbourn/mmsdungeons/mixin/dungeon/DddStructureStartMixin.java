package info.mudbourn.mmsdungeons.mixin.dungeon;

import info.mudbourn.mmsdungeons.dungeon.DddPlacement;
import info.mudbourn.mmsdungeons.dungeon.DddRuin;
import info.mudbourn.mmsdungeons.dungeon.LabyrinthPalette;
import info.mudbourn.mmsdungeons.dungeon.LabyrinthRigs;
import info.mudbourn.mmsdungeons.dungeon.LabyrinthSites;
import net.minecraft.core.BlockPos;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Drops a labyrinth start outside a site whose layer exists or whose template theme is not that layer's, starts rig-backed layers from their rig, and drops any other Deadly Deadly Dungeon start near an Alex's Caves biome.
@Mixin(Structure.class)
public abstract class DddStructureStartMixin {

    @Inject(method = "findValidGenerationPoint", at = @At("RETURN"), cancellable = true)
    private void mmsDungeons$checkStart(
        Structure.GenerationContext context,
        CallbackInfoReturnable<Optional<Structure.GenerationStub>> cir
    ) {
        Optional<Structure.GenerationStub> stub = cir.getReturnValue();
        if (stub.isEmpty()) {
            return;
        }
        Identifier id = context.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey((Structure) (Object) this);
        if (id == null || !DddPlacement.isPlacedDdd(id)) {
            return;
        }
        BlockPos position = stub.get().position();
        DddRuin ruin = DddRuin.of(id);
        boolean drop = ruin == null
            ? DddPlacement.nearAlexsCaves(context, position)
            : !fitsSite(context, position, ruin);
        if (drop) {
            cir.setReturnValue(Optional.empty());
        } else if (ruin != null && LabyrinthRigs.backed(ruin.level())) {
            cir.setReturnValue(LabyrinthRigs.start(context, ruin));
        }
    }

    private static boolean fitsSite(Structure.GenerationContext context, BlockPos position, DddRuin ruin) {
        LabyrinthSites.Site site = LabyrinthSites.siteAt(context.seed(), position.getX(), position.getZ());
        return site != null
            && LabyrinthSites.present(site, ruin.level())
            && themeFits(context, site, ruin);
    }

    private static boolean themeFits(Structure.GenerationContext context, LabyrinthSites.Site site, DddRuin ruin) {
        if (LabyrinthRigs.backed(ruin.level())) {
            return ruin.theme() == DddRuin.Theme.PLAINS;
        }
        return LabyrinthPalette.theme(context.biomeResolver(), site, ruin.level()) == ruin.theme();
    }
}
