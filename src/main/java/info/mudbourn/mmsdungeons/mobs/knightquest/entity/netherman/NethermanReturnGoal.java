package info.mudbourn.mmsdungeons.mobs.knightquest.entity.netherman;

import info.mudbourn.mmsdungeons.expedition.RunSpawns;
import info.mudbourn.mmsdungeons.ghost.Ghosts;
import info.mudbourn.mmsdungeons.mobs.knightquest.entity.Netherman;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

public class NethermanReturnGoal extends Goal {

    private static final int PERIOD = 100;
    private static final int OPENING_TICKS = 100;
    private static final double RANGE = 64.0;
    private static final double MIN_RANGE = 3.0;
    private static final double MAX_RANGE = 10.0;

    private final Netherman netherman;
    private int idleTime;

    public NethermanReturnGoal(Netherman netherman) {
        this.netherman = netherman;
    }

    @Override
    public boolean canUse() {
        return this.netherman.getTarget() == null
            && this.netherman.isSettled()
            && (this.netherman.getPhase() != 1 || this.netherman.tickCount > OPENING_TICKS);
    }

    @Override
    public void start() {
        this.idleTime = PERIOD;
    }

    @Override
    public void stop() {
        this.idleTime = 0;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (this.idleTime > 0) {
            this.idleTime--;
        }
        if (this.idleTime == 0) {
            this.idleTime = PERIOD;
            this.teleportNearPlayer();
        }
    }

    private void teleportNearPlayer() {
        if (!(this.netherman.level() instanceof ServerLevel level)) {
            return;
        }

        level.players()
            .stream()
            .filter(this::reachable)
            .min(Comparator.comparingDouble(this.netherman::distanceToSqr))
            .ifPresent(this::teleportBeside);
    }

    private boolean reachable(ServerPlayer player) {
        return !player.isCreative()
            && !player.isSpectator()
            && !Ghosts.isGhost(player)
            && player.distanceToSqr(this.netherman) <= RANGE * RANGE
            && RunSpawns.mayTeleport(
                this.netherman,
                player.blockPosition()
            );
    }

    private void teleportBeside(ServerPlayer player) {
        Vec3 spot = NethermanSpots.ringSpot(
            this.netherman,
            this.netherman,
            player,
            MIN_RANGE,
            MAX_RANGE
        );

        if (spot != null) {
            NethermanSpots.teleport(
                this.netherman,
                spot
            );
            this.netherman.getNavigation().stop();
        }
    }
}
