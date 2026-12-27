package info.mudbourn.mmsdungeons.ghost;

import info.mudbourn.mmsdungeons.MmsDungeons;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

final class GhostSounds {

    static SoundEvent POINT;
    static SoundEvent CHILL;
    static SoundEvent SOUL_LIGHT;

    private GhostSounds() {
    }

    static void register() {
        POINT = register("ghost.point");
        CHILL = register("ghost.chill");
        SOUL_LIGHT = register("ghost.soul_light");
    }

    private static SoundEvent register(String name) {
        Identifier id = MmsDungeons.id(name);

        return Registry.register(
            BuiltInRegistries.SOUND_EVENT,
            id,
            SoundEvent.createVariableRangeEvent(id)
        );
    }
}
