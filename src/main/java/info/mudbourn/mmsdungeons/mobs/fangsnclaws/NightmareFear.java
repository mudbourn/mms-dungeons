package info.mudbourn.mmsdungeons.mobs.fangsnclaws;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.mixin.features.MobAccessor;
import info.mudbourn.mmsdungeons.mobs.fangsnclaws.entity.NightmareHorse;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.animal.Animal;

final class NightmareFear {

    private static final TagKey<EntityType<?>> FEARFUL = TagKey.create(
        Registries.ENTITY_TYPE,
        MmsDungeons.id("fears_nightmare_horse")
    );

    private static final int PRIORITY = 1;

    private static final float RANGE = 12.0f;

    private static final double WALK_PACE = 1.1;

    private static final double SPRINT_PACE = 1.4;

    private NightmareFear() {}

    static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> frighten(entity));
    }

    private static void frighten(Entity entity) {
        if (!(entity instanceof PathfinderMob mob) || !mob.is(FEARFUL) && !isPassive(mob)) {
            return;
        }

        ((MobAccessor) mob).mmsDungeons$getGoalSelector().addGoal(PRIORITY, new AvoidEntityGoal<>(
            mob,
            NightmareHorse.class,
            RANGE,
            WALK_PACE,
            SPRINT_PACE
        ));
    }

    private static boolean isPassive(PathfinderMob mob) {
        return mob instanceof Animal && !mob.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE);
    }
}
