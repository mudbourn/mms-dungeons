package info.mudbourn.mmsdungeons.expedition;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

final class BossLeash {

    private static final int DOORWAY = 2;

    private static final Map<Mob, Vec3> LAST_INSIDE = new HashMap<>();

    private BossLeash() {
    }

    static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof Mob mob && isBoss(mob) && RunSpawns.runFor(mob) != null) {
                LAST_INSIDE.put(
                    mob,
                    mob.position()
                );
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof Mob mob) {
                LAST_INSIDE.remove(mob);
            }
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(entity instanceof Mob mob) || !fromOutside(
            mob,
            source
        ));
    }

    static void clear() {
        LAST_INSIDE.clear();
    }

    static void tick() {
        LAST_INSIDE.replaceAll(BossLeash::hold);
    }

    private static Vec3 hold(
        Mob boss,
        Vec3 lastInside
    ) {
        ExpeditionData.Run run = RunSpawns.runFor(boss);

        if (run == null || !boss.isAlive() || !holds(
            run,
            boss
        )) {
            return lastInside;
        }

        if (inBossRoom(
            run,
            boss.blockPosition()
        ) || !inBossRoom(
            run,
            BlockPos.containing(lastInside)
        )) {
            return boss.position();
        }

        boss.getNavigation().stop();
        boss.setDeltaMovement(Vec3.ZERO);
        boss.setPos(lastInside);

        return lastInside;
    }

    private static boolean fromOutside(
        Mob mob,
        DamageSource source
    ) {
        Entity attacker = source.getEntity();

        if (attacker == null || !isBoss(mob)) {
            return false;
        }

        ExpeditionData.Run run = RunSpawns.runFor(mob);

        return run != null && holds(
            run,
            mob
        ) && !covered(
            run,
            attacker.blockPosition()
        );
    }

    static boolean holds(
        ExpeditionData.Run run,
        Mob mob
    ) {
        return !run.bossRooms.isEmpty() && isBoss(mob);
    }

    static boolean inBossRoom(
        ExpeditionData.Run run,
        BlockPos pos
    ) {
        return Direction.Plane.HORIZONTAL.stream().allMatch(side -> covered(
            run,
            pos.relative(
                side,
                DOORWAY
            )
        ));
    }

    private static boolean covered(
        ExpeditionData.Run run,
        BlockPos pos
    ) {
        for (BoundingBox room : run.bossRooms) {
            if (room.isInside(pos)) {
                return true;
            }
        }

        return false;
    }

    private static boolean isBoss(Entity entity) {
        return entity.entityTags().contains(Bestiary.BOSS_TAG);
    }
}
