package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.dungeon.DungeonBosses;
import info.mudbourn.mmsdungeons.dungeon.DungeonDimension;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;

public final class HitLimits {

    private static final int SOLO_WINDOW = 20;
    private static final int PAIR_WINDOW = 15;
    private static final double COMPANY_RANGE_SQR = 48.0 * 48.0;
    private static final float LARGEST_SHARE = 0.4F;
    private static final Map<ServerPlayer, Long> LAST_HITS = new WeakHashMap<>();

    private HitLimits() {
    }

    public static boolean tooSoon(
        ServerPlayer player,
        DamageSource source
    ) {
        Long last = LAST_HITS.get(player);

        if (last == null || !ordinary(source) || source.is(DamageTypeTags.BYPASSES_COOLDOWN)) {
            return false;
        }

        long since = player.level().getGameTime() - last;

        return since >= 0 && since < window(player);
    }

    public static void landed(
        ServerPlayer player,
        DamageSource source
    ) {
        if (ordinary(source)) {
            LAST_HITS.put(
                player,
                player.level().getGameTime()
            );
        }
    }

    public static float capped(
        ServerPlayer player,
        DamageSource source,
        float damage
    ) {
        return (inLowestRegion(player) || runWindow(player) > 0) && ordinary(source)
            ? Math.min(
                damage,
                player.getMaxHealth() * LARGEST_SHARE
            )
            : damage;
    }

    private static int window(ServerPlayer player) {
        if (inLowestRegion(player)) {
            return alone(player) ? SOLO_WINDOW : 0;
        }

        return runWindow(player);
    }

    private static int runWindow(ServerPlayer player) {
        ExpeditionData.Run run = RunSpawns.runFor(player);

        if (run == null) {
            return 0;
        }

        return switch (run.entered.size()) {
            case 0, 1 -> SOLO_WINDOW;
            case 2 -> PAIR_WINDOW;
            default -> 0;
        };
    }

    private static boolean inLowestRegion(ServerPlayer player) {
        return DungeonDimension.isDungeon(player.level()) && player.getBlockY() <= DungeonDimension.LOWEST_TOP;
    }

    private static boolean alone(ServerPlayer player) {
        return player.level()
            .players()
            .stream()
            .noneMatch(other -> other != player
                && other.isAlive()
                && !other.isSpectator()
                && other.distanceToSqr(player) < COMPANY_RANGE_SQR);
    }

    private static boolean ordinary(DamageSource source) {
        if (!(source.getEntity() instanceof Mob mob)
            || mob.getType().getCategory() != MobCategory.MONSTER
            || DungeonBosses.isBoss(mob)) {
            return false;
        }

        ExpeditionData.Run run = RunSpawns.runFor(mob);

        return run == null || !BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).equals(run.boss);
    }
}
