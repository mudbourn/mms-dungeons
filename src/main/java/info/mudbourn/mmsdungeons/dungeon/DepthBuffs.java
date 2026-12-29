package info.mudbourn.mmsdungeons.dungeon;

import info.mudbourn.mmsdungeons.MmsDungeons;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class DepthBuffs {

    private static final String BUFFED_TAG = "mms_dungeons.depth_buffed";
    private static final double PERICULUM_HEALTH = 0.1;
    private static final double MIDDLE_HEALTH = 0.35;
    private static final double LOWEST_HEALTH = 0.5;
    private static final double LOWEST_DAMAGE = 0.1;
    private static final Identifier ID = MmsDungeons.id("depth_buff");

    private DepthBuffs() {
    }

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register(DepthBuffs::onLoad);
    }

    static double health(int y) {
        if (y <= DungeonDimension.LOWEST_TOP) {
            return LOWEST_HEALTH;
        }

        return y <= DungeonDimension.MIDDLE_TOP
            ? Mth.lerp(
                middleDepth(y),
                PERICULUM_HEALTH,
                MIDDLE_HEALTH
            )
            : PERICULUM_HEALTH * Mth.clamp(
                (double) (DungeonDimension.PERICULUM_TOP - y) / (DungeonDimension.PERICULUM_TOP - DungeonDimension.MIDDLE_TOP),
                0.0,
                1.0
            );
    }

    static double damage(int y) {
        return LOWEST_DAMAGE * middleDepth(y);
    }

    private static double middleDepth(int y) {
        return Mth.clamp(
            (double) (DungeonDimension.MIDDLE_TOP - y) / (DungeonDimension.MIDDLE_TOP - DungeonDimension.LOWEST_TOP),
            0.0,
            1.0
        );
    }

    private static void onLoad(
        Entity entity,
        ServerLevel level
    ) {
        if (!(entity instanceof Mob mob)
            || !DungeonDimension.isDungeon(level)
            || !ordinary(mob)
            || !mob.addTag(BUFFED_TAG)) {
            return;
        }

        int y = mob.getBlockY();

        if (y > DungeonDimension.PERICULUM_TOP) {
            return;
        }

        raise(
            mob,
            Attributes.MAX_HEALTH,
            health(y)
        );
        raise(
            mob,
            Attributes.ATTACK_DAMAGE,
            damage(y)
        );
        mob.setHealth(mob.getMaxHealth());
    }

    private static boolean ordinary(Mob mob) {
        return mob.getType().getCategory() == MobCategory.MONSTER
            && !(mob instanceof OwnableEntity pet && pet.getOwnerReference() != null)
            && !DepthGear.koboldKin(mob)
            && !DungeonBosses.isBoss(mob);
    }

    private static void raise(
        Mob mob,
        Holder<Attribute> attribute,
        double amount
    ) {
        AttributeInstance instance = mob.getAttribute(attribute);

        if (instance != null && amount > 0.0) {
            instance.addOrReplacePermanentModifier(new AttributeModifier(
                ID,
                amount,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE
            ));
        }
    }
}
