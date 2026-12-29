package info.mudbourn.mmsdungeons.mobs.knightquest.entity.netherman;

import info.mudbourn.mmsdungeons.expedition.RunSpawns;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import info.mudbourn.mmsdungeons.mobs.knightquest.entity.Netherman;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class NethermanPullGoal extends Goal {

    private static final int PERIOD = 400;
    private static final double RANGE = 50.0;
    private static final double SPREAD = 25.0;
    private static final double RISE = 3.0;
    private static final int DROP = 10;
    private static final int TRIES = 16;
    private static final double MIN_HEALTH = 0.1;

    private final Netherman netherman;
    private int chargeTime;

    public NethermanPullGoal(Netherman netherman) {
        this.netherman = netherman;
    }

    @Override
    public boolean canUse() {
        return this.netherman.getTarget() != null && this.netherman.getHealth() > this.netherman.getMaxHealth() * MIN_HEALTH && this.netherman.isSettled();
    }

    @Override
    public void start() {
        this.chargeTime = PERIOD;
    }

    @Override
    public void stop() {
        this.chargeTime = 0;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (this.chargeTime > 0) {
            this.chargeTime--;
        }
        if (this.chargeTime == 0 && this.netherman.level() instanceof ServerLevel level) {
            level.getEntitiesOfClass(
                ServerPlayer.class,
                this.netherman.getBoundingBox().inflate(RANGE),
                this::reachable
            ).forEach(this::pull);

            this.chargeTime = PERIOD;
        }
    }

    private boolean reachable(ServerPlayer player) {
        return !player.isSpectator()
            && !Ghosts.isGhost(player)
            && RunSpawns.mayTeleport(
                this.netherman,
                player.blockPosition()
            );
    }

    private void pull(ServerPlayer player) {
        for (int i = 0; i < TRIES; i++) {
            Vec3 spot = NethermanSpots.standingSpot(
                this.netherman,
                player,
                this.netherman.getX() + (this.netherman.getRandom().nextDouble() - 0.5) * SPREAD,
                this.netherman.getY() + RISE,
                this.netherman.getZ() + (this.netherman.getRandom().nextDouble() - 0.5) * SPREAD,
                DROP
            );

            if (spot != null && this.sees(spot.add(
                0.0,
                player.getEyeHeight(),
                0.0
            ))) {
                NethermanSpots.teleport(
                    player,
                    spot
                );

                return;
            }
        }
    }

    private boolean sees(Vec3 eyes) {
        return this.netherman.level().clip(new ClipContext(
            this.netherman.getEyePosition(),
            eyes,
            ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE,
            this.netherman
        )).getType() == HitResult.Type.MISS;
    }
}
