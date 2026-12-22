package info.mudbourn.mmsdungeons.mobs.knightquest;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class KnightQuestSounds {

    public static SoundEvent THE_ARCHITECT_OF_CHAOS;
    public static SoundEvent FALLEN_KNIGHT_HURT;
    public static SoundEvent FALLEN_KNIGHT_DEATH;
    public static SoundEvent ELD_KNIGHT_HURT;
    public static SoundEvent ELD_KNIGHT_DEATH;
    public static SoundEvent RATMAN_AMBIENT;
    public static SoundEvent RATMAN_HURT;
    public static SoundEvent RATMAN_DEATH;
    public static SoundEvent NETHERMAN_DEATH;
    public static SoundEvent SAMHAIN_HURT;
    public static SoundEvent SAMHAIN_DEATH;
    public static SoundEvent SWAMPMAN_HURT;
    public static SoundEvent SWAMPMAN_DEATH;
    public static SoundEvent SWAMPMAN_SHOOT;
    public static SoundEvent LIZZY_HURT;
    public static SoundEvent LIZZY_DEATH;
    public static SoundEvent GREMLIN_HURT;
    public static SoundEvent GREMLIN_DEATH;
    public static SoundEvent GHASTLING_HURT;
    public static SoundEvent BAD_PATCH_HURT;
    public static SoundEvent BAD_PATCH_DEATH;
    public static SoundEvent NETHERMAN_CAST_ICE;
    public static SoundEvent GREMLIN_ENRAGE;
    public static SoundEvent SWAMPMAN_ENRAGE;
    public static SoundEvent ELD_KNIGHT_SUMMON_BOMBS;
    public static SoundEvent NETHERMAN_CAST_CLONES;
    public static SoundEvent NETHERMAN_TELEPORT;
    public static SoundEvent NETHERMAN_SUMMONED;
    public static SoundEvent GHOSTY_VANISH;

    private KnightQuestSounds() {
    }

    public static void register() {
        THE_ARCHITECT_OF_CHAOS = register("the_architect_of_chaos");
        FALLEN_KNIGHT_HURT = register("fallen_knight_hurt");
        FALLEN_KNIGHT_DEATH = register("fallen_knight_death");
        ELD_KNIGHT_HURT = register("eld_knight_hurt");
        ELD_KNIGHT_DEATH = register("eld_knight_death");
        RATMAN_AMBIENT = register("ratman_ambient");
        RATMAN_HURT = register("ratman_hurt");
        RATMAN_DEATH = register("ratman_death");
        NETHERMAN_DEATH = register("netherman_death");
        SAMHAIN_HURT = register("samhain_hurt");
        SAMHAIN_DEATH = register("samhain_death");
        SWAMPMAN_HURT = register("swampman_hurt");
        SWAMPMAN_DEATH = register("swampman_death");
        SWAMPMAN_SHOOT = register("swampman_shoot");
        LIZZY_HURT = register("lizzy_hurt");
        LIZZY_DEATH = register("lizzy_death");
        GREMLIN_HURT = register("gremlin_hurt");
        GREMLIN_DEATH = register("gremlin_death");
        GHASTLING_HURT = register("ghastling_hurt");
        BAD_PATCH_HURT = register("bad_patch_hurt");
        BAD_PATCH_DEATH = register("bad_patch_death");
        NETHERMAN_CAST_ICE = register("netherman_cast_ice");
        GREMLIN_ENRAGE = register("gremlin_enrage");
        SWAMPMAN_ENRAGE = register("swampman_enrage");
        ELD_KNIGHT_SUMMON_BOMBS = register("eld_knight_summon_bombs");
        NETHERMAN_CAST_CLONES = register("netherman_cast_clones");
        NETHERMAN_TELEPORT = register("netherman_teleport");
        NETHERMAN_SUMMONED = register("netherman_summoned");
        GHOSTY_VANISH = register("ghosty_vanish");
    }

    private static SoundEvent register(String name) {
        Identifier id = KnightQuest.id(name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }
}
