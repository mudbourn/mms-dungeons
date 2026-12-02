package info.mudbourn.mmsdungeons.mixin.features;

import info.mudbourn.mmsdungeons.mobs.RegistryAliases;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// Looks up the old mms_dungeons ids of the ported mods under their original namespaces, in every registry.
@Mixin(MappedRegistry.class)
public abstract class RegistryAliasMixin<T> {

    @Shadow
    private Map<Identifier, Holder.Reference<T>> byLocation;

    @ModifyVariable(method = "get(Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;", at = @At("HEAD"), argsOnly = true)
    private Identifier mmsDungeons$aliasGet(Identifier id) {
        return RegistryAliases.resolve(id, this.byLocation::containsKey);
    }

    @ModifyVariable(method = "getValue(Lnet/minecraft/resources/Identifier;)Ljava/lang/Object;", at = @At("HEAD"), argsOnly = true)
    private Identifier mmsDungeons$aliasGetValue(Identifier id) {
        return RegistryAliases.resolve(id, this.byLocation::containsKey);
    }

    @ModifyVariable(method = "containsKey(Lnet/minecraft/resources/Identifier;)Z", at = @At("HEAD"), argsOnly = true)
    private Identifier mmsDungeons$aliasContains(Identifier id) {
        return RegistryAliases.resolve(id, this.byLocation::containsKey);
    }

    @ModifyVariable(method = "get(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;", at = @At("HEAD"), argsOnly = true)
    private ResourceKey<T> mmsDungeons$aliasGetKey(ResourceKey<T> key) {
        return RegistryAliases.resolve(key, this.byLocation::containsKey);
    }

    @ModifyVariable(method = "getValue(Lnet/minecraft/resources/ResourceKey;)Ljava/lang/Object;", at = @At("HEAD"), argsOnly = true)
    private ResourceKey<T> mmsDungeons$aliasGetValueKey(ResourceKey<T> key) {
        return RegistryAliases.resolve(key, this.byLocation::containsKey);
    }

    @ModifyVariable(method = "containsKey(Lnet/minecraft/resources/ResourceKey;)Z", at = @At("HEAD"), argsOnly = true)
    private ResourceKey<T> mmsDungeons$aliasContainsKey(ResourceKey<T> key) {
        return RegistryAliases.resolve(key, this.byLocation::containsKey);
    }
}
