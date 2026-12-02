package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.mobs.RegistryAliases;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Loads structure templates asked for under an old mms_dungeons id from the ported namespace that now holds them.
@Mixin(StructureTemplateManager.class)
public abstract class StructureTemplateAliasMixin {

    @Shadow
    private Map<Identifier, Optional<StructureTemplate>> structureRepository;

    @Shadow
    protected abstract Optional<StructureTemplate> tryLoad(Identifier id);

    @Inject(method = "get(Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;", at = @At("HEAD"), cancellable = true)
    private void mmsDungeons$aliasTemplate(Identifier id, CallbackInfoReturnable<Optional<StructureTemplate>> cir) {
        if (!MmsDungeons.MOD_ID.equals(id.getNamespace())) {
            return;
        }
        if (this.structureRepository.computeIfAbsent(id, this::tryLoad).isPresent()) {
            return;
        }
        Identifier ported = RegistryAliases.resolve(id, candidate -> this.structureRepository.computeIfAbsent(candidate, this::tryLoad).isPresent());
        if (!ported.equals(id)) {
            cir.setReturnValue(this.structureRepository.get(ported));
        }
    }
}
