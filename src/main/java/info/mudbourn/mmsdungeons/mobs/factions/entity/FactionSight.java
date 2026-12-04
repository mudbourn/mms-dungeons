package info.mudbourn.mmsdungeons.mobs.factions.entity;

import java.util.ArrayDeque;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

// What a faction member knows of its target, seen with a human's reaction time: where the target stood and whether it was in sight REACTION_TICKS ago. A member decides on this and not on the live target, so it acts a beat late but never stops acting.
final class FactionSight {

    private record Glimpse(Vec3 position, boolean sees) {
    }

    private final FactionMember mob;
    private final ArrayDeque<Glimpse> glimpses = new ArrayDeque<>();
    private @Nullable LivingEntity target;

    FactionSight(FactionMember mob) {
        this.mob = mob;
    }

    // Records this tick's look at the target. A new target starts the memory over, so the member notices it a reaction time late.
    void track(LivingEntity target) {
        if (target != this.target) {
            this.target = target;
            this.glimpses.clear();
        }
        this.glimpses.addLast(new Glimpse(target.position(), this.mob.getSensing().hasLineOfSight(target)));
        while (this.glimpses.size() > FactionMember.REACTION_TICKS + 1) {
            this.glimpses.removeFirst();
        }
    }

    void clear() {
        this.target = null;
        this.glimpses.clear();
    }

    // Whether the member has had the target long enough to have noticed it at all.
    boolean noticed() {
        return this.glimpses.size() > FactionMember.REACTION_TICKS;
    }

    // Whether the target was in sight a reaction time ago. False until it is noticed.
    boolean sees() {
        return this.noticed() && this.glimpses.peekFirst().sees();
    }

    // How far off the target stood a reaction time ago, from where the member stands now. Out of reach of everything until it is noticed.
    double distance() {
        return this.noticed() ? this.mob.position().distanceTo(this.glimpses.peekFirst().position()) : Double.MAX_VALUE;
    }
}
