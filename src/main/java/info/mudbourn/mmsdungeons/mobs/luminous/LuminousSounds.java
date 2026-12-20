package info.mudbourn.mmsdungeons.mobs.luminous;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class LuminousSounds {

    public static SoundEvent CRIMSON_GROWL;
    public static SoundEvent CRIMSON_EXPLOSION;
    public static SoundEvent COLD_SKELETON_AMBIENT;
    public static SoundEvent COLD_SKELETON_HURT;
    public static SoundEvent COLD_SKELETON_DEATH;

    private LuminousSounds() {
    }

    public static void register() {
        CRIMSON_GROWL = register("crimson_growl");
        CRIMSON_EXPLOSION = register("crimson_explosion");
        COLD_SKELETON_AMBIENT = register("cold_skeleton_ambient");
        COLD_SKELETON_HURT = register("cold_skeleton_hurt");
        COLD_SKELETON_DEATH = register("cold_skeleton_death");
    }

    private static SoundEvent register(String name) {
        Identifier id = Luminous.id(name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }
}
