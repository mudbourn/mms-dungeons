package info.mudbourn.mmsdungeons.expedition;

import info.mudbourn.mmsdungeons.MmsDungeons;
import info.mudbourn.mmsdungeons.mixin.features.RangedAttributeAccessor;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;

public final class HealthCap {

    public static final Identifier LATE_PHASE = MmsDungeons.id("health_cap");

    private static final double CAP = 10000.0;

    private HealthCap() {
    }

    public static void register() {
        raise();

        ServerLifecycleEvents.SERVER_STARTED.addPhaseOrdering(
            Event.DEFAULT_PHASE,
            LATE_PHASE
        );
        ServerLifecycleEvents.SERVER_STARTED.register(
            LATE_PHASE,
            server -> raise()
        );
    }

    public static void raise() {
        if (Attributes.MAX_HEALTH.value() instanceof RangedAttribute health && health.getMaxValue() < CAP) {
            ((RangedAttributeAccessor) health).mmsDungeons$setMaxValue(CAP);
        }
    }
}
